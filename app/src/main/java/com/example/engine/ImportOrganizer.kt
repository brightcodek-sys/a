package com.example.engine

data class ImportStatement(
  val lineIndex: Int,
  val rawLine: String,
  val startOffset: Int,
  val endOffset: Int,
  val symbols: List<String>,
  val modulePath: String,
  val isSideEffectOnly: Boolean = false,
  val isWildcard: Boolean = false,
)

data class ImportAnalysis(
  val statements: List<ImportStatement>,
  val unusedStatements: List<ImportStatement>,
  val duplicateStatements: List<ImportStatement>,
  val isSortedAndGrouped: Boolean,
  val organizedCode: String,
  val diffBefore: String,
  val diffAfter: String,
)

object ImportOrganizer {

  private val pythonStdLib = setOf(
    "abc", "argparse", "asyncio", "base64", "bisect", "collections", "contextlib",
    "copy", "csv", "dataclasses", "datetime", "decimal", "enum", "functools",
    "glob", "hashlib", "heapq", "http", "inspect", "io", "itertools", "json",
    "logging", "math", "os", "pathlib", "pickle", "platform", "random", "re",
    "shutil", "signal", "socket", "sqlite3", "statistics", "string", "subprocess",
    "sys", "tempfile", "textwrap", "threading", "time", "typing", "unittest",
    "urllib", "uuid", "warnings", "weakref", "xml", "zipfile"
  )

  private val cppStlHeaders = setOf(
    "algorithm", "array", "atomic", "bitset", "cassert", "cctype", "chrono", "cmath",
    "condition_variable", "cstddef", "cstdint", "cstdio", "cstdlib", "cstring",
    "deque", "exception", "filesystem", "fstream", "functional", "future", "iomanip",
    "iosfwd", "iostream", "iterator", "limits", "list", "map", "memory", "mutex",
    "numeric", "optional", "ostream", "queue", "random", "ranges", "regex", "set",
    "span", "sstream", "stack", "stdexcept", "string", "string_view", "thread",
    "tuple", "type_traits", "unordered_map", "unordered_set", "utility", "variant", "vector"
  )

  fun analyze(code: String, language: Language): ImportAnalysis {
    return when (language) {
      Language.VUE -> analyzeVueImports(code)
      Language.CSS, Language.SCSS -> analyzeCssImports(code)
      Language.HTML -> analyzeHtmlHeadTags(code)
      Language.PYTHON -> analyzePythonImports(code)
      Language.CPP -> analyzeCppIncludes(code)
      Language.JSON -> emptyAnalysis(code)
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX -> analyzeEsModuleImports(code, "")
    }
  }

  fun organize(code: String, language: Language): String {
    return analyze(code, language).organizedCode
  }

  private fun emptyAnalysis(code: String) = ImportAnalysis(
    statements = emptyList(),
    unusedStatements = emptyList(),
    duplicateStatements = emptyList(),
    isSortedAndGrouped = true,
    organizedCode = code,
    diffBefore = "",
    diffAfter = "",
  )

  private fun analyzeVueImports(code: String): ImportAnalysis {
    val scriptMatch = Regex("""(<script\b[^>]*>)([\s\S]*?)(</script>)""").find(code)
      ?: return emptyAnalysis(code)

    val scriptOpen = scriptMatch.groupValues[1]
    val scriptBody = scriptMatch.groupValues[2]
    val scriptClose = scriptMatch.groupValues[3]

    val templateContext = code.removeRange(scriptMatch.range)
    val scriptLineOffset = code.substring(0, scriptMatch.range.first + scriptOpen.length).count { it == '\n' }
    val scriptCharOffset = scriptMatch.range.first + scriptOpen.length

    val inner = analyzeEsModuleImports(
      scriptCode = scriptBody,
      extraUsageContext = templateContext,
      lineOffset = scriptLineOffset,
      charOffset = scriptCharOffset,
    )

    val organizedVue = code.replaceRange(
      scriptMatch.range,
      "$scriptOpen${inner.organizedCode}$scriptClose"
    )

    return inner.copy(
      organizedCode = organizedVue,
      isSortedAndGrouped = inner.isSortedAndGrouped && organizedVue == code,
    )
  }

