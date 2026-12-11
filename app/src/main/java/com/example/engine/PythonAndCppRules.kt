package com.example.engine

internal object PythonAndCppRules {

  fun analyzePython(
    fullCode: String,
    lines: List<String>,
    lineOffsets: IntArray,
    config: LintConfig,
    diagnostics: MutableList<LintDiagnostic>,
  ) {
    // Mutable default argument
    val mutDefaultRegex = Regex("""def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*?=(\[\]|\{\})[^)]*)\)\s*:""")
    mutDefaultRegex.findAll(fullCode).forEachIndexed { n, match ->
      val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
      val fixedParams = match.groupValues[2].replace("=[]", "=None").replace("={}", "=None")
      val fixedHeader = "def ${match.groupValues[1]}($fixedParams):"
      diagnostics.add(
        LintDiagnostic(
          id = "py_mut_default_${lineNum}_$n",
          ruleId = "MUTABLE_DEFAULT_ARG",
          title = "Mutable default argument",
          message = "Default list/dict arguments are shared across Python calls. Use None instead.",
          severity = LintSeverity.ERROR,
          category = LintCategory.CLEAN_CODE,
          line = lineNum,
          startOffset = match.range.first,
          endOffset = match.range.last + 1,
          snippet = match.value.trim(),
          fix = CodeFix(
            title = "Replace mutable default with None",
            replacementCode = fullCode.replaceRange(match.range, fixedHeader),
            diffBefore = match.value.trim(),
            diffAfter = fixedHeader,
            isSafeAutoFix = false,
          ),
        )
      )
    }

    // == None / != None -> is None / is not None
    if (config.checkRedundantLogic) {
      val noneCmp = Regex("""(==|!=)\s*None\b""")
      for ((idx, line) in lines.withIndex()) {
        if (line.trim().startsWith("#")) continue
        val m = noneCmp.find(line) ?: continue
        val replacement = if (m.groupValues[1] == "==") "is None" else "is not None"
        val fixedLine = line.replaceRange(m.range, replacement)
        diagnostics.add(
          LintDiagnostic(
            id = "py_none_cmp_$idx",
            ruleId = "PEP8_IS_NONE",
            title = "Use '$replacement' instead of '${m.groupValues[1]} None'",
            message = "PEP 8 recommends identity comparison with 'is None' / 'is not None'.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + m.range.first,
            endOffset = lineOffsets[idx] + m.range.last + 1,
            snippet = line.trim(),
            fix = CodeFix(
              title = "Replace with '$replacement'",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = line.trim(),
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // == True / == False
      val boolCmp = Regex("""\b([A-Za-z_][A-Za-z0-9_.]*)\s*(==|!=)\s*(True|False)\b""")
      for ((idx, line) in lines.withIndex()) {
        if (line.trim().startsWith("#")) continue
        val m = boolCmp.find(line) ?: continue
        val ident = m.groupValues[1]
        val op = m.groupValues[2]
        val b = m.groupValues[3]
        val negate = (op == "==" && b == "False") || (op == "!=" && b == "True")
        val replacement = if (negate) "not $ident" else ident
        val fixedLine = line.replaceRange(m.range, replacement)
        diagnostics.add(
          LintDiagnostic(
            id = "py_bool_cmp_$idx",
            ruleId = "NO_REDUNDANT_BOOLEAN",
            title = "Simplify boolean comparison",
            message = "Comparing '${m.value}' is redundant; use '$replacement' directly.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + m.range.first,
            endOffset = lineOffsets[idx] + m.range.last + 1,
            snippet = line.trim(),
            fix = CodeFix(
              title = "Simplify to '$replacement'",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = line.trim(),
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Redundant if cond: return True else: return False
      val ifBool = Regex("""([ \t]*)if\s+(.+?):\s*\n\1[ \t]+return\s+True\s*\n\1else:\s*\n\1[ \t]+return\s+False""")
      ifBool.findAll(fullCode).forEachIndexed { n, match ->
        val indent = match.groupValues[1]
        val cond = match.groupValues[2].trim()
        val replacement = "${indent}return $cond"
        val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
        diagnostics.add(
          LintDiagnostic(
            id = "py_if_bool_${lineNum}_$n",
            ruleId = "SIMPLIFY_BOOLEAN_RETURN",
            title = "Collapse redundant if/else return",
            message = "Return '$cond' directly instead of branching on True/False.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = lineNum,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            snippet = "if $cond: return True else: return False",
            fix = CodeFix(
              title = "Replace with 'return $cond'",
              replacementCode = fullCode.replaceRange(match.range, replacement),
              diffBefore = match.value.trim(),
              diffAfter = replacement.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }
    }

    // Bare except / except ...: pass
    if (config.checkEmptyCatch) {
      val emptyExcept = Regex("""([ \t]*)except(?:\s+[^:]+)?:\s*\n\1[ \t]+pass\b""")
      emptyExcept.findAll(fullCode).forEachIndexed { n, match ->
        val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
        val indent = match.groupValues[1]
        val header = match.value.substringBefore('\n')
        val replacement = "$header\n$indent    raise"
        diagnostics.add(
          LintDiagnostic(
            id = "py_empty_except_${lineNum}_$n",
            ruleId = "NO_EMPTY_CATCH",
            title = "Swallowed exception in except block",
            message = "Silencing exceptions with 'pass' hides bugs. Log or rethrow with 'raise'.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = lineNum,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            snippet = header.trim(),
            fix = CodeFix(
              title = "Rethrow with 'raise'",
              replacementCode = fullCode.replaceRange(match.range, replacement),
              diffBefore = match.value.trim(),
              diffAfter = replacement.trim(),
              isSafeAutoFix = false,
            ),
          )
        )
      }
    }

    // Debug print()
    if (config.checkDebugLogs) {
      val printRegex = Regex("""^\s*print\s*\(.*\)\s*$""")
      for ((idx, line) in lines.withIndex()) {
        if (printRegex.matches(line)) {
          diagnostics.add(
            LintDiagnostic(
              id = "py_print_$idx",
              ruleId = "NO_DEBUG_PRINT",
              title = "Leftover debug print()",
              message = "Replace stray print() calls with the logging module for production code.",
              severity = LintSeverity.WARNING,
              category = LintCategory.CLEAN_CODE,
              line = idx + 1,
              startOffset = lineOffsets[idx] + line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0),
              endOffset = lineOffsets[idx] + line.length,
              snippet = line.trim(),
              fix = CodeFix(
                title = "Remove print statement",
                replacementCode = removeLine(lines, idx),
                diffBefore = line.trim(),
                diffAfter = "(statement removed)",
                isSafeAutoFix = false,
              ),
            )
          )
        }
      }
    }

    // Deep nesting & Magic numbers
    checkNestingAndMagicNumbers(lines, lineOffsets, config, diagnostics, isPython = true)
  }

  fun analyzeCpp(
    fullCode: String,
    lines: List<String>,
    lineOffsets: IntArray,
    config: LintConfig,
    diagnostics: MutableList<LintDiagnostic>,
  ) {
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      if (trimmed.startsWith("//") || trimmed.startsWith("/*")) continue

      // using namespace std;
      if (trimmed == "using namespace std;") {
        diagnostics.add(
          LintDiagnostic(
            id = "cpp_using_std_$idx",
            ruleId = "NO_USING_NAMESPACE_STD",
            title = "Avoid 'using namespace std;'",
            message = "Pulling all of std into global scope risks symbol collisions. Prefix with std::.",
            severity = LintSeverity.WARNING,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + line.indexOf("using"),
            endOffset = lineOffsets[idx] + line.length,
            snippet = trimmed,
            fix = CodeFix(
              title = "Remove using namespace std",
              replacementCode = removeLine(lines, idx),
              diffBefore = trimmed,
              diffAfter = "(removed global namespace directive)",
              isSafeAutoFix = false,
            ),
          )
        )
      }

      // NULL -> nullptr
      val nullMatch = Regex("""\bNULL\b""").find(line)
      if (nullMatch != null) {
        val fixedLine = line.replaceRange(nullMatch.range, "nullptr")
        diagnostics.add(
          LintDiagnostic(
            id = "cpp_nullptr_$idx",
            ruleId = "MODERNIZE_USE_NULLPTR",
            title = "Replace legacy NULL with nullptr",
            message = "Use type-safe C++11 'nullptr' instead of C-style NULL macro.",
            severity = LintSeverity.WARNING,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + nullMatch.range.first,
            endOffset = lineOffsets[idx] + nullMatch.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Convert NULL to nullptr",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Raw owning new
      val rawNewMatch = Regex("""\bnew\s+([A-Za-z_][A-Za-z0-9_:<>]*)\s*\(""").find(line)
      if (rawNewMatch != null) {
        val typeName = rawNewMatch.groupValues[1]
        diagnostics.add(
          LintDiagnostic(
            id = "cpp_raw_new_$idx",
            ruleId = "PREFER_SMART_PTR",
            title = "Raw 'new $typeName' allocation",
            message = "Prefer std::make_unique<$typeName>(...) or std::make_shared to prevent memory leaks.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + rawNewMatch.range.first,
            endOffset = lineOffsets[idx] + rawNewMatch.range.last + 1,
            snippet = trimmed,
            fix = null,
          )
        )
      }

      // Redundant bool == true / == false
      if (config.checkRedundantLogic) {
        val boolCmp = Regex("""\b([A-Za-z_][A-Za-z0-9_.\->]*)\s*(==|!=)\s*(true|false)\b""").find(line)
        if (boolCmp != null) {
          val ident = boolCmp.groupValues[1]
          val op = boolCmp.groupValues[2]
          val b = boolCmp.groupValues[3]
          val negate = (op == "==" && b == "false") || (op == "!=" && b == "true")
          val replacement = if (negate) "!$ident" else ident
          val fixedLine = line.replaceRange(boolCmp.range, replacement)
          diagnostics.add(
            LintDiagnostic(
              id = "cpp_bool_cmp_$idx",
              ruleId = "NO_REDUNDANT_BOOLEAN",
              title = "Simplify boolean comparison",
              message = "Comparing '${boolCmp.value}' is redundant; evaluate '$replacement' directly.",
              severity = LintSeverity.REFACTOR,
              category = LintCategory.REFACTORING,
              line = idx + 1,
              startOffset = lineOffsets[idx] + boolCmp.range.first,
              endOffset = lineOffsets[idx] + boolCmp.range.last + 1,
              snippet = trimmed,
              fix = CodeFix(
                title = "Simplify to '$replacement'",
                replacementCode = replaceLine(lines, idx, fixedLine),
                diffBefore = trimmed,
                diffAfter = fixedLine.trim(),
                isSafeAutoFix = true,
              ),
            )
          )
        }
      }
    }

    // Empty catch
    if (config.checkEmptyCatch) {
      val emptyCatch = Regex("""catch\s*\([^)]*\)\s*\{\s*\}""")
      emptyCatch.findAll(fullCode).forEachIndexed { n, match ->
        val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
        val replacement = match.value.replace("}", "\n  throw;\n}")
        diagnostics.add(
          LintDiagnostic(
            id = "cpp_empty_catch_${lineNum}_$n",
            ruleId = "NO_EMPTY_CATCH",
            title = "Empty catch block swallows exception",
            message = "Handle or rethrow with 'throw;' instead of swallowing C++ exceptions.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = lineNum,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            snippet = match.value.trim(),
            fix = CodeFix(
              title = "Rethrow with 'throw;'",
              replacementCode = fullCode.replaceRange(match.range, replacement),
              diffBefore = match.value.trim(),
              diffAfter = replacement.trim(),
              isSafeAutoFix = false,
            ),
          )
        )
      }
    }

    checkNestingAndMagicNumbers(lines, lineOffsets, config, diagnostics, isPython = false)
  }

  private fun checkNestingAndMagicNumbers(
    lines: List<String>,
    lineOffsets: IntArray,
    config: LintConfig,
    diagnostics: MutableList<LintDiagnostic>,
    isPython: Boolean,
  ) {
    if (config.checkDeepNesting) {
      for ((idx, line) in lines.withIndex()) {
        val trimmed = line.trim()
        val leadingSpaces = line.takeWhile { it == ' ' }.length + line.takeWhile { it == '\t' }.length * 2
        if (leadingSpaces >= 8 && (trimmed.startsWith("if ") || trimmed.startsWith("if(") || trimmed.startsWith("for "))) {
          diagnostics.add(
            LintDiagnostic(
              id = "deep_nest_$idx",
              ruleId = "MAX_DEPTH",
              title = "Deeply nested branch",
              message = "Flatten nested conditionals using early return guard clauses.",
              severity = LintSeverity.REFACTOR,
              category = LintCategory.REFACTORING,
              line = idx + 1,
              startOffset = lineOffsets[idx] + line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0),
              endOffset = lineOffsets[idx] + line.length,
              snippet = trimmed,
              fix = null,
            )
          )
        }
      }
    }

    if (config.checkMagicNumbers) {
      val magicRegex = Regex("""(?<![A-Za-z0-9_.])\b([3-9]|[1-9][0-9]+(?:\.[0-9]+)?)\b(?![A-Za-z0-9_])""")
      val commentMarker = if (isPython) "#" else "//"
      for ((idx, line) in lines.withIndex()) {
        val trimmed = line.trim()
        if (trimmed.startsWith(commentMarker) || trimmed.startsWith("import ") ||
          trimmed.startsWith("from ") || trimmed.startsWith("#include") ||
          trimmed.startsWith("constexpr ") || trimmed.startsWith("const ")
        ) continue
        val stripped = line.substringBefore(commentMarker)
        val m = magicRegex.find(stripped) ?: continue
        val numStr = m.groupValues[1]
        if (numStr == "10" || numStr == "100" || numStr == "0" || numStr == "1" || numStr == "2") continue
        val indent = line.takeWhile { it.isWhitespace() }
        val constDecl = if (isPython) "${indent}THRESHOLD_VALUE = $numStr" else "${indent}constexpr auto kThreshold = $numStr;"
        val constName = if (isPython) "THRESHOLD_VALUE" else "kThreshold"
        val updatedLine = line.replaceRange(m.range, constName)
        val newLines = lines.toMutableList().apply {
          this[idx] = updatedLine
          add(idx, constDecl)
        }
        diagnostics.add(
          LintDiagnostic(
            id = "magic_num_$idx",
            ruleId = "NO_MAGIC_NUMBER",
            title = "Extract magic number '$numStr'",
            message = "Name numeric literal '$numStr' as a constant so its purpose is clear.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + m.range.first,
            endOffset = lineOffsets[idx] + m.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Extract constant",
              replacementCode = newLines.joinToString("\n"),
              diffBefore = trimmed,
              diffAfter = "${constDecl.trim()}\n${updatedLine.trim()}",
              isSafeAutoFix = false,
            ),
          )
        )
      }
    }
  }

  private fun removeLine(lines: List<String>, indexToRemove: Int): String =
    lines.filterIndexed { idx, _ -> idx != indexToRemove }.joinToString("\n")

  private fun replaceLine(lines: List<String>, indexToReplace: Int, newLine: String): String =
    lines.mapIndexed { idx, s -> if (idx == indexToReplace) newLine else s }.joinToString("\n")
}
