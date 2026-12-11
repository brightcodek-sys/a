package com.example.engine

enum class LintSeverity {
  ERROR,
  WARNING,
  REFACTOR,
}

enum class LintCategory(val label: String) {
  IMPORTS("Imports"),
  CLEAN_CODE("Clean Code"),
  REFACTORING("Refactoring"),
  STYLE("Style"),
}

data class LintConfig(
  val checkUnusedImports: Boolean = true,
  val checkImportOrder: Boolean = true,
  val checkMutability: Boolean = true,
  val checkDebugLogs: Boolean = true,
  val checkMagicNumbers: Boolean = true,
  val checkDeepNesting: Boolean = true,
  val checkRedundantLogic: Boolean = true,
  val checkEmptyCatch: Boolean = true,
  val checkLineLength: Boolean = true,
  val maxLineLength: Int = 90,
  val autoOrganizeOnSave: Boolean = true,
)

data class CodeFix(
  val title: String,
  val replacementCode: String,
  val diffBefore: String,
  val diffAfter: String,
  val isSafeAutoFix: Boolean = true,
)

data class LintDiagnostic(
  val id: String,
  val ruleId: String,
  val title: String,
  val message: String,
  val severity: LintSeverity,
  val category: LintCategory,
  val line: Int, // 1-based
  val startOffset: Int,
  val endOffset: Int,
  val snippet: String,
  val fix: CodeFix? = null,
)

data class AnalysisResult(
  val diagnostics: List<LintDiagnostic>,
  val cleanScore: Int,
  val errorCount: Int,
  val warningCount: Int,
  val refactorCount: Int,
  val importIssueCount: Int,
  val isImportsOrganized: Boolean,
)