  private fun analyzeEsModuleImports(
    scriptCode: String,
    extraUsageContext: String,
    lineOffset: Int = 0,
    charOffset: Int = 0,
  ): ImportAnalysis {
    val lines = scriptCode.lines()
    val statements = parseEsImports(lines, lineOffset, charOffset)
    if (statements.isEmpty()) return emptyAnalysis(scriptCode)

    val localImportLines = statements.map { it.lineIndex - lineOffset }.toSet()
    val bodyWithoutImports = lines
      .filterIndexed { index, _ -> index !in localImportLines }
      .joinToString("\n")

    val combinedUsageText = stripCommentsAndStrings(bodyWithoutImports) + "\n" +
      stripHtmlComments(extraUsageContext)

    val seenRaw = mutableSetOf<String>()
    val duplicates = mutableListOf<ImportStatement>()
    val unused = mutableListOf<ImportStatement>()

    for (stmt in statements) {
      val normalized = stmt.rawLine.trim()
      if (!seenRaw.add(normalized)) duplicates.add(stmt)
      if (!stmt.isSideEffectOnly && !stmt.isWildcard && stmt.symbols.isNotEmpty()) {
        val anyUsed = stmt.symbols.any { symbol -> isSymbolUsedInWebCode(symbol, combinedUsageText) }
        if (!anyUsed) unused.add(stmt)
      }
    }

    val organizedScript = organizeEsModuleScript(scriptCode, extraUsageContext)
    val isSorted = organizedScript == scriptCode && unused.isEmpty() && duplicates.isEmpty()

    val firstLocal = statements.minOf { it.lineIndex - lineOffset }
    val lastLocal = statements.maxOf { it.lineIndex - lineOffset }
    val diffBefore = lines.subList(firstLocal, (lastLocal + 1).coerceAtMost(lines.size)).joinToString("\n")
    val diffAfter = extractEsImportPreview(organizedScript)

    return ImportAnalysis(
      statements = statements,
      unusedStatements = unused,
      duplicateStatements = duplicates,
      isSortedAndGrouped = isSorted,
      organizedCode = organizedScript,
      diffBefore = diffBefore,
      diffAfter = diffAfter,
    )
  }

  private fun isSymbolUsedInWebCode(symbol: String, text: String): Boolean {
    if (Regex("""\b${Regex.escape(symbol)}\b""").containsMatchIn(text)) return true
    val kebab = symbol.replace(Regex("([a-z0-9])([A-Z])"), "$1-$2").lowercase()
    return kebab != symbol.lowercase() && Regex("""<\s*${Regex.escape(kebab)}\b""").containsMatchIn(text)
  }

