package com.example.engine

data class SandboxExecutionResult(
  val stdout: List<String>,
  val notes: List<String>,
  val exitCode: Int,
)

object PythonCppRunner {

  private val pythonStdlib = setOf(
    "os", "sys", "math", "json", "re", "time", "datetime", "typing",
    "collections", "itertools", "functools", "random", "pathlib", "dataclasses"
  )

  fun runPython(code: String): SandboxExecutionResult {
    val stdout = mutableListOf<String>()
    val notes = mutableListOf<String>()

    // Check external imports honestly
    Regex("""^\s*(?:import|from)\s+([A-Za-z_][A-Za-z0-9_]*)""", RegexOption.MULTILINE)
      .findAll(code)
      .forEach { m ->
        val mod = m.groupValues[1]
        if (mod !in pythonStdlib) {
          notes += "Note: third-party package '$mod' is not bundled in the on-device Python subset."
        }
      }

    val env = mutableMapOf<String, Any?>()
    val functions = mutableMapOf<String, PyFunction>()
    val lines = code.lines()

    try {
      executePyBlock(lines, 0, lines.size, 0, env, functions, stdout)
      if (stdout.isEmpty()) {
        notes += "Executed cleanly with no print() output."
      }
      return SandboxExecutionResult(stdout, notes, exitCode = 0)
    } catch (e: Exception) {
      notes += "Python sandbox error: ${e.message ?: "execution halted"}"
      return SandboxExecutionResult(stdout, notes, exitCode = 1)
    }
  }

  private data class PyFunction(
    val params: List<Pair<String, String?>>,
    val bodyLines: List<String>,
  )

  private class ReturnSignal(val value: Any?) : RuntimeException()

