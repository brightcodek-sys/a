package com.example.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration

data class SyntaxPalette(
  val defaultText: Color,
  val keyword: Color,
  val type: Color,
  val string: Color,
  val comment: Color,
  val number: Color,
  val functionCall: Color,
  val annotation: Color,
  val errorUnderline: Color,
  val warningUnderline: Color,
  val refactorUnderline: Color,
)

class CodeSyntaxVisualTransformation(
  private val language: Language,
  private val diagnostics: List<LintDiagnostic>,
  private val palette: SyntaxPalette,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    return TransformedText(
      text = highlightCode(text.text, language, diagnostics, palette),
      offsetMapping = OffsetMapping.Identity,
    )
  }
}

private val jsTsKeywords = setOf(
  "import", "export", "from", "const", "let", "var", "function", "return", "if",
  "else", "switch", "case", "for", "while", "try", "catch", "throw", "finally",
  "interface", "type", "class", "extends", "implements", "async", "await",
  "true", "false", "null", "undefined", "new", "typeof", "default", "as"
)

fun highlightCode(
  source: String,
  language: Language,
  diagnostics: List<LintDiagnostic>,
  palette: SyntaxPalette,
): AnnotatedString {
  return buildAnnotatedString {
    append(source)
    if (source.isEmpty()) return@buildAnnotatedString

    addStyle(SpanStyle(color = palette.defaultText), 0, source.length)

    when (language) {
      Language.HTML -> highlightMarkup(source, palette)
      Language.CSS, Language.SCSS -> highlightStylesheet(source, palette)
      Language.JSON -> highlightJson(source, palette)
      Language.VUE -> {
        highlightMarkup(source, palette)
        Regex("""<script\b[^>]*>([\s\S]*?)</script>""").findAll(source).forEach { m ->
          val g = m.groups[1] ?: return@forEach
          highlightScriptRange(source, g.range.first, g.range.last + 1, palette)
        }
        Regex("""<style\b[^>]*>([\s\S]*?)</style>""").findAll(source).forEach { m ->
          val g = m.groups[1] ?: return@forEach
          highlightStylesheetRange(source, g.range.first, g.range.last + 1, palette)
        }
      }
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX -> {
        highlightScriptRange(source, 0, source.length, palette)
        if (language == Language.JSX) {
          // Highlight JSX tags <Component ...> or <div>
          Regex("""</?[A-Za-z][A-Za-z0-9.]*""").findAll(source).forEach { match ->
            addStyle(SpanStyle(color = palette.type), match.range.first + 1, match.range.last + 1)
          }
        }
      }
      Language.PYTHON -> highlightPython(source, palette)
      Language.CPP -> highlightCpp(source, palette)
    }

    // Diagnostic underlines & subtle tint
    for (diag in diagnostics) {
      val start = diag.startOffset.coerceIn(0, source.length)
      val end = diag.endOffset.coerceIn(start, source.length)
      if (end > start) {
        val underlineColor = when (diag.severity) {
          LintSeverity.ERROR -> palette.errorUnderline
          LintSeverity.WARNING -> palette.warningUnderline
          LintSeverity.REFACTOR -> palette.refactorUnderline
        }
        addStyle(
          SpanStyle(
            textDecoration = TextDecoration.Underline,
            background = underlineColor.copy(alpha = 0.14f),
          ),
          start,
          end,
        )
      }
    }
  }
}

