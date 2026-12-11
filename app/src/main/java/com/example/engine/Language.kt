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
  JSON("JSON", "json", "JSON", "");

  val isMarkup: Boolean
    get() = this == HTML || this == VUE || this == JSX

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
        "json" -> JSON
        else -> JAVASCRIPT
      }
    }
  }
}