  private fun parseEsImports(
    lines: List<String>,
    lineOffset: Int,
    charOffset: Int,
  ): List<ImportStatement> {
    val result = mutableListOf<ImportStatement>()
    var offset = charOffset
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      val endOffset = offset + line.length
      if (trimmed.startsWith("import ")) {
        val sideEffectMatch = Regex("""^import\s+['"]([^'"]+)['"]\s*;?$""").matchEntire(trimmed)
        if (sideEffectMatch != null) {
          result.add(
            ImportStatement(
              lineIndex = idx + lineOffset,
              rawLine = line,
              startOffset = offset,
              endOffset = endOffset,
              symbols = emptyList(),
              modulePath = sideEffectMatch.groupValues[1],
              isSideEffectOnly = true,
            )
          )
        } else {
          val fromMatch = Regex("""^import\s+(?:type\s+)?(.+?)\s+from\s+['"]([^'"]+)['"]\s*;?$""").matchEntire(trimmed)
          if (fromMatch != null) {
            val clause = fromMatch.groupValues[1].trim()
            val mod = fromMatch.groupValues[2].trim()
            val symbols = extractEsSymbols(clause)
            result.add(
              ImportStatement(
                lineIndex = idx + lineOffset,
                rawLine = line,
                startOffset = offset,
                endOffset = endOffset,
                symbols = symbols,
                modulePath = mod,
                isWildcard = clause.startsWith("*"),
              )
            )
          }
        }
      }
      offset = endOffset + 1
    }
    return result
  }

  private fun extractEsSymbols(clause: String): List<String> {
    val symbols = mutableListOf<String>()
    val braceRegex = Regex("""\{([^\}]*)\}""")
    val braceMatch = braceRegex.find(clause)
    val withoutBraces = if (braceMatch != null) {
      braceMatch.groupValues[1].split(",").forEach { spec ->
        val cleaned = spec.trim().removePrefix("type ").trim()
        if (cleaned.isNotEmpty()) {
          val local = if (" as " in cleaned) cleaned.substringAfter(" as ").trim() else cleaned
          symbols.add(local)
        }
      }
      clause.removeRange(braceMatch.range).replace(",", " ").trim()
    } else {
      clause
    }
    if (withoutBraces.isNotEmpty()) {
      if (withoutBraces.startsWith("* as ")) {
        symbols.add(withoutBraces.removePrefix("* as ").trim())
      } else {
        symbols.add(withoutBraces.trim())
      }
    }
    return symbols.filter { it.isNotEmpty() }
  }

  private fun organizeEsModuleScript(scriptCode: String, extraUsageContext: String): String {
    val lines = scriptCode.lines()
    val statements = parseEsImports(lines, 0, 0)
    if (statements.isEmpty()) return scriptCode

    val indent = statements.first().rawLine.takeWhile { it == ' ' || it == '\t' }
    val importLineIndices = statements.map { it.lineIndex }.toSet()
    val bodyLines = lines.filterIndexed { index, _ -> index !in importLineIndices }
    val usageText = stripCommentsAndStrings(bodyLines.joinToString("\n")) + "\n" +
      stripHtmlComments(extraUsageContext)

    val mergedNamedByModule = linkedMapOf<String, MutableSet<String>>()
    val otherEntries = mutableListOf<Pair<String, String>>()

    for (stmt in statements) {
      val trimmed = stmt.rawLine.trim()
      if (stmt.isSideEffectOnly) {
        otherEntries.add(stmt.modulePath to "${indent}import '${stmt.modulePath}';")
        continue
      }
      val pureNamedMatch = Regex("""^import\s+\{([^\}]*)\}\s+from\s+['"]([^'"]+)['"]\s*;?$""").matchEntire(trimmed)
      if (pureNamedMatch != null) {
        val mod = pureNamedMatch.groupValues[2].trim()
        val specs = pureNamedMatch.groupValues[1].split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val usedSpecs = specs.filter { spec ->
          val local = if (" as " in spec) spec.substringAfter(" as ").trim() else spec.removePrefix("type ").trim()
          isSymbolUsedInWebCode(local, usageText)
        }
        if (usedSpecs.isNotEmpty()) {
          mergedNamedByModule.getOrPut(mod) { linkedSetOf() }.addAll(usedSpecs)
        }
      } else {
        val anyUsed = stmt.isWildcard || stmt.symbols.any { sym -> isSymbolUsedInWebCode(sym, usageText) }
        if (anyUsed) {
          val normalized = if (trimmed.endsWith(";")) trimmed else "$trimmed;"
          otherEntries.add(stmt.modulePath to "$indent$normalized")
        }
      }
    }

    val allFormatted = mutableListOf<Pair<String, String>>()
    allFormatted.addAll(otherEntries.distinctBy { it.second })
    for ((mod, specs) in mergedNamedByModule) {
      val sortedSpecs = specs.sortedBy { it.lowercase() }.joinToString(", ")
      allFormatted.add(mod to "${indent}import { $sortedSpecs } from '$mod';")
    }

    val isStyleImport: (String) -> Boolean = { mod ->
      mod.endsWith(".css", true) || mod.endsWith(".scss", true) || mod.endsWith(".sass", true)
    }

    val external = allFormatted
      .filter { !isStyleImport(it.first) && !it.first.startsWith(".") && !it.first.startsWith("@/") && !it.first.startsWith("~/") }
      .sortedBy { it.first.lowercase() }.map { it.second }
    val aliases = allFormatted
      .filter { !isStyleImport(it.first) && (it.first.startsWith("@/") || it.first.startsWith("~/")) }
      .sortedBy { it.first.lowercase() }.map { it.second }
    val relative = allFormatted
      .filter { !isStyleImport(it.first) && it.first.startsWith(".") }
      .sortedBy { it.first.lowercase() }.map { it.second }
    val styles = allFormatted
      .filter { isStyleImport(it.first) }
      .sortedBy { it.first.lowercase() }.map { it.second }

    val groupedImports = listOf(external, aliases, relative, styles)
      .filter { it.isNotEmpty() }
      .flatMapIndexed { idx, group -> if (idx == 0) group else listOf("") + group }

    val result = mutableListOf<String>()
    val preserveLeadingNewline = scriptCode.startsWith("\n")
    var restStart = 0
    while (restStart < bodyLines.size && bodyLines[restStart].isBlank()) restStart++
    if (preserveLeadingNewline) result.add("")
    if (groupedImports.isNotEmpty()) {
      result.addAll(groupedImports)
      if (restStart < bodyLines.size) result.add("")
    }
    if (restStart < bodyLines.size) result.addAll(bodyLines.subList(restStart, bodyLines.size))
    return result.joinToString("\n")
  }

  private fun analyzePythonImports(code: String): ImportAnalysis {
    val lines = code.lines()
    val statements = mutableListOf<ImportStatement>()
    var offset = 0
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      val endOffset = offset + line.length
      val fromMatch = Regex("""^from\s+(\S+)\s+import\s+(.+)$""").matchEntire(trimmed)
      val importMatch = Regex("""^import\s+(.+)$""").matchEntire(trimmed)
      if (fromMatch != null) {
        val mod = fromMatch.groupValues[1].trim()
        val itemsPart = fromMatch.groupValues[2].trim()
        val isWildcard = itemsPart == "*"
        val symbols = if (isWildcard) emptyList() else itemsPart.split(",").mapNotNull { part ->
          val p = part.trim()
          if (p.isEmpty()) null else if (" as " in p) p.substringAfter(" as ").trim() else p
        }
        statements.add(ImportStatement(idx, line, offset, endOffset, symbols, mod, isWildcard = isWildcard))
      } else if (importMatch != null) {
        val itemsPart = importMatch.groupValues[1].trim()
        val symbols = itemsPart.split(",").mapNotNull { part ->
          val p = part.trim()
          if (p.isEmpty()) null else if (" as " in p) p.substringAfter(" as ").trim() else p.substringBefore('.')
        }
        statements.add(ImportStatement(idx, line, offset, endOffset, symbols, itemsPart))
      }
      offset = endOffset + 1
    }
    if (statements.isEmpty()) return emptyAnalysis(code)

    val importLineIndices = statements.map { it.lineIndex }.toSet()
    val bodyLines = lines.filterIndexed { index, _ -> index !in importLineIndices }
    val strippedBody = stripPythonCommentsAndStrings(bodyLines.joinToString("\n"))

    val seenRaw = mutableSetOf<String>()
    val duplicates = mutableListOf<ImportStatement>()
    val unused = mutableListOf<ImportStatement>()
    for (stmt in statements) {
      if (!seenRaw.add(stmt.rawLine.trim())) duplicates.add(stmt)
      if (!stmt.isWildcard && stmt.symbols.isNotEmpty()) {
        val anyUsed = stmt.symbols.any { sym -> Regex("""\b${Regex.escape(sym)}\b""").containsMatchIn(strippedBody) }
        if (!anyUsed) unused.add(stmt)
      }
    }

    val mergedFrom = linkedMapOf<String, MutableSet<String>>()
    val plainImports = mutableListOf<Pair<String, String>>()
    val wildcardFroms = mutableListOf<Pair<String, String>>()

    for (stmt in statements) {
      val trimmed = stmt.rawLine.trim()
      val fromMatch = Regex("""^from\s+(\S+)\s+import\s+(.+)$""").matchEntire(trimmed)
      if (fromMatch != null) {
        val mod = fromMatch.groupValues[1].trim()
        val itemsPart = fromMatch.groupValues[2].trim()
        if (itemsPart == "*") {
          wildcardFroms.add(mod to "from $mod import *")
        } else {
          val parts = itemsPart.split(",").map { it.trim() }.filter { it.isNotEmpty() }
          val usedParts = parts.filter { p ->
            val sym = if (" as " in p) p.substringAfter(" as ").trim() else p
            Regex("""\b${Regex.escape(sym)}\b""").containsMatchIn(strippedBody)
          }
          if (usedParts.isNotEmpty()) mergedFrom.getOrPut(mod) { linkedSetOf() }.addAll(usedParts)
        }
      } else {
        val anyUsed = stmt.symbols.any { sym -> Regex("""\b${Regex.escape(sym)}\b""").containsMatchIn(strippedBody) }
        if (anyUsed) plainImports.add(stmt.modulePath.substringBefore(' ') to trimmed)
      }
    }

    val entries = mutableListOf<Triple<Int, String, String>>()
    for ((mod, line) in plainImports.distinctBy { it.second }) {
      val g = if (mod.substringBefore('.') in pythonStdLib) 0 else 1
      entries.add(Triple(g, "0_${mod.lowercase()}", line))
    }
    for ((mod, specs) in mergedFrom) {
      val g = when {
        mod.startsWith(".") -> 2
        mod.substringBefore('.') in pythonStdLib -> 0
        else -> 1
      }
      val sortedSpecs = specs.sortedBy { it.lowercase() }.joinToString(", ")
      entries.add(Triple(g, "1_${mod.lowercase()}", "from $mod import $sortedSpecs"))
    }
    for ((mod, line) in wildcardFroms.distinctBy { it.second }) {
      val g = if (mod.startsWith(".")) 2 else if (mod.substringBefore('.') in pythonStdLib) 0 else 1
      entries.add(Triple(g, "1_${mod.lowercase()}", line))
    }

    val grouped = listOf(0, 1, 2)
      .map { g -> entries.filter { it.first == g }.sortedBy { it.second }.map { it.third } }
      .filter { it.isNotEmpty() }
      .flatMapIndexed { idx, group -> if (idx == 0) group else listOf("") + group }

    var restStart = 0
    while (restStart < bodyLines.size && bodyLines[restStart].isBlank()) restStart++
    val rebuilt = mutableListOf<String>()
    if (grouped.isNotEmpty()) {
      rebuilt.addAll(grouped)
      if (restStart < bodyLines.size) rebuilt.add("")
    }
    if (restStart < bodyLines.size) rebuilt.addAll(bodyLines.subList(restStart, bodyLines.size))
    val organizedCode = rebuilt.joinToString("\n")

    val first = statements.minOf { it.lineIndex }
    val last = statements.maxOf { it.lineIndex }
    return ImportAnalysis(
      statements = statements,
      unusedStatements = unused,
      duplicateStatements = duplicates,
      isSortedAndGrouped = organizedCode == code && unused.isEmpty() && duplicates.isEmpty(),
      organizedCode = organizedCode,
      diffBefore = lines.subList(first, (last + 1).coerceAtMost(lines.size)).joinToString("\n"),
      diffAfter = if (grouped.isEmpty()) "(no imports needed)" else grouped.joinToString("\n"),
    )
  }

  private fun analyzeCppIncludes(code: String): ImportAnalysis {
    val lines = code.lines()
    val statements = mutableListOf<ImportStatement>()
    var offset = 0
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      val endOffset = offset + line.length
      val m = Regex("""^#include\s+([<"][^>"]+[>"])\s*$""").matchEntire(trimmed)
      if (m != null) {
        statements.add(
          ImportStatement(
            lineIndex = idx,
            rawLine = line,
            startOffset = offset,
            endOffset = endOffset,
            symbols = emptyList(),
            modulePath = m.groupValues[1],
            isSideEffectOnly = true,
          )
        )
      }
      offset = endOffset + 1
    }
    if (statements.isEmpty()) return emptyAnalysis(code)

    val seen = mutableSetOf<String>()
    val duplicates = mutableListOf<ImportStatement>()
    for (stmt in statements) {
      if (!seen.add(stmt.rawLine.trim())) duplicates.add(stmt)
    }

    val includeLineIndices = statements.map { it.lineIndex }.toSet()
    val bodyLines = lines.filterIndexed { index, _ -> index !in includeLineIndices }

    val uniqueIncludes = statements.map { it.modulePath to "#include ${it.modulePath}" }.distinctBy { it.second }
    val localHeaders = uniqueIncludes.filter { it.first.startsWith("\"") }
      .sortedBy { it.first.lowercase() }.map { it.second }
    val thirdPartyAngle = uniqueIncludes.filter {
      it.first.startsWith("<") && it.first.removeSurrounding("<", ">") !in cppStlHeaders
    }.sortedBy { it.first.lowercase() }.map { it.second }
    val stlHeaders = uniqueIncludes.filter {
      it.first.startsWith("<") && it.first.removeSurrounding("<", ">") in cppStlHeaders
    }.sortedBy { it.first.lowercase() }.map { it.second }

    val grouped = listOf(localHeaders, thirdPartyAngle, stlHeaders)
      .filter { it.isNotEmpty() }
      .flatMapIndexed { idx, group -> if (idx == 0) group else listOf("") + group }

    // Preserve #pragma once at top if present
    val pragmaIdx = bodyLines.indexOfFirst { it.trim() == "#pragma once" }
    val rebuilt = mutableListOf<String>()
    if (pragmaIdx >= 0) {
      for (i in 0..pragmaIdx) rebuilt.add(bodyLines[i])
      var restStart = pragmaIdx + 1
      while (restStart < bodyLines.size && bodyLines[restStart].isBlank()) restStart++
      if (grouped.isNotEmpty()) {
        rebuilt.add("")
        rebuilt.addAll(grouped)
      }
      if (restStart < bodyLines.size) {
        rebuilt.add("")
        rebuilt.addAll(bodyLines.subList(restStart, bodyLines.size))
      }
    } else {
      var restStart = 0
      while (restStart < bodyLines.size && bodyLines[restStart].isBlank()) restStart++
      if (grouped.isNotEmpty()) {
        rebuilt.addAll(grouped)
        if (restStart < bodyLines.size) rebuilt.add("")
      }
      if (restStart < bodyLines.size) rebuilt.addAll(bodyLines.subList(restStart, bodyLines.size))
    }
    val organizedCode = rebuilt.joinToString("\n")
    val first = statements.minOf { it.lineIndex }
    val last = statements.maxOf { it.lineIndex }
    return ImportAnalysis(
      statements = statements,
      unusedStatements = emptyList(),
      duplicateStatements = duplicates,
      isSortedAndGrouped = organizedCode == code && duplicates.isEmpty(),
      organizedCode = organizedCode,
      diffBefore = lines.subList(first, (last + 1).coerceAtMost(lines.size)).joinToString("\n"),
      diffAfter = grouped.joinToString("\n"),
    )
  }

  private fun analyzeCssImports(code: String): ImportAnalysis {
    val lines = code.lines()
    val statements = mutableListOf<ImportStatement>()
    var offset = 0
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      val endOffset = offset + line.length
      val m = Regex("""^@(import|use)\s+['"]?([^'";]+)['"]?.*;?$""").matchEntire(trimmed)
      if (m != null) {
        val path = m.groupValues[2].trim().trim('\'', '"')
        statements.add(ImportStatement(idx, line, offset, endOffset, emptyList(), path, isSideEffectOnly = true))
      }
      offset = endOffset + 1
    }
    if (statements.isEmpty()) return emptyAnalysis(code)

    val seen = mutableSetOf<String>()
    val duplicates = mutableListOf<ImportStatement>()
    for (stmt in statements) if (!seen.add(stmt.rawLine.trim())) duplicates.add(stmt)

    val importLineIndices = statements.map { it.lineIndex }.toSet()
    val bodyLines = lines.filterIndexed { index, _ -> index !in importLineIndices }

    val uniqueLines = statements.map { it.modulePath to it.rawLine.trim() }.distinctBy { it.second }
    val externalCss = uniqueLines.filter { !it.first.startsWith(".") }.sortedBy { it.first.lowercase() }.map { it.second }
    val localCss = uniqueLines.filter { it.first.startsWith(".") }.sortedBy { it.first.lowercase() }.map { it.second }
    val grouped = listOf(externalCss, localCss).filter { it.isNotEmpty() }
      .flatMapIndexed { idx, group -> if (idx == 0) group else listOf("") + group }

    var restStart = 0
    while (restStart < bodyLines.size && bodyLines[restStart].isBlank()) restStart++
    val organizedLines = mutableListOf<String>()
    organizedLines.addAll(grouped)
    if (grouped.isNotEmpty() && restStart < bodyLines.size) organizedLines.add("")
    if (restStart < bodyLines.size) organizedLines.addAll(bodyLines.subList(restStart, bodyLines.size))
    val organizedCode = organizedLines.joinToString("\n")

    val first = statements.minOf { it.lineIndex }
    val last = statements.maxOf { it.lineIndex }
    return ImportAnalysis(
      statements = statements,
      unusedStatements = emptyList(),
      duplicateStatements = duplicates,
      isSortedAndGrouped = organizedCode == code && duplicates.isEmpty(),
      organizedCode = organizedCode,
      diffBefore = lines.subList(first, (last + 1).coerceAtMost(lines.size)).joinToString("\n"),
      diffAfter = grouped.joinToString("\n"),
    )
  }

  private fun analyzeHtmlHeadTags(code: String): ImportAnalysis {
    val lines = code.lines()
    val statements = mutableListOf<ImportStatement>()
    var offset = 0
    for ((idx, line) in lines.withIndex()) {
      val trimmed = line.trim()
      val endOffset = offset + line.length
      val linkMatch = Regex("""^<link\b[^>]*href=['"]([^'"]+)['"][^>]*/?>$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
      val scriptMatch = Regex("""^<script\b[^>]*src=['"]([^'"]+)['"][^>]*>\s*</script>$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
      val path = linkMatch?.groupValues?.get(1) ?: scriptMatch?.groupValues?.get(1)
      if (path != null) {
        statements.add(ImportStatement(idx, line, offset, endOffset, emptyList(), path, isSideEffectOnly = true))
      }
      offset = endOffset + 1
    }
    if (statements.size <= 1) return emptyAnalysis(code)

    val seen = mutableSetOf<String>()
    val duplicates = mutableListOf<ImportStatement>()
    for (stmt in statements) if (!seen.add(stmt.rawLine.trim())) duplicates.add(stmt)

    val linkStmts = statements.filter { it.rawLine.trim().lowercase().startsWith("<link") }
      .distinctBy { it.rawLine.trim() }.sortedBy { it.modulePath.lowercase() }
    val scriptStmts = statements.filter { it.rawLine.trim().lowercase().startsWith("<script") }
      .distinctBy { it.rawLine.trim() }.sortedBy { it.modulePath.lowercase() }

    val orderedTags = (linkStmts + scriptStmts).map { it.rawLine }
    val originalIndices = statements.map { it.lineIndex }.sorted()
    val rebuilt = lines.toMutableList()
    val toRemove = mutableSetOf<Int>()
    for ((slotIdx, lineIdx) in originalIndices.withIndex()) {
      if (slotIdx < orderedTags.size) rebuilt[lineIdx] = orderedTags[slotIdx] else toRemove.add(lineIdx)
    }
    val organizedCode = rebuilt.filterIndexed { index, _ -> index !in toRemove }.joinToString("\n")
    val first = originalIndices.first()
    val last = originalIndices.last()

    return ImportAnalysis(
      statements = statements,
      unusedStatements = emptyList(),
      duplicateStatements = duplicates,
      isSortedAndGrouped = organizedCode == code && duplicates.isEmpty(),
      organizedCode = organizedCode,
      diffBefore = lines.subList(first, (last + 1).coerceAtMost(lines.size)).joinToString("\n"),
      diffAfter = orderedTags.joinToString("\n") { it.trim() },
    )
  }

  private fun extractEsImportPreview(organizedCode: String): String {
    val lines = organizedCode.lines()
    val stmts = parseEsImports(lines, 0, 0)
    if (stmts.isEmpty()) return "(no imports needed)"
    val first = stmts.minOf { it.lineIndex }
    val last = stmts.maxOf { it.lineIndex }
    return lines.subList(first, (last + 1).coerceAtMost(lines.size)).joinToString("\n")
  }

  private fun stripCommentsAndStrings(code: String): String {
    var s = code
    s = s.replace(Regex("""/\*[\s\S]*?\*/"""), " ")
    s = s.replace(Regex("""//[^\n]*"""), " ")
    s = s.replace(Regex(""""(?:\\.|[^"\\])*""""), " ")
    s = s.replace(Regex("""'(?:\\.|[^'\\])*'"""), " ")
    s = s.replace(Regex("""`[\s\S]*?`"""), " ")
    return s
  }

  private fun stripPythonCommentsAndStrings(code: String): String {
    var s = code
    s = s.replace(Regex("""\"\"\"[\s\S]*?\"\"\""""), " ")
    s = s.replace(Regex("""#[^\n]*"""), " ")
    s = s.replace(Regex(""""(?:\\.|[^"\\])*""""), " ")
    s = s.replace(Regex("""'(?:\\.|[^'\\])*'"""), " ")
    return s
  }

  private fun stripHtmlComments(code: String): String {
    return code.replace(Regex("""<!--[\s\S]*?-->"""), " ")
  }
}