private fun AnnotatedString.Builder.highlightMarkup(source: String, palette: SyntaxPalette) {
  // Tag names <div, </div, <UserCard
  Regex("""</?([A-Za-z][A-Za-z0-9-]*)""").findAll(source).forEach { match ->
    val tagGroup = match.groups[1] ?: return@forEach
    addStyle(
      SpanStyle(color = palette.type, fontWeight = FontWeight.Medium),
      tagGroup.range.first,
      tagGroup.range.last + 1,
    )
  }

  // Attributes & Vue directives (class=, v-for=, @click=, :key=)
  Regex("""\s([@:A-Za-z_][A-Za-z0-9_.:-]*)(?=\s*=)""").findAll(source).forEach { match ->
    val attrGroup = match.groups[1] ?: return@forEach
    val isVueDirective = attrGroup.value.startsWith("v-") || attrGroup.value.startsWith("@") || attrGroup.value.startsWith(":")
    addStyle(
      SpanStyle(color = if (isVueDirective) palette.annotation else palette.functionCall),
      attrGroup.range.first,
      attrGroup.range.last + 1,
    )
  }

  // Attribute strings
  Regex(""""(?:\\.|[^"\\])*?"|'(?:\\.|[^'\\])*?'""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.string), match.range.first, match.range.last + 1)
  }

  // Mustache interpolation {{ ... }}
  Regex("""\{\{[\s\S]*?\}\}""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.keyword), match.range.first, match.range.last + 1)
  }

  // HTML Comments
  Regex("""<!--[\s\S]*?-->""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), match.range.first, match.range.last + 1)
  }
}

private fun AnnotatedString.Builder.highlightStylesheet(source: String, palette: SyntaxPalette) {
  highlightStylesheetRange(source, 0, source.length, palette)
}

private fun AnnotatedString.Builder.highlightStylesheetRange(
  source: String,
  start: Int,
  end: Int,
  palette: SyntaxPalette,
) {
  val slice = source.substring(start, end)

  // Selectors (.card, #header, :hover)
  Regex("""([.#][A-Za-z_-][A-Za-z0-9_-]*|::?[A-Za-z-]+)""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.type), start + match.range.first, start + match.range.last + 1)
  }

  // CSS properties (color:, display:)
  Regex("""([a-z-]+)\s*:""").findAll(slice).forEach { match ->
    val prop = match.groups[1] ?: return@forEach
    addStyle(SpanStyle(color = palette.functionCall), start + prop.range.first, start + prop.range.last + 1)
  }

  // Units & numbers
  Regex("""\b\d+(?:\.\d+)?(?:px|rem|em|%|vh|vw|s|ms)?\b""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.number), start + match.range.first, start + match.range.last + 1)
  }

  // At-rules (@import, @media, @use) & !important
  Regex("""@[A-Za-z-]+|!important""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), start + match.range.first, start + match.range.last + 1)
  }

  // SCSS $variables
  Regex("""\$[A-Za-z_-][A-Za-z0-9_-]*""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.annotation), start + match.range.first, start + match.range.last + 1)
  }

  // Strings
  Regex(""""(?:\\.|[^"\\])*?"|'(?:\\.|[^'\\])*?'""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.string), start + match.range.first, start + match.range.last + 1)
  }

  // Comments
  Regex("""/\*[\s\S]*?\*/|//[^\n]*""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), start + match.range.first, start + match.range.last + 1)
  }
}

private fun AnnotatedString.Builder.highlightScriptRange(
  source: String,
  start: Int,
  end: Int,
  palette: SyntaxPalette,
) {
  val slice = source.substring(start, end)

  // Numbers
  Regex("""\b\d+(?:\.\d+)?\b""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.number), start + match.range.first, start + match.range.last + 1)
  }

  // Capitalized Types / Components
  Regex("""\b[A-Z][A-Za-z0-9_]*\b""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.type), start + match.range.first, start + match.range.last + 1)
  }

  // Function calls
  Regex("""\b([a-z_$][A-Za-z0-9_$]*)\s*(?=\()""").findAll(slice).forEach { match ->
    val g = match.groups[1] ?: return@forEach
    if (g.value !in jsTsKeywords) {
      addStyle(SpanStyle(color = palette.functionCall), start + g.range.first, start + g.range.last + 1)
    }
  }

  // Keywords
  Regex("""\b[A-Za-z_$][A-Za-z0-9_$]*\b""").findAll(slice).forEach { match ->
    if (match.value in jsTsKeywords) {
      addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), start + match.range.first, start + match.range.last + 1)
    }
  }

  // Strings & Template Literals
  Regex(""""(?:\\.|[^"\\])*?"|'(?:\\.|[^'\\])*?'|`[\s\S]*?`""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.string), start + match.range.first, start + match.range.last + 1)
  }

  // Comments
  Regex("""//[^\n]*|/\*[\s\S]*?\*/""").findAll(slice).forEach { match ->
    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), start + match.range.first, start + match.range.last + 1)
  }
}

private fun AnnotatedString.Builder.highlightJson(source: String, palette: SyntaxPalette) {
  Regex("""\b(true|false|null)\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), match.range.first, match.range.last + 1)
  }
  Regex("""\b-?\d+(?:\.\d+)?\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.number), match.range.first, match.range.last + 1)
  }
  Regex(""""(?:\\.|[^"\\])*?"|'(?:\\.|[^'\\])*?'""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.string), match.range.first, match.range.last + 1)
  }
  Regex("""("[^"]*")\s*:""").findAll(source).forEach { match ->
    val keyGroup = match.groups[1] ?: return@forEach
    addStyle(SpanStyle(color = palette.type), keyGroup.range.first, keyGroup.range.last + 1)
  }
}

private val pythonKeywords = setOf(
  "def", "class", "return", "if", "elif", "else", "for", "while", "break", "continue",
  "pass", "try", "except", "finally", "raise", "with", "as", "import", "from",
  "lambda", "yield", "async", "await", "in", "is", "not", "and", "or",
  "True", "False", "None", "global", "nonlocal", "assert", "del", "match", "case"
)

