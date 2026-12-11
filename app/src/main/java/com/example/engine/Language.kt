package com.example.engine

enum class Language(
  val displayName: String,
  val extension: String,
  val shortTag: String,
  val commentPrefix: String,
) {
  HTML("HTML", "html", "HTML", "<!--"),
  CSS("CSS", "css", "CSS", "/*"),
  SCSS("SCSS", "scss", "SCSS", "//"),
  JAVASCRIPT("JavaScript", "js", "JS", "//"),
  TYPESCRIPT("TypeScript", "ts", "TS", "//"),
  JSX("React JSX", "jsx", "JSX", "//"),
  VUE("Vue SFC", "vue", "VUE", "//"),
  PYTHON("Python", "py", "PY", "#"),
  CPP("C++", "cpp", "C++", "//"),
  JSON("JSON", "json", "JSON", "");

  val isMarkup: Boolean
    get() = this == HTML || this == VUE || this == JSX

  val isWebPreviewable: Boolean
    get() = this in setOf(HTML, CSS, SCSS, JAVASCRIPT, TYPESCRIPT, JSX, VUE)

  companion object {
    fun fromFileName(fileName: String): Language {
      return when (fileName.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> HTML
        "css" -> CSS
        "scss", "sass" -> SCSS
        "js", "mjs", "cjs" -> JAVASCRIPT
        "ts", "mts" -> TYPESCRIPT
        "jsx", "tsx" -> JSX
        "vue" -> VUE
        "py" -> PYTHON
        "cpp", "cc", "cxx", "hpp", "h" -> CPP
        "json" -> JSON
        else -> JAVASCRIPT
      }
    }
  }
}