  private fun executePyBlock(
    lines: List<String>,
    startIdx: Int,
    endIdx: Int,
    baseIndent: Int,
    env: MutableMap<String, Any?>,
    functions: MutableMap<String, PyFunction>,
    stdout: MutableList<String>,
  ) {
    var i = startIdx
    while (i < endIdx) {
      val raw = lines[i]
      val trimmed = raw.trim()
      if (trimmed.isEmpty() || trimmed.startsWith("#")) {
        i++
        continue
      }
      val indent = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
      if (indent < baseIndent) break
      if (indent > baseIndent) {
        i++
        continue
      }

      if (trimmed.startsWith("import ") || trimmed.startsWith("from ") || trimmed == "pass") {
        i++
        continue
      }

      // def func(params):
      val defMatch = Regex("""^def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)\s*:""").find(trimmed)
      if (defMatch != null) {
        val fnName = defMatch.groupValues[1]
        val params = defMatch.groupValues[2].split(",")
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .map { p ->
            if ('=' in p) {
              p.substringBefore('=').trim() to p.substringAfter('=').trim()
            } else {
              p to null
            }
          }
        val blockEnd = findBlockEnd(lines, i + 1, endIdx, indent)
        functions[fnName] = PyFunction(params, lines.subList(i + 1, blockEnd))
        i = blockEnd
        continue
      }

      // try: ... except ...:
      if (trimmed == "try:") {
        val tryEnd = findBlockEnd(lines, i + 1, endIdx, indent)
        try {
          val childIndent = detectChildIndent(lines, i + 1, tryEnd, indent)
          executePyBlock(lines, i + 1, tryEnd, childIndent, env, functions, stdout)
        } catch (rs: ReturnSignal) {
          throw rs
        } catch (_: Exception) {
          if (tryEnd < endIdx && lines[tryEnd].trim().startsWith("except")) {
            val excEnd = findBlockEnd(lines, tryEnd + 1, endIdx, indent)
            val childIndent = detectChildIndent(lines, tryEnd + 1, excEnd, indent)
            executePyBlock(lines, tryEnd + 1, excEnd, childIndent, env, functions, stdout)
          }
        }
        var next = tryEnd
        while (next < endIdx && lines[next].trim().startsWith("except")) {
          next = findBlockEnd(lines, next + 1, endIdx, indent)
        }
        i = next
        continue
      }

      // if ...: ... else:
      if (trimmed.startsWith("if ") && trimmed.endsWith(":")) {
        val condExpr = trimmed.removePrefix("if ").removeSuffix(":").trim()
        val ifEnd = findBlockEnd(lines, i + 1, endIdx, indent)
        val hasElse = ifEnd < endIdx && lines[ifEnd].trim() == "else:"
        val elseEnd = if (hasElse) findBlockEnd(lines, ifEnd + 1, endIdx, indent) else ifEnd

        if (isTruthy(evalPyExpr(condExpr, env, functions, stdout))) {
          val childIndent = detectChildIndent(lines, i + 1, ifEnd, indent)
          executePyBlock(lines, i + 1, ifEnd, childIndent, env, functions, stdout)
        } else if (hasElse) {
          val childIndent = detectChildIndent(lines, ifEnd + 1, elseEnd, indent)
          executePyBlock(lines, ifEnd + 1, elseEnd, childIndent, env, functions, stdout)
        }
        i = elseEnd
        continue
      }

      // for x in iter:
      val forMatch = Regex("""^for\s+([A-Za-z_][A-Za-z0-9_]*)\s+in\s+(.+):$""").find(trimmed)
      if (forMatch != null) {
        val loopVar = forMatch.groupValues[1]
        val iterableVal = evalPyExpr(forMatch.groupValues[2].trim(), env, functions, stdout)
        val blockEnd = findBlockEnd(lines, i + 1, endIdx, indent)
        val childIndent = detectChildIndent(lines, i + 1, blockEnd, indent)
        val items = (iterableVal as? List<*>) ?: emptyList<Any?>()
        for (item in items) {
          env[loopVar] = item
          try {
            executePyBlock(lines, i + 1, blockEnd, childIndent, env, functions, stdout)
          } catch (c: ContinueSignal) {
            continue
          }
        }
        i = blockEnd
        continue
      }

      if (trimmed == "continue") throw ContinueSignal()
      if (trimmed.startsWith("return ")) {
        val value = evalPyExpr(trimmed.removePrefix("return ").trim(), env, functions, stdout)
        throw ReturnSignal(value)
      }

      // print(...)
      if (trimmed.startsWith("print(") && trimmed.endsWith(")")) {
        val inner = trimmed.removePrefix("print(").removeSuffix(")")
        val args = splitTopLevelArgs(inner).map { formatPyValue(evalPyExpr(it, env, functions, stdout)) }
        stdout += args.joinToString(" ")
        i++
        continue
      }

      // Augmented assignment +=, -=
      val augMatch = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*([+\-*])=\s*(.+)$""").find(trimmed)
      if (augMatch != null) {
        val name = augMatch.groupValues[1]
        val op = augMatch.groupValues[2]
        val rhs = evalPyExpr(augMatch.groupValues[3], env, functions, stdout)
        val lhs = env[name]
        env[name] = applyBinaryOp(lhs, op, rhs)
        i++
        continue
      }

      // Assignment x = expr
      val assignMatch = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+)$""").find(trimmed)
      if (assignMatch != null && !trimmed.contains("==")) {
        val name = assignMatch.groupValues[1]
        env[name] = evalPyExpr(assignMatch.groupValues[2], env, functions, stdout)
        i++
        continue
      }

      // Standalone expression / function call
      evalPyExpr(trimmed, env, functions, stdout)
      i++
    }
  }

  private class ContinueSignal : RuntimeException()

  private fun findBlockEnd(lines: List<String>, start: Int, limit: Int, parentIndent: Int): Int {
    var idx = start
    while (idx < limit) {
      val line = lines[idx]
      if (line.trim().isNotEmpty() && !line.trim().startsWith("#")) {
        val ind = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) 0 else it }
        if (ind <= parentIndent) break
      }
      idx++
    }
    return idx
  }

  private fun detectChildIndent(lines: List<String>, start: Int, end: Int, parentIndent: Int): Int {
    for (idx in start until end) {
      val t = lines[idx].trim()
      if (t.isNotEmpty() && !t.startsWith("#")) {
        return lines[idx].indexOfFirst { !it.isWhitespace() }.coerceAtLeast(parentIndent + 1)
      }
    }
    return parentIndent + 4
  }

  private fun evalPyExpr(
    exprRaw: String,
    env: MutableMap<String, Any?>,
    functions: MutableMap<String, PyFunction>,
    stdout: MutableList<String>,
  ): Any? {
    val expr = exprRaw.trim()
    if (expr.isEmpty()) return null
    if (expr == "True") return true
    if (expr == "False") return false
    if (expr == "None") return null
    if (expr == "\"__main__\"") return "__main__"

    // f-string
    if ((expr.startsWith("f\"") && expr.endsWith("\"")) || (expr.startsWith("f'") && expr.endsWith("'"))) {
      val inner = expr.substring(2, expr.length - 1)
      return Regex("""\{([^}]+)\}""").replace(inner) { m ->
        formatPyValue(evalPyExpr(m.groupValues[1], env, functions, stdout))
      }
    }
    // Regular string literal
    if ((expr.startsWith("\"") && expr.endsWith("\"") && expr.count { it == '"' } == 2) ||
      (expr.startsWith("'") && expr.endsWith("'") && expr.count { it == '\'' } == 2)
    ) {
      return expr.substring(1, expr.length - 1)
    }

    // List literal [a, b, c]
    if (expr.startsWith("[") && expr.endsWith("]")) {
      val inner = expr.substring(1, expr.length - 1).trim()
      if (inner.isEmpty()) return mutableListOf<Any?>()
      return splitTopLevelArgs(inner).map { evalPyExpr(it, env, functions, stdout) }.toMutableList()
    }

    // Numbers
    expr.toLongOrNull()?.let { return it }
    expr.toDoubleOrNull()?.let { return it }

    // Function call name(args)
    val callMatch = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\((.*)\)$""").find(expr)
    if (callMatch != null) {
      val fnName = callMatch.groupValues[1]
      val args = splitTopLevelArgs(callMatch.groupValues[2]).map { evalPyExpr(it, env, functions, stdout) }
      when (fnName) {
        "len" -> return when (val a = args.firstOrNull()) {
          is List<*> -> a.size.toLong()
          is String -> a.length.toLong()
          else -> 0L
        }
        "range" -> {
          val n = (args.firstOrNull() as? Number)?.toInt() ?: 0
          return (0 until n).map { it.toLong() }
        }
        "sum" -> {
          val list = args.firstOrNull() as? List<*> ?: emptyList<Any?>()
          return list.sumOf { (it as? Number)?.toLong() ?: 0L }
        }
        "str" -> return formatPyValue(args.firstOrNull())
        "int" -> return (args.firstOrNull() as? Number)?.toLong() ?: args.firstOrNull()?.toString()?.toLongOrNull() ?: 0L
      }
      val fn = functions[fnName]
      if (fn != null) {
        val localEnv = env.toMutableMap()
        fn.params.forEachIndexed { idx, (pName, defaultExpr) ->
          localEnv[pName] = if (idx < args.size) args[idx] else defaultExpr?.let { evalPyExpr(it, env, functions, stdout) }
        }
        val childIndent = detectChildIndent(fn.bodyLines, 0, fn.bodyLines.size, 0)
        return try {
          executePyBlock(fn.bodyLines, 0, fn.bodyLines.size, childIndent, localEnv, functions, stdout)
          null
        } catch (rs: ReturnSignal) {
          rs.value
        }
      }
    }

    // Binary comparisons
    for (op in listOf(" is not ", " is ", "==", "!=", ">=", "<=", ">", "<")) {
      val idx = findTopLevelOperator(expr, op)
      if (idx > 0) {
        val left = evalPyExpr(expr.substring(0, idx), env, functions, stdout)
        val right = evalPyExpr(expr.substring(idx + op.length), env, functions, stdout)
        return when (op) {
          "==" , " is " -> left == right
          "!=", " is not " -> left != right
          ">" -> toDouble(left) > toDouble(right)
          "<" -> toDouble(left) < toDouble(right)
          ">=" -> toDouble(left) >= toDouble(right)
          "<=" -> toDouble(left) <= toDouble(right)
          else -> false
        }
      }
    }

    // Arithmetic +, -, *, /
    for (op in listOf("+", "-", "*", "/")) {
      val idx = findTopLevelOperator(expr, op)
      if (idx > 0) {
        val left = evalPyExpr(expr.substring(0, idx), env, functions, stdout)
        val right = evalPyExpr(expr.substring(idx + 1), env, functions, stdout)
        return applyBinaryOp(left, op, right)
      }
    }

    if (env.containsKey(expr)) return env[expr]
    return expr
  }

  private fun applyBinaryOp(left: Any?, op: String, right: Any?): Any? {
    if (op == "+" && (left is String || right is String)) {
      return formatPyValue(left) + formatPyValue(right)
    }
    if (left is Long && right is Long) {
      return when (op) {
        "+" -> left + right
        "-" -> left - right
        "*" -> left * right
        "/" -> if (right == 0L) 0.0 else left.toDouble() / right.toDouble()
        else -> 0L
      }
    }
    val l = toDouble(left)
    val r = toDouble(right)
    return when (op) {
      "+" -> l + r
      "-" -> l - r
      "*" -> l * r
      "/" -> if (r == 0.0) 0.0 else l / r
      else -> 0.0
    }
  }

  private fun toDouble(v: Any?): Double = (v as? Number)?.toDouble() ?: v?.toString()?.toDoubleOrNull() ?: 0.0

  private fun isTruthy(v: Any?): Boolean = when (v) {
    null -> false
    is Boolean -> v
    is Number -> v.toDouble() != 0.0
    is String -> v.isNotEmpty()
    is Collection<*> -> v.isNotEmpty()
    else -> true
  }

  private fun formatPyValue(v: Any?): String = when (v) {
    null -> "None"
    true -> "True"
    false -> "False"
    else -> v.toString()
  }

  private fun splitTopLevelArgs(input: String): List<String> {
    if (input.isBlank()) return emptyList()
    val result = mutableListOf<String>()
    var depth = 0
    var inStr: Char? = null
    val current = StringBuilder()
    for (ch in input) {
      if (inStr != null) {
        current.append(ch)
        if (ch == inStr) inStr = null
      } else {
        when (ch) {
          '"', '\'' -> { inStr = ch; current.append(ch) }
          '(', '[', '{' -> { depth++; current.append(ch) }
          ')', ']', '}' -> { depth--; current.append(ch) }
          ',' -> if (depth == 0) {
            result += current.toString().trim()
            current.clear()
          } else current.append(ch)
          else -> current.append(ch)
        }
      }
    }
    if (current.isNotEmpty()) result += current.toString().trim()
    return result
  }

  private fun findTopLevelOperator(expr: String, op: String): Int {
    var depth = 0
    var inStr: Char? = null
    var i = 0
    while (i <= expr.length - op.length) {
      val ch = expr[i]
      if (inStr != null) {
        if (ch == inStr) inStr = null
      } else {
        when (ch) {
          '"', '\'' -> inStr = ch
          '(', '[', '{' -> depth++
          ')', ']', '}' -> depth--
          else -> if (depth == 0 && expr.startsWith(op, i)) {
            return i
          }
        }
      }
      i++
    }
    return -1
  }

  fun runCpp(code: String): SandboxExecutionResult {
    val stdout = mutableListOf<String>()
    val notes = mutableListOf<String>()
    notes += "On-device C++ sandbox (evaluates basic variables, arithmetic, conditionals & std::cout; no native g++ binary on Android)."

    val vars = mutableMapOf<String, Any?>()
    val mainMatch = Regex("""\bint\s+main\s*\([^)]*\)\s*\{([\s\S]*)\}""").find(code)
    val body = mainMatch?.groupValues?.get(1) ?: code

    var skipNextElse = false
    var activeDepth = 0
    val lines = body.lines()

    for (rawLine in lines) {
      val line = rawLine.trim().substringBefore("//").trim()
      if (line.isEmpty() || line.startsWith("#") || line.startsWith("using ")) continue

      if (line.startsWith("try") || line.startsWith("} catch") || line == "{" || line == "}") {
        if (line == "}") skipNextElse = false
        continue
      }

      val ifMatch = Regex("""^if\s*\((.+)\)\s*\{?$""").find(line)
      if (ifMatch != null) {
        val cond = evalCppExpr(ifMatch.groupValues[1], vars)
        if (!isTruthy(cond)) {
          activeDepth++
        } else {
          skipNextElse = true
        }
        continue
      }
      if (activeDepth > 0) {
        if (line.contains("}")) activeDepth--
        continue
      }

      // Pointer or variable declarations
      val ptrMatch = Regex("""^(?:int|double|float)\s*\*\s*([A-Za-z_]\w*)\s*=\s*new\s+\w+\(([^)]+)\)\s*;$""").find(line)
      if (ptrMatch != null) {
        vars[ptrMatch.groupValues[1]] = evalCppExpr(ptrMatch.groupValues[2], vars)
        continue
      }

      val declMatch = Regex("""^(?:const\s+)?(?:std::string|char\s*\*|int|double|float|bool|auto)\s+([A-Za-z_]\w*)\s*=\s*(.+);$""").find(line)
      if (declMatch != null) {
        vars[declMatch.groupValues[1]] = evalCppExpr(declMatch.groupValues[2], vars)
        continue
      }

      // std::cout << ... ;
      if (line.startsWith("std::cout") || line.startsWith("cout")) {
        val streamBody = line.removePrefix("std::cout").removePrefix("cout").trimEnd(';').trim()
        val parts = streamBody.split("<<").map { it.trim() }.filter { it.isNotEmpty() }
        val sb = StringBuilder()
        for (part in parts) {
          if (part == "std::endl" || part == "endl") continue
          val value = evalCppExpr(part, vars)
          sb.append(value?.toString() ?: "null")
        }
        stdout += sb.toString()
        continue
      }

      if (line.startsWith("return ")) {
        break
      }
    }

    if (stdout.isEmpty()) {
      notes += "No std::cout output emitted."
    }
    return SandboxExecutionResult(stdout, notes, exitCode = 0)
  }

  private fun evalCppExpr(raw: String, vars: Map<String, Any?>): Any? {
    val expr = raw.trim().removePrefix("(").let {
      if (raw.trim().startsWith("(") && raw.trim().endsWith(")")) it.removeSuffix(")") else raw.trim()
    }.trim()
    if (expr == "true") return true
    if (expr == "false") return false
    if (expr == "nullptr" || expr == "NULL") return null
    if (expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2) {
      return expr.substring(1, expr.length - 1)
    }
    if (expr.startsWith("*")) {
      val target = expr.removePrefix("*").trim()
      return vars[target]
    }
    expr.toLongOrNull()?.let { return it }
    expr.toDoubleOrNull()?.let { return it }

    if ("==" in expr) {
      val (l, r) = expr.split("==", limit = 2)
      return evalCppExpr(l, vars) == evalCppExpr(r, vars)
    }
    for (op in listOf("+", "-", "*", "/")) {
      val idx = expr.indexOf(op)
      if (idx > 0) {
        val l = evalCppExpr(expr.substring(0, idx), vars)
        val r = evalCppExpr(expr.substring(idx + 1), vars)
        return applyBinaryOp(l, op, r)
      }
    }
    return vars[expr] ?: expr
  }
}
