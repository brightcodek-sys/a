package com.example.engine

object CleanCodeAnalyzer {

  fun analyze(code: String, language: Language, config: LintConfig = LintConfig()): AnalysisResult {
    val diagnostics = mutableListOf<LintDiagnostic>()
    val lines = code.lines()
    val lineOffsets = computeLineOffsets(lines)

    // 1. Import & Resource Tag Organization
    val importAnalysis = ImportOrganizer.analyze(code, language)
    if (config.checkUnusedImports) {
      for (unused in importAnalysis.unusedStatements) {
        diagnostics.add(
          LintDiagnostic(
            id = "unused_import_${unused.lineIndex}",
            ruleId = "UNUSED_IMPORT",
            title = "Unused import",
            message = "Symbol(s) ${unused.symbols.joinToString(", ")} from '${unused.modulePath}' are never referenced.",
            severity = LintSeverity.WARNING,
            category = LintCategory.IMPORTS,
            line = unused.lineIndex + 1,
            startOffset = unused.startOffset,
            endOffset = unused.endOffset,
            snippet = unused.rawLine.trim(),
            fix = CodeFix(
              title = "Remove unused import",
              replacementCode = removeLine(lines, unused.lineIndex),
              diffBefore = unused.rawLine.trim(),
              diffAfter = "(line removed)",
              isSafeAutoFix = true,
            ),
          )
        )
      }
      for (dup in importAnalysis.duplicateStatements) {
        diagnostics.add(
          LintDiagnostic(
            id = "dup_import_${dup.lineIndex}",
            ruleId = "DUPLICATE_IMPORT",
            title = "Duplicate import",
            message = "'${dup.rawLine.trim()}' is already imported earlier in this file.",
            severity = LintSeverity.ERROR,
            category = LintCategory.IMPORTS,
            line = dup.lineIndex + 1,
            startOffset = dup.startOffset,
            endOffset = dup.endOffset,
            snippet = dup.rawLine.trim(),
            fix = CodeFix(
              title = "Remove duplicate",
              replacementCode = removeLine(lines, dup.lineIndex),
              diffBefore = dup.rawLine.trim(),
              diffAfter = "(duplicate removed)",
              isSafeAutoFix = true,
            ),
          )
        )
      }
    }

    if (config.checkImportOrder && !importAnalysis.isSortedAndGrouped && importAnalysis.statements.isNotEmpty()) {
      val firstImport = importAnalysis.statements.first()
      diagnostics.add(
        LintDiagnostic(
          id = "unsorted_imports",
          ruleId = "ORGANIZE_IMPORTS",
          title = if (language == Language.HTML) "Head links/scripts can be sorted" else "Imports can be organized",
          message = "Imports can be deduplicated, pruned, merged, and grouped alphabetically.",
          severity = LintSeverity.REFACTOR,
          category = LintCategory.IMPORTS,
          line = firstImport.lineIndex + 1,
          startOffset = firstImport.startOffset,
          endOffset = firstImport.endOffset,
          snippet = firstImport.rawLine.trim(),
          fix = CodeFix(
            title = "Organize imports",
            replacementCode = importAnalysis.organizedCode,
            diffBefore = importAnalysis.diffBefore,
            diffAfter = importAnalysis.diffAfter,
            isSafeAutoFix = true,
          ),
        )
      )
    }

    for (stmt in importAnalysis.statements) {
      if (stmt.isWildcard) {
        diagnostics.add(
          LintDiagnostic(
            id = "wildcard_${stmt.lineIndex}",
            ruleId = "NO_WILDCARD_IMPORT",
            title = "Avoid wildcard import",
            message = "Named imports enable better tree-shaking and smaller web bundles.",
            severity = LintSeverity.WARNING,
            category = LintCategory.IMPORTS,
            line = stmt.lineIndex + 1,
            startOffset = stmt.startOffset,
            endOffset = stmt.endOffset,
            snippet = stmt.rawLine.trim(),
            fix = null,
          )
        )
      }
    }

    // 2. Language-specific rules
    when (language) {
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX -> {
        analyzeScriptLines(code, lines, lineOffsets, language, config, diagnostics, 0, lines.size)
      }
      Language.VUE -> {
        analyzeVueFile(code, lines, lineOffsets, config, diagnostics)
      }
      Language.HTML -> {
        analyzeMarkupLines(lines, lineOffsets, isVue = false, diagnostics = diagnostics)
      }
      Language.CSS, Language.SCSS -> {
        analyzeStyleLines(lines, lineOffsets, diagnostics)
      }
      Language.PYTHON -> {
        PythonAndCppRules.analyzePython(code, lines, lineOffsets, config, diagnostics)
      }
      Language.CPP -> {
        PythonAndCppRules.analyzeCpp(code, lines, lineOffsets, config, diagnostics)
      }
      Language.JSON -> {
        analyzeJsonLines(code, lines, lineOffsets, diagnostics)
      }
    }

    // 3. Long line style check (skip JSON data blobs)
    if (config.checkLineLength && language != Language.JSON) {
      for ((idx, line) in lines.withIndex()) {
        val trimmed = line.trim()
        if (line.length > config.maxLineLength &&
          !trimmed.startsWith("import ") &&
          !trimmed.startsWith("#include") &&
          !trimmed.startsWith("<link")
        ) {
          diagnostics.add(
            LintDiagnostic(
              id = "long_line_$idx",
              ruleId = "MAX_LINE_LENGTH",
              title = "Line exceeds ${config.maxLineLength} chars (${line.length})",
              message = "Wrap long lines or attributes for cleaner code review and readability.",
              severity = LintSeverity.REFACTOR,
              category = LintCategory.STYLE,
              line = idx + 1,
              startOffset = lineOffsets[idx] + config.maxLineLength,
              endOffset = lineOffsets[idx] + line.length,
              snippet = line.trim().take(60) + "...",
              fix = null,
            )
          )
        }
      }
    }

    val sortedDiagnostics = diagnostics.sortedWith(
      compareBy<LintDiagnostic> { it.severity.ordinal }.thenBy { it.line }
    )

    val errors = sortedDiagnostics.count { it.severity == LintSeverity.ERROR }
    val warnings = sortedDiagnostics.count { it.severity == LintSeverity.WARNING }
    val refactors = sortedDiagnostics.count { it.severity == LintSeverity.REFACTOR }
    val importIssues = sortedDiagnostics.count { it.category == LintCategory.IMPORTS }
    val penalty = errors * 14 + warnings * 7 + refactors * 4
    val cleanScore = (100 - penalty).coerceIn(12, 100)

    return AnalysisResult(
      diagnostics = sortedDiagnostics,
      cleanScore = cleanScore,
      errorCount = errors,
      warningCount = warnings,
      refactorCount = refactors,
      importIssueCount = importIssues,
      isImportsOrganized = importAnalysis.isSortedAndGrouped,
    )
  }