private val cppKeywords = setOf(
  "alignas", "alignof", "auto", "bool", "break", "case", "catch", "char", "class",
  "const", "constexpr", "const_cast", "continue", "default", "delete", "do", "double",
  "dynamic_cast", "else", "enum", "explicit", "export", "extern", "false", "float",
  "for", "friend", "goto", "if", "inline", "int", "long", "mutable", "namespace",
  "new", "noexcept", "nullptr", "operator", "override", "private", "protected", "public",
  "register", "reinterpret_cast", "return", "short", "signed", "sizeof", "static",
  "static_assert", "static_cast", "struct", "switch", "template", "this", "throw",
  "true", "try", "typedef", "typename", "union", "unsigned", "using", "virtual",
  "void", "volatile", "while", "NULL"
)

private fun AnnotatedString.Builder.highlightPython(source: String, palette: SyntaxPalette) {
  // Numbers
  Regex("""\b\d+(?:\.\d+)?\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.number), match.range.first, match.range.last + 1)
  }

  // Capitalized classes / types
  Regex("""\b[A-Z][A-Za-z0-9_]*\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.type), match.range.first, match.range.last + 1)
  }

  // Built-in types & self/cls
  Regex("""\b(self|cls|int|str|float|bool|list|dict|set|tuple|print|len|range|enumerate)\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.type), match.range.first, match.range.last + 1)
  }

  // Function calls
  Regex("""\b([a-z_][A-Za-z0-9_]*)\s*(?=\()""").findAll(source).forEach { match ->
    val g = match.groups[1] ?: return@forEach
    if (g.value !in pythonKeywords) {
      addStyle(SpanStyle(color = palette.functionCall), g.range.first, g.range.last + 1)
    }
  }

  // Decorators @dataclass
  Regex("""@[A-Za-z_][A-Za-z0-9_.]*""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.annotation), match.range.first, match.range.last + 1)
  }

  // Keywords
  Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""").findAll(source).forEach { match ->
    if (match.value in pythonKeywords) {
      addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), match.range.first, match.range.last + 1)
    }
  }

  // Strings (including triple-quoted and f-strings)
  Regex("""""\"[\s\S]*?""\"|'''[\s\S]*?'''|[fFrRbBuU]?"(?:\\.|[^"\\])*?"|[fFrRbBuU]?'(?:\\.|[^'\\])*?'""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.string), match.range.first, match.range.last + 1)
  }

  // # Comments
  Regex("""#[^\n]*""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), match.range.first, match.range.last + 1)
  }
}

private fun AnnotatedString.Builder.highlightCpp(source: String, palette: SyntaxPalette) {
  // Numbers
  Regex("""\b(?:0x[0-9A-Fa-f]+|\d+(?:\.\d+)?[fFlLuU]*)\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.number), match.range.first, match.range.last + 1)
  }

  // std:: namespace & Capitalized types
  Regex("""\bstd::[A-Za-z_][A-Za-z0-9_]*|\b[A-Z][A-Za-z0-9_]*\b|\b(?:size_t|uint\d+_t|int\d+_t)\b""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.type), match.range.first, match.range.last + 1)
  }

  // Function calls
  Regex("""\b([a-z_][A-Za-z0-9_]*)\s*(?=\()""").findAll(source).forEach { match ->
    val g = match.groups[1] ?: return@forEach
    if (g.value !in cppKeywords) {
      addStyle(SpanStyle(color = palette.functionCall), g.range.first, g.range.last + 1)
    }
  }

  // Keywords
  Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""").findAll(source).forEach { match ->
    if (match.value in cppKeywords) {
      addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), match.range.first, match.range.last + 1)
    }
  }

  // Preprocessor directives (#include, #define, #pragma)
  Regex("""^\s*#[A-Za-z_]+""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.annotation, fontWeight = FontWeight.Medium), match.range.first, match.range.last + 1)
  }
  Regex("""#include\s+(<[^>]+>|"[^"]+")""").findAll(source).forEach { match ->
    val header = match.groups[1] ?: return@forEach
    addStyle(SpanStyle(color = palette.string), header.range.first, header.range.last + 1)
  }

  // Strings & chars
  Regex(""""(?:\\.|[^"\\])*?"|'(?:\\.|[^'\\])*?'""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.string), match.range.first, match.range.last + 1)
  }

  // Comments
  Regex("""//[^\n]*|/\*[\s\S]*?\*/""").findAll(source).forEach { match ->
    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), match.range.first, match.range.last + 1)
  }
}
