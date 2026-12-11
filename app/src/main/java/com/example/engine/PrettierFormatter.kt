package com.example.engine

object PrettierFormatter {

  fun format(code: String, language: Language): String {
    if (code.isBlank()) return code
    return when (language) {
      Language.JSON -> formatJson(code)
      Language.PYTHON -> formatPython(code)
      Language.HTML, Language.VUE -> formatMarkupAndBlocks(code, language)
      Language.CSS, Language.SCSS -> formatBraceLanguage(code, indentSize = 2, ensureCssSemicolons = true)
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX ->
        formatBraceLanguage(code, indentSize = 2, ensureCssSemicolons = false)
      Language.CPP -> formatBraceLanguage(code, indentSize = 4, ensureCssSemicolons = false)
    }
  }

  private fun formatJson(code: String): String {
    val trimmed = code.trim()
    val out = StringBuilder()
    var indent = 0
    var inString = false
    var escaped = false
    var idx = 0
    while (idx < trimmed.length) {
      val ch = trimmed[idx]
      if (inString) {
        out.append(ch)
        if (escaped) {
          escaped = false
        } else if (ch == '\\') {
          escaped = true
        } else if (ch == '"') {
          inString = false
        }
        idx++
        continue
      }
      when (ch) {
        '"' -> {
          inString = true
          out.append(ch)
        }
        '{', '[' -> {
          out.append(ch)
          val nextNonWs = nextNonWhitespaceChar(trimmed, idx + 1)
          val closing = if (ch == '{') '}' else ']'
          if (nextNonWs != closing) {
            indent++
            out.append('\n').append("  ".repeat(indent))
          }
        }
        '}', ']' -> {
          val prevNonWs = out.lastOrNull { !it.isWhitespace() }
          val opening = if (ch == '}') '{' else '['
          if (prevNonWs != opening) {
            indent = (indent - 1).coerceAtLeast(0)
            out.append('\n').append("  ".repeat(indent))
          }
          out.append(ch)
        }
        ',' -> {
          out.append(",\n").append("  ".repeat(indent))
        }
        ':' -> out.append(": ")
        ' ', '\t', '\n', '\r' -> Unit
        else -> out.append(ch)
      }
      idx++
    }
    return out.toString().trimEnd() + "\n"
  }

  private fun nextNonWhitespaceChar(text: String, start: Int): Char? {
    for (i in start until text.length) {
      if (!text[i].isWhitespace()) return text[i]
    }
    return null
  }

  private fun formatPython(code: String): String {
    val out = mutableListOf<String>()
    var blankStreak = 0
    for (raw in code.lines()) {
      val trimmedRight = raw.trimEnd()
      if (trimmedRight.isEmpty()) {
        blankStreak++
        if (blankStreak <= 1) out += ""
        continue
      }
      blankStreak = 0
      val leadingSpaces = trimmedRight.takeWhile { it == ' ' || it == '\t' }
        .replace("\t", "    ").length
      val normalizedSpaces = (leadingSpaces / 4) * 4
      val body = trimmedRight.trimStart()
      if ((body.startsWith("def ") || body.startsWith("class ")) && out.isNotEmpty() && out.last().isNotEmpty()) {
        out += ""
      }
      out += " ".repeat(normalizedSpaces) + body
    }
    return out.joinToString("\n").trimEnd() + "\n"
  }

  private fun formatBraceLanguage(
    code: String,
    indentSize: Int,
    ensureCssSemicolons: Boolean,
  ): String {
    val out = mutableListOf<String>()
    var indent = 0
    var blankStreak = 0

    for (raw in code.lines()) {
      var line = raw.trim()
      if (line.isEmpty()) {
        blankStreak++
        if (blankStreak <= 1 && out.isNotEmpty()) out += ""
        continue
      }
      blankStreak = 0

      if (line.startsWith("}") || line.startsWith("]") || line.startsWith(")")) {
        indent = (indent - 1).coerceAtLeast(0)
      }

      if (ensureCssSemicolons && line.contains(':') && !line.endsWith("{") &&
        !line.endsWith(";") && !line.startsWith("@") && !line.startsWith("/*") && !line.startsWith("//")
      ) {
        line = "$line;"
      }

      out += " ".repeat(indent * indentSize) + line

      val opens = line.count { it == '{' }
      val closes = line.count { it == '}' }
      val delta = opens - closes
      if (line.startsWith("}")) {
        indent = (indent + delta + 1).coerceAtLeast(0)
      } else {
        indent = (indent + delta).coerceAtLeast(0)
      }
    }
    return out.joinToString("\n").trimEnd() + "\n"
  }

  private fun formatMarkupAndBlocks(code: String, language: Language): String {
    if (language == Language.VUE) {
      var result = code
      Regex("""(<script\b[^>]*>)([\s\S]*?)(</script>)""").find(result)?.let { m ->
        val inner = formatBraceLanguage(m.groupValues[2], indentSize = 2, ensureCssSemicolons = false).trimEnd()
        result = result.replaceRange(m.range, "${m.groupValues[1]}\n$inner\n${m.groupValues[3]}")
      }
      Regex("""(<style\b[^>]*>)([\s\S]*?)(</style>)""").find(result)?.let { m ->
        val inner = formatBraceLanguage(m.groupValues[2], indentSize = 2, ensureCssSemicolons = true).trimEnd()
        result = result.replaceRange(m.range, "${m.groupValues[1]}\n$inner\n${m.groupValues[3]}")
      }
      Regex("""(<template\b[^>]*>)([\s\S]*?)(</template>)""").find(result)?.let { m ->
        val inner = indentHtmlLines(m.groupValues[2], initialIndent = 1).trimEnd()
        result = result.replaceRange(m.range, "${m.groupValues[1]}\n$inner\n${m.groupValues[3]}")
      }
      return result.trimEnd() + "\n"
    }
    return indentHtmlLines(code, initialIndent = 0).trimEnd() + "\n"
  }

  private fun indentHtmlLines(html: String, initialIndent: Int): String {
    val voidTags = setOf("meta", "link", "img", "br", "hr", "input", "source", "!doctype")
    val out = mutableListOf<String>()
    var indent = initialIndent
    for (raw in html.lines()) {
      val line = raw.trim()
      if (line.isEmpty()) continue
      if (line.startsWith("</")) {
        indent = (indent - 1).coerceAtLeast(0)
      }
      out += "  ".repeat(indent) + line

      val openMatch = Regex("""^<([A-Za-z!][A-Za-z0-9-]*)""").find(line)
      val tag = openMatch?.groupValues?.get(1)?.lowercase()
      val isSelfClosing = line.endsWith("/>") || tag in voidTags
      val closesOnSameLine = tag != null && line.contains("</$tag>", ignoreCase = true)
      if (openMatch != null && !line.startsWith("</") && !line.startsWith("<!") && !isSelfClosing && !closesOnSameLine) {
        indent++
      }
    }
    return out.joinToString("\n")
  }
}