  private fun analyzeVueFile(
    code: String,
    lines: List<String>,
    lineOffsets: IntArray,
    config: LintConfig,
    diagnostics: MutableList<LintDiagnostic>,
  ) {
    // Template region
    val templateStart = lines.indexOfFirst { it.trim().startsWith("<template") }
    val templateEnd = lines.indexOfFirst { it.trim().startsWith("</template") }
    if (templateStart >= 0 && templateEnd > templateStart) {
      analyzeMarkupLines(
        lines = lines,
        lineOffsets = lineOffsets,
        isVue = true,
        diagnostics = diagnostics,
        startIdx = templateStart,
        endIdx = templateEnd + 1,
      )
    }

    // Script region
    val scriptStart = lines.indexOfFirst { it.trim().startsWith("<script") }
    val scriptEnd = lines.indexOfFirst { it.trim().startsWith("</script") }
    if (scriptStart >= 0 && scriptEnd > scriptStart) {
      analyzeScriptLines(
        fullCode = code,
        lines = lines,
        lineOffsets = lineOffsets,
        language = Language.VUE,
        config = config,
        diagnostics = diagnostics,
        startIdx = scriptStart + 1,
        endIdx = scriptEnd,
      )
    }

    // Style region
    val styleStart = lines.indexOfFirst { it.trim().startsWith("<style") }
    val styleEnd = lines.indexOfFirst { it.trim().startsWith("</style") }
    if (styleStart >= 0 && styleEnd > styleStart) {
      analyzeStyleLines(
        lines = lines,
        lineOffsets = lineOffsets,
        diagnostics = diagnostics,
        startIdx = styleStart + 1,
        endIdx = styleEnd,
      )
    }
  }

  private fun analyzeScriptLines(
    fullCode: String,
    lines: List<String>,
    lineOffsets: IntArray,
    language: Language,
    config: LintConfig,
    diagnostics: MutableList<LintDiagnostic>,
    startIdx: Int,
    endIdx: Int,
  ) {
    val strippedLines = lines.map { stripJsComment(it) }

    // Mutability: var -> const/let, let -> const
    if (config.checkMutability) {
      val varRegex = Regex("""^(\s*)(var|let)\s+([A-Za-z_$][A-Za-z0-9_$]*)\b(.*)$""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        val m = varRegex.matchEntire(line) ?: continue
        val indent = m.groupValues[1]
        val kw = m.groupValues[2]
        val name = m.groupValues[3]
        val rest = m.groupValues[4]
        val reassigned = isJsVarReassigned(name, strippedLines, idx, endIdx)

        if (kw == "var") {
          val replacementKw = if (reassigned) "let" else "const"
          val fixedLine = "$indent$replacementKw $name$rest"
          val start = lineOffsets[idx] + indent.length
          diagnostics.add(
            LintDiagnostic(
              id = "no_var_$idx",
              ruleId = "NO_VAR",
              title = "Avoid legacy 'var' declaration",
              message = "'var' is function-scoped and error-prone. Replace '$name' with block-scoped '$replacementKw'.",
              severity = LintSeverity.ERROR,
              category = LintCategory.CLEAN_CODE,
              line = idx + 1,
              startOffset = start,
              endOffset = start + 3,
              snippet = line.trim(),
              fix = CodeFix(
                title = "Convert 'var' to '$replacementKw'",
                replacementCode = replaceLine(lines, idx, fixedLine),
                diffBefore = line.trim(),
                diffAfter = fixedLine.trim(),
                isSafeAutoFix = true,
              ),
            )
          )
        } else if (kw == "let" && !reassigned) {
          val fixedLine = "${indent}const $name$rest"
          val start = lineOffsets[idx] + indent.length
          diagnostics.add(
            LintDiagnostic(
              id = "prefer_const_$idx",
              ruleId = "PREFER_CONST",
              title = "'let $name' is never reassigned",
              message = "Use 'const' for bindings that are never reassigned to make intent clear.",
              severity = LintSeverity.WARNING,
              category = LintCategory.CLEAN_CODE,
              line = idx + 1,
              startOffset = start,
              endOffset = start + 3,
              snippet = line.trim(),
              fix = CodeFix(
                title = "Convert 'let' to 'const'",
                replacementCode = replaceLine(lines, idx, fixedLine),
                diffBefore = line.trim(),
                diffAfter = fixedLine.trim(),
                isSafeAutoFix = true,
              ),
            )
          )
        }
      }
    }

    // Loose equality == / !=
    if (config.checkRedundantLogic) {
      val looseEqRegex = Regex("""([^=!<>])(==|!=)([^=])""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        val trimmed = line.trim()
        if (trimmed.startsWith("//") || trimmed.startsWith("*")) continue
        val m = looseEqRegex.find(line) ?: continue
        val op = m.groupValues[2]
        val strictOp = if (op == "==") "===" else "!=="
        val fixedLine = line.replaceFirst(looseEqRegex, "$1$strictOp$3")
        val opOffset = lineOffsets[idx] + m.range.first + 1
        diagnostics.add(
          LintDiagnostic(
            id = "strict_eq_$idx",
            ruleId = "EQEQEQ",
            title = "Use strict equality '$strictOp'",
            message = "Loose '$op' coerces types unexpectedly in JS. Prefer '$strictOp'.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = opOffset,
            endOffset = opOffset + op.length,
            snippet = trimmed,
            fix = CodeFix(
              title = "Replace '$op' with '$strictOp'",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Redundant boolean compare (=== true / == false)
      val boolCmp = Regex("""\b([A-Za-z_$][A-Za-z0-9_$.]*)\s*(===|==|!==|!=)\s*(true|false)\b""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        val m = boolCmp.find(line) ?: continue
        val ident = m.groupValues[1]
        val op = m.groupValues[2]
        val b = m.groupValues[3]
        val negate = ((op == "==" || op == "===") && b == "false") ||
          ((op == "!=" || op == "!==") && b == "true")
        val replacement = if (negate) "!$ident" else ident
        val fixedLine = line.replaceRange(m.range, replacement)
        diagnostics.add(
          LintDiagnostic(
            id = "bool_cmp_$idx",
            ruleId = "NO_REDUNDANT_BOOLEAN",
            title = "Simplify boolean comparison",
            message = "Comparing '${m.value}' is redundant; evaluate '$replacement' directly.",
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

      // String concatenation -> template literal refactoring
      val concatRegex = Regex("""(['"])([^'"`]{2,})\1\s*\+\s*([A-Za-z_$][A-Za-z0-9_$.]*)""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        if (line.trim().startsWith("//")) continue
        val m = concatRegex.find(line) ?: continue
        val textPart = m.groupValues[2]
        val exprPart = m.groupValues[3]
        val templateLiteral = "`$textPart\${$exprPart}`"
        val fixedLine = line.replaceRange(m.range, templateLiteral)
        diagnostics.add(
          LintDiagnostic(
            id = "template_lit_$idx",
            ruleId = "PREFER_TEMPLATE",
            title = "Convert concatenation to template literal",
            message = "Template literals are cleaner and easier to read than '+' string concatenation.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + m.range.first,
            endOffset = lineOffsets[idx] + m.range.last + 1,
            snippet = line.trim(),
            fix = CodeFix(
              title = "Use template literal",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = line.trim(),
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Redundant if (cond) { return true; } else { return false; }
      val ifBoolPattern = Regex(
        """([ \t]*)if\s*\((.+?)\)\s*\{?\s*\n\1[ \t]+return\s+true;?\s*\n\1\}?\s*else\s*\{?\s*\n\1[ \t]+return\s+false;?\s*\n(?:\1\}\s*)?"""
      )
      ifBoolPattern.findAll(fullCode).forEachIndexed { n, match ->
        val indent = match.groupValues[1]
        val cond = match.groupValues[2].trim()
        val replacement = "${indent}return $cond;"
        val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
        diagnostics.add(
          LintDiagnostic(
            id = "if_bool_${lineNum}_$n",
            ruleId = "SIMPLIFY_BOOLEAN_RETURN",
            title = "Collapse redundant if/else return",
            message = "Return '$cond' directly instead of an if/else returning true/false.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = lineNum,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            snippet = "if ($cond) return true else return false",
            fix = CodeFix(
              title = "Replace with 'return $cond;'",
              replacementCode = fullCode.replaceRange(match.range, replacement),
              diffBefore = match.value.trim(),
              diffAfter = replacement.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }
    }

    // Console debug logs
    if (config.checkDebugLogs) {
      val consoleRegex = Regex("""^\s*console\.(log|debug|warn)\s*\(.*\)\s*;?\s*$""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        if (consoleRegex.matches(line)) {
          diagnostics.add(
            LintDiagnostic(
              id = "console_log_$idx",
              ruleId = "NO_CONSOLE",
              title = "Remove console debug statement",
              message = "Leftover console calls clutter browser DevTools and leak internal state.",
              severity = LintSeverity.WARNING,
              category = LintCategory.CLEAN_CODE,
              line = idx + 1,
              startOffset = lineOffsets[idx] + line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0),
              endOffset = lineOffsets[idx] + line.length,
              snippet = line.trim(),
              fix = CodeFix(
                title = "Remove console call",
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

    // Empty catch
    if (config.checkEmptyCatch) {
      val emptyCatch = Regex("""catch\s*(?:\([^)]*\))?\s*\{\s*\}""")
      emptyCatch.findAll(fullCode).forEachIndexed { n, match ->
        val lineNum = fullCode.substring(0, match.range.first).count { it == '\n' } + 1
        val replacement = match.value.replace("}", "\n  throw err;\n}")
        diagnostics.add(
          LintDiagnostic(
            id = "empty_catch_${lineNum}_$n",
            ruleId = "NO_EMPTY_CATCH",
            title = "Empty catch block swallows errors",
            message = "Handle or rethrow errors inside catch blocks rather than failing silently.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = lineNum,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            snippet = match.value.trim(),
            fix = CodeFix(
              title = "Rethrow caught error",
              replacementCode = fullCode.replaceRange(match.range, replacement),
              diffBefore = match.value.trim(),
              diffAfter = replacement.trim(),
              isSafeAutoFix = false,
            ),
          )
        )
      }
    }

    // Deep nesting
    if (config.checkDeepNesting) {
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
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

    // Magic numbers
    if (config.checkMagicNumbers) {
      val magicRegex = Regex("""(?<![A-Za-z0-9_.])\b([3-9]|[1-9][0-9]+(?:\.[0-9]+)?)\b(?![A-Za-z0-9_])""")
      for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
        val line = lines[idx]
        val trimmed = line.trim()
        if (trimmed.startsWith("//") || trimmed.startsWith("import ") || trimmed.startsWith("const ")) continue
        val m = magicRegex.find(strippedLines[idx]) ?: continue
        val numStr = m.groupValues[1]
        if (numStr == "10" || numStr == "100" || numStr == "0" || numStr == "1" || numStr == "2") continue
        val indent = line.takeWhile { it.isWhitespace() }
        val constDecl = "${indent}const THRESHOLD_VALUE = $numStr;"
        val updatedLine = line.replaceRange(m.range, "THRESHOLD_VALUE")
        val newLines = lines.toMutableList().apply {
          this[idx] = updatedLine
          add(idx, constDecl)
        }
        diagnostics.add(
          LintDiagnostic(
            id = "magic_num_$idx",
            ruleId = "NO_MAGIC_NUMBER",
            title = "Extract magic number '$numStr'",
            message = "Name numeric literal '$numStr' as a constant so its purpose is self-documenting.",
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

  private fun analyzeMarkupLines(
    lines: List<String>,
    lineOffsets: IntArray,
    isVue: Boolean,
    diagnostics: MutableList<LintDiagnostic>,
    startIdx: Int = 0,
    endIdx: Int = lines.size,
  ) {
    for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
      val line = lines[idx]
      val trimmed = line.trim()
      if (trimmed.startsWith("<!--")) continue

      // <img> missing alt
      val imgRegex = Regex("""<img\b([^>]*)>""", RegexOption.IGNORE_CASE)
      val imgMatch = imgRegex.find(line)
      if (imgMatch != null && !imgMatch.groupValues[1].contains(Regex("""\balt\s*=""", RegexOption.IGNORE_CASE))) {
        val fixedLine = line.replaceRange(imgMatch.range, "<img${imgMatch.groupValues[1]} alt=\"\">")
        diagnostics.add(
          LintDiagnostic(
            id = "img_alt_$idx",
            ruleId = "A11Y_IMG_ALT",
            title = "<img> missing alt attribute",
            message = "Add an alt attribute for screen readers and SEO accessibility.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + imgMatch.range.first,
            endOffset = lineOffsets[idx] + imgMatch.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Add alt attribute",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // target="_blank" without rel="noopener noreferrer"
      if (trimmed.contains("target=\"_blank\"", ignoreCase = true) && !trimmed.contains("noopener", ignoreCase = true)) {
        val fixedLine = line.replace("target=\"_blank\"", "target=\"_blank\" rel=\"noopener noreferrer\"")
        val pos = line.indexOf("target=\"_blank\"", ignoreCase = true).coerceAtLeast(0)
        diagnostics.add(
          LintDiagnostic(
            id = "rel_noopener_$idx",
            ruleId = "SEC_NOOPENER",
            title = "External link missing rel=\"noopener\"",
            message = "Links with target=\"_blank\" should include rel=\"noopener noreferrer\" to prevent tabnabbing.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + pos,
            endOffset = lineOffsets[idx] + pos + 15,
            snippet = trimmed,
            fix = CodeFix(
              title = "Add rel=\"noopener noreferrer\"",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // <button> missing type attribute
      val btnMatch = Regex("""<button\b([^>]*)>""", RegexOption.IGNORE_CASE).find(line)
      if (btnMatch != null && !btnMatch.groupValues[1].contains(Regex("""\btype\s*=""", RegexOption.IGNORE_CASE))) {
        val fixedLine = line.replaceRange(btnMatch.range, "<button type=\"button\"${btnMatch.groupValues[1]}>")
        diagnostics.add(
          LintDiagnostic(
            id = "btn_type_$idx",
            ruleId = "HTML_BUTTON_TYPE",
            title = "<button> missing explicit type",
            message = "Specify type=\"button\" or type=\"submit\" so buttons do not submit forms unexpectedly.",
            severity = LintSeverity.WARNING,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + btnMatch.range.first,
            endOffset = lineOffsets[idx] + btnMatch.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Add type=\"button\"",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Inline style="..."
      val inlineStyleMatch = Regex("""\sstyle\s*=\s*["'][^"']*["']""").find(line)
      if (inlineStyleMatch != null) {
        diagnostics.add(
          LintDiagnostic(
            id = "inline_style_$idx",
            ruleId = "NO_INLINE_STYLE",
            title = "Avoid inline style attribute",
            message = "Move inline CSS into reusable stylesheet classes for cleaner separation of concerns.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.REFACTORING,
            line = idx + 1,
            startOffset = lineOffsets[idx] + inlineStyleMatch.range.first,
            endOffset = lineOffsets[idx] + inlineStyleMatch.range.last + 1,
            snippet = trimmed,
            fix = null,
          )
        )
      }

      // Vue v-for missing :key
      if (isVue && trimmed.contains("v-for=") && !trimmed.contains(":key=") && !trimmed.contains("v-bind:key=")) {
        val vForPos = line.indexOf("v-for=").coerceAtLeast(0)
        val itemVar = Regex("""v-for\s*=\s*["']\(?([A-Za-z_][A-Za-z0-9_]*)""").find(line)?.groupValues?.get(1) ?: "item"
        val fixedLine = line.replaceFirst("v-for=", ":key=\"$itemVar.id\" v-for=")
        diagnostics.add(
          LintDiagnostic(
            id = "vue_vfor_key_$idx",
            ruleId = "VUE_REQUIRE_V_FOR_KEY",
            title = "v-for directive missing :key",
            message = "Vue requires an explicit :key binding with v-for to track DOM nodes efficiently.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + vForPos,
            endOffset = lineOffsets[idx] + (vForPos + 6).coerceAtMost(line.length),
            snippet = trimmed,
            fix = CodeFix(
              title = "Add :key=\"$itemVar.id\"",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = false,
            ),
          )
        )
      }
    }
  }

  private fun analyzeStyleLines(
    lines: List<String>,
    lineOffsets: IntArray,
    diagnostics: MutableList<LintDiagnostic>,
    startIdx: Int = 0,
    endIdx: Int = lines.size,
  ) {
    for (idx in startIdx until endIdx.coerceAtMost(lines.size)) {
      val line = lines[idx]
      val trimmed = line.trim()
      if (trimmed.startsWith("/*") || trimmed.startsWith("//")) continue

      // !important flag
      val impIdx = line.indexOf("!important")
      if (impIdx >= 0) {
        val fixedLine = line.replace(Regex("""\s*!important"""), "")
        diagnostics.add(
          LintDiagnostic(
            id = "css_important_$idx",
            ruleId = "NO_IMPORTANT",
            title = "Avoid !important override",
            message = "!important breaks CSS cascade predictability. Refactor selector specificity instead.",
            severity = LintSeverity.WARNING,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + impIdx,
            endOffset = lineOffsets[idx] + impIdx + 10,
            snippet = trimmed,
            fix = CodeFix(
              title = "Remove !important",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Redundant unit on zero (0px, 0rem, 0em)
      val zeroUnitMatch = Regex("""\b0(px|rem|em|pt)\b""").find(line)
      if (zeroUnitMatch != null) {
        val fixedLine = line.replaceRange(zeroUnitMatch.range, "0")
        diagnostics.add(
          LintDiagnostic(
            id = "css_zero_unit_$idx",
            ruleId = "LENGTH_ZERO_NO_UNIT",
            title = "Drop unit on zero value '${zeroUnitMatch.value}'",
            message = "Zero lengths do not require units in CSS; use '0' for cleaner rules.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.STYLE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + zeroUnitMatch.range.first,
            endOffset = lineOffsets[idx] + zeroUnitMatch.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Simplify '${zeroUnitMatch.value}' to '0'",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = trimmed,
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }

      // Hex color shorthand (#ffffff -> #fff)
      val hexMatch = Regex("""#([0-9a-fA-F])\1([0-9a-fA-F])\2([0-9a-fA-F])\3\b""").find(line)
      if (hexMatch != null) {
        val shortHex = "#${hexMatch.groupValues[1]}${hexMatch.groupValues[2]}${hexMatch.groupValues[3]}"
        val fixedLine = line.replaceRange(hexMatch.range, shortHex)
        diagnostics.add(
          LintDiagnostic(
            id = "css_short_hex_$idx",
            ruleId = "COLOR_HEX_LENGTH",
            title = "Use shorthand hex '$shortHex'",
            message = "'${hexMatch.value}' can be shortened to '$shortHex'.",
            severity = LintSeverity.REFACTOR,
            category = LintCategory.STYLE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + hexMatch.range.first,
            endOffset = lineOffsets[idx] + hexMatch.range.last + 1,
            snippet = trimmed,
            fix = CodeFix(
              title = "Shorten to $shortHex",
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

  private fun analyzeJsonLines(
    fullCode: String,
    lines: List<String>,
    lineOffsets: IntArray,
    diagnostics: MutableList<LintDiagnostic>,
  ) {
    // Trailing comma before } or ]
    val trailingComma = Regex(""",(\s*[\}\]])""")
    trailingComma.findAll(fullCode).forEachIndexed { n, m ->
      val lineNum = fullCode.substring(0, m.range.first).count { it == '\n' } + 1
      val fixed = fullCode.replaceRange(m.range, m.groupValues[1])
      diagnostics.add(
        LintDiagnostic(
          id = "json_trailing_comma_${lineNum}_$n",
          ruleId = "JSON_NO_TRAILING_COMMA",
          title = "Invalid trailing comma in JSON",
          message = "Standard JSON does not allow trailing commas before '}' or ']'.",
          severity = LintSeverity.ERROR,
          category = LintCategory.CLEAN_CODE,
          line = lineNum,
          startOffset = m.range.first,
          endOffset = m.range.first + 1,
          snippet = lines.getOrNull(lineNum - 1)?.trim() ?: ",",
          fix = CodeFix(
            title = "Remove trailing comma",
            replacementCode = fixed,
            diffBefore = lines.getOrNull(lineNum - 1)?.trim() ?: ",",
            diffAfter = lines.getOrNull(lineNum - 1)?.trim()?.removeSuffix(",") ?: "",
            isSafeAutoFix = true,
          ),
        )
      )
    }

    // Single quotes in JSON keys/values
    for ((idx, line) in lines.withIndex()) {
      val singleQuote = Regex("""'([^']*)'""").find(line)
      if (singleQuote != null) {
        val fixedLine = line.replace("'", "\"")
        diagnostics.add(
          LintDiagnostic(
            id = "json_single_quote_$idx",
            ruleId = "JSON_DOUBLE_QUOTES",
            title = "Use double quotes in JSON",
            message = "JSON strings and keys must use double quotes.",
            severity = LintSeverity.ERROR,
            category = LintCategory.CLEAN_CODE,
            line = idx + 1,
            startOffset = lineOffsets[idx] + singleQuote.range.first,
            endOffset = lineOffsets[idx] + singleQuote.range.last + 1,
            snippet = line.trim(),
            fix = CodeFix(
              title = "Convert to double quotes",
              replacementCode = replaceLine(lines, idx, fixedLine),
              diffBefore = line.trim(),
              diffAfter = fixedLine.trim(),
              isSafeAutoFix = true,
            ),
          )
        )
      }
    }
  }

  fun fixAllSafeIssues(code: String, language: Language, config: LintConfig = LintConfig()): String {
    var updated = ImportOrganizer.organize(code, language)
    var iterations = 0
    while (iterations < 20) {
      iterations++
      val analysis = analyze(updated, language, config)
      val safeFix = analysis.diagnostics.firstOrNull { it.fix?.isSafeAutoFix == true }?.fix ?: break
      if (safeFix.replacementCode == updated) break
      updated = safeFix.replacementCode
    }
    val cleanedLines = updated.lines().map { it.trimEnd() }
    val collapsed = mutableListOf<String>()
    var blankRun = 0
    for (line in cleanedLines) {
      if (line.isBlank()) {
        blankRun++
        if (blankRun <= 1) collapsed.add("")
      } else {
        blankRun = 0
        collapsed.add(line)
      }
    }
    return collapsed.joinToString("\n").trimEnd() + "\n"
  }

  private fun isJsVarReassigned(
    varName: String,
    strippedLines: List<String>,
    declIndex: Int,
    endIdx: Int,
  ): Boolean {
    val assignRegex = Regex("""\b${Regex.escape(varName)}\b\s*(?:\+=|-=|\*=|/=|=(?!=))""")
    val incDecRegex = Regex("""(?:\+\+|\-\-)\s*${Regex.escape(varName)}\b|\b${Regex.escape(varName)}\s*(?:\+\+|\-\-)""")
    for (i in (declIndex + 1) until endIdx.coerceAtMost(strippedLines.size)) {
      val line = strippedLines[i]
      if (assignRegex.containsMatchIn(line) || incDecRegex.containsMatchIn(line)) return true
    }
    return false
  }

  private fun stripJsComment(line: String): String {
    val idx = line.indexOf("//")
    return if (idx >= 0) line.substring(0, idx) else line
  }

  private fun computeLineOffsets(lines: List<String>): IntArray {
    val offsets = IntArray(lines.size)
    var pos = 0
    for (i in lines.indices) {
      offsets[i] = pos
      pos += lines[i].length + 1
    }
    return offsets
  }

  private fun removeLine(lines: List<String>, indexToRemove: Int): String {
    return lines.filterIndexed { idx, _ -> idx != indexToRemove }.joinToString("\n")
  }

  private fun replaceLine(lines: List<String>, indexToReplace: Int, newLine: String): String {
    return lines.mapIndexed { idx, s -> if (idx == indexToReplace) newLine else s }.joinToString("\n")
  }
}
