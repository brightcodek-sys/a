package com.example.engine

import com.example.data.CodeFileEntity
import com.example.runtime.LinuxShellEngine
import java.io.File

enum class TerminalLineKind {
  COMMAND,
  INFO,
  SUCCESS,
  WARNING,
  ERROR,
  OUTPUT,
}

data class TerminalEntry(
  val id: Long,
  val text: String,
  val kind: TerminalLineKind = TerminalLineKind.INFO,
)

sealed interface TerminalSideEffect {
  data object None : TerminalSideEffect
  data object ClearTerminal : TerminalSideEffect
  data object SyncDiskToRoom : TerminalSideEffect
  data class SelectFile(val fileId: Long) : TerminalSideEffect
  data class CreateFile(val name: String, val language: Language, val folderPath: String = "") : TerminalSideEffect
  data class DeleteFile(val fileId: Long) : TerminalSideEffect
  data class UpdateActiveCode(val newCode: String) : TerminalSideEffect
  data class UpdateOtherFile(val file: CodeFileEntity, val newCode: String) : TerminalSideEffect
  data class RunJsInWebView(val fileName: String, val script: String) : TerminalSideEffect
  data class ToggleHostServer(val start: Boolean, val port: Int? = null) : TerminalSideEffect
  data class UpdateWorkingDir(val cwd: String) : TerminalSideEffect
}

data class TerminalCommandOutcome(
  val entries: List<TerminalEntry>,
  val sideEffect: TerminalSideEffect = TerminalSideEffect.None,
  val newWorkingDir: String? = null,
)

object TerminalEngine {

  private var seq = 1L
  private fun entry(text: String, kind: TerminalLineKind) =
    TerminalEntry(id = seq++, text = text, kind = kind)

  fun welcomeEntries(): List<TerminalEntry> = listOf(
    entry("LintCraft Linux & Workspace Terminal • Web, Python, C++ & MCP", TerminalLineKind.SUCCESS),
    entry("Type 'help' for IDE, Prettier, Host Server & Linux POSIX commands.", TerminalLineKind.INFO),
  )

  fun execute(
    rawCommand: String,
    files: List<CodeFileEntity>,
    activeFile: CodeFileEntity?,
    currentCode: String,
    lintConfig: LintConfig,
    workspaceRoot: File? = null,
    workingDir: String = "",
    isServerRunning: Boolean = false,
    serverPort: Int = 8080,
  ): TerminalCommandOutcome {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty()) return TerminalCommandOutcome(emptyList())

    val promptPrefix = if (workingDir.isBlank()) "~/workspace" else "~/workspace/$workingDir"
    val header = entry("$promptPrefix $ $cmd", TerminalLineKind.COMMAND)
    val tokens = cmd.split(Regex("\\s+"))
    val verb = tokens.first().lowercase()
    val arg1 = tokens.getOrNull(1)

    return when (verb) {
      "clear", "cls" -> TerminalCommandOutcome(emptyList(), TerminalSideEffect.ClearTerminal)

      "help", "?" -> TerminalCommandOutcome(
        listOf(
          header,
          entry("  IDE & Analyzers:", TerminalLineKind.SUCCESS),
          entry("    lint [file|--all]  Run real-time linter diagnostics", TerminalLineKind.INFO),
          entry("    organize [file]    Sort & prune unused imports/#includes", TerminalLineKind.INFO),
          entry("    fix [file]         Apply safe auto-fixes & clean imports", TerminalLineKind.INFO),
          entry("    prettier [file]    Format file via Prettier extension", TerminalLineKind.INFO),
          entry("    run [file]         Execute JS/TS/Vue (WebView) or Python/C++", TerminalLineKind.INFO),
          entry("    open <file>        Switch editor to <file>", TerminalLineKind.INFO),
          entry("    serve [start|stop] Start or stop localhost HTTP server", TerminalLineKind.INFO),
          entry("  Linux POSIX Shell:", TerminalLineKind.SUCCESS),
          entry("    ls, ll, cd, pwd, mkdir, touch, cp, mv, rm, cat, head, tail,", TerminalLineKind.INFO),
          entry("    wc, tree, find, grep, echo, uname, env, df, ps, whoami, clear", TerminalLineKind.INFO),
        )
      )

      "serve" -> {
        when (arg1?.lowercase()) {
          "stop" -> TerminalCommandOutcome(
            listOf(header, entry("Stopping localhost HTTP server...", TerminalLineKind.INFO)),
            TerminalSideEffect.ToggleHostServer(start = false),
          )
          "status" -> TerminalCommandOutcome(
            listOf(
              header,
              entry(
                if (isServerRunning) "Localhost running at http://127.0.0.1:$serverPort/"
                else "Localhost server is stopped.",
                if (isServerRunning) TerminalLineKind.SUCCESS else TerminalLineKind.INFO,
              )
            )
          )
          else -> {
            val port = arg1?.toIntOrNull() ?: serverPort
            TerminalCommandOutcome(
              listOf(header, entry("Starting localhost HTTP server on 127.0.0.1:$port...", TerminalLineKind.SUCCESS)),
              TerminalSideEffect.ToggleHostServer(start = true, port = port),
            )
          }
        }
      }

      "open" -> {
        if (arg1 == null) {
          TerminalCommandOutcome(listOf(header, entry("Usage: open <filename>", TerminalLineKind.WARNING)))
        } else {
          val match = resolveFile(arg1, files, null)
          if (match == null) {
            TerminalCommandOutcome(listOf(header, entry("File not found: $arg1", TerminalLineKind.ERROR)))
          } else {
            TerminalCommandOutcome(
              listOf(header, entry("Opened ${match.fullPath}", TerminalLineKind.SUCCESS)),
              TerminalSideEffect.SelectFile(match.id),
            )
          }
        }
      }

      "prettier", "format" -> {
        val target = resolveFile(arg1, files, activeFile)
          ?: return TerminalCommandOutcome(listOf(header, entry("File not found: $arg1", TerminalLineKind.ERROR)))
        val text = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val formatted = PrettierFormatter.format(text, lang)
        if (formatted == text) {
          TerminalCommandOutcome(listOf(header, entry("${target.fullPath}: already formatted cleanly.", TerminalLineKind.SUCCESS)))
        } else {
          val effect = if (target.id == activeFile?.id) {
            TerminalSideEffect.UpdateActiveCode(formatted)
          } else {
            TerminalSideEffect.UpdateOtherFile(target, formatted)
          }
          TerminalCommandOutcome(
            listOf(header, entry("${target.fullPath}: formatted with Prettier.", TerminalLineKind.SUCCESS)),
            effect,
          )
        }
      }

      "lint" -> {
        if (arg1 == "--all" || arg1 == "-a") {
          val out = mutableListOf(header)
          var totalIssues = 0
          files.forEach { file ->
            val text = if (file.id == activeFile?.id) currentCode else file.content
            val lang = Language.fromFileName(file.name)
            val res = CleanCodeAnalyzer.analyze(text, lang, lintConfig)
            totalIssues += res.diagnostics.size
            val kind = if (res.errorCount > 0) TerminalLineKind.ERROR
            else if (res.diagnostics.isNotEmpty()) TerminalLineKind.WARNING
            else TerminalLineKind.SUCCESS
            out += entry("${file.fullPath}: ${res.cleanScore}% clean (${res.diagnostics.size} issues)", kind)
          }
          out += entry("Workspace check finished: $totalIssues total issues across ${files.size} files.", TerminalLineKind.INFO)
          TerminalCommandOutcome(out)
        } else {
          val target = resolveFile(arg1, files, activeFile)
            ?: return TerminalCommandOutcome(listOf(header, entry("File not found: $arg1", TerminalLineKind.ERROR)))
          val text = if (target.id == activeFile?.id) currentCode else target.content
          val lang = Language.fromFileName(target.name)
          val res = CleanCodeAnalyzer.analyze(text, lang, lintConfig)
          val out = mutableListOf(
            header,
            entry("${target.fullPath} [${lang.displayName}] — ${res.cleanScore}% clean (${res.diagnostics.size} diagnostics)", TerminalLineKind.INFO),
          )
          if (res.diagnostics.isEmpty()) {
            out += entry("No problems detected.", TerminalLineKind.SUCCESS)
          } else {
            res.diagnostics.forEach { d ->
              val kind = when (d.severity) {
                LintSeverity.ERROR -> TerminalLineKind.ERROR
                LintSeverity.WARNING -> TerminalLineKind.WARNING
                LintSeverity.REFACTOR -> TerminalLineKind.INFO
              }
              out += entry("  Ln ${d.line}: [${d.ruleId}] ${d.title}", kind)
            }
          }
          TerminalCommandOutcome(out)
        }
      }

      "organize" -> {
        val target = resolveFile(arg1, files, activeFile)
          ?: return TerminalCommandOutcome(listOf(header, entry("File not found: $arg1", TerminalLineKind.ERROR)))
        val text = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val organized = ImportOrganizer.organize(text, lang)
        if (organized == text) {
          TerminalCommandOutcome(listOf(header, entry("${target.fullPath}: imports are already clean.", TerminalLineKind.SUCCESS)))
        } else {
          val effect = if (target.id == activeFile?.id) {
            TerminalSideEffect.UpdateActiveCode(organized)
          } else {
            TerminalSideEffect.UpdateOtherFile(target, organized)
          }
          TerminalCommandOutcome(
            listOf(header, entry("${target.fullPath}: organized imports & pruned unused/duplicates.", TerminalLineKind.SUCCESS)),
            effect,
          )
        }
      }

      "fix" -> {
        val target = resolveFile(arg1, files, activeFile)
          ?: return TerminalCommandOutcome(listOf(header, entry("File not found: $arg1", TerminalLineKind.ERROR)))
        val text = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val fixed = CleanCodeAnalyzer.fixAllSafeIssues(text, lang, lintConfig)
        if (fixed == text) {
          TerminalCommandOutcome(listOf(header, entry("${target.fullPath}: no safe auto-fixes available.", TerminalLineKind.INFO)))
        } else {
          val effect = if (target.id == activeFile?.id) {
            TerminalSideEffect.UpdateActiveCode(fixed)
          } else {
            TerminalSideEffect.UpdateOtherFile(target, fixed)
          }
          TerminalCommandOutcome(
            listOf(header, entry("${target.fullPath}: applied safe refactorings and organized imports.", TerminalLineKind.SUCCESS)),
            effect,
          )
        }
      }

      "run", "node", "python", "python3", "g++" -> {
        val target = resolveFile(arg1, files, activeFile)
          ?: return TerminalCommandOutcome(listOf(header, entry("No file selected or found.", TerminalLineKind.ERROR)))
        val text = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        when (lang) {
          Language.PYTHON -> {
            val res = PythonCppRunner.runPython(text)
            val out = mutableListOf(header, entry("python3 ${target.fullPath}", TerminalLineKind.INFO))
            res.stdout.forEach { out += entry(it, TerminalLineKind.OUTPUT) }
            res.notes.forEach { out += entry(it, if (res.exitCode == 0) TerminalLineKind.WARNING else TerminalLineKind.ERROR) }
            TerminalCommandOutcome(out)
          }
          Language.CPP -> {
            val res = PythonCppRunner.runCpp(text)
            val out = mutableListOf(header, entry("cpp-sandbox ${target.fullPath}", TerminalLineKind.INFO))
            res.stdout.forEach { out += entry(it, TerminalLineKind.OUTPUT) }
            res.notes.forEach { out += entry(it, TerminalLineKind.WARNING) }
            TerminalCommandOutcome(out)
          }
          Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX, Language.VUE -> {
            val script = if (lang == Language.VUE) {
              Regex("""<script\b[^>]*>([\s\S]*?)</script>""").find(text)?.groupValues?.get(1).orEmpty()
            } else text
            TerminalCommandOutcome(
              listOf(header, entry("Running ${target.fullPath} in WebView JS engine...", TerminalLineKind.INFO)),
              TerminalSideEffect.RunJsInWebView(target.name, script),
            )
          }
          else -> TerminalCommandOutcome(
            listOf(
              header,
              entry("Use the Preview tab to render ${target.fullPath} (${lang.displayName}).", TerminalLineKind.INFO),
            )
          )
        }
      }

      else -> {
        // Delegate POSIX / Linux shell commands to LinuxShellEngine when disk root exists
        if (workspaceRoot != null && LinuxShellEngine.isLinuxCommand(verb)) {
          val linuxRes = LinuxShellEngine.execute(cmd, workspaceRoot, workingDir)
          if (linuxRes.shouldClear) {
            return TerminalCommandOutcome(emptyList(), TerminalSideEffect.ClearTerminal)
          }
          val out = mutableListOf(header)
          linuxRes.outputLines.forEach { line ->
            out += entry(line, if (linuxRes.isError) TerminalLineKind.ERROR else TerminalLineKind.OUTPUT)
          }
          val sideEffect = when {
            linuxRes.mutatedDisk -> TerminalSideEffect.SyncDiskToRoom
            linuxRes.newWorkingDir != workingDir -> TerminalSideEffect.UpdateWorkingDir(linuxRes.newWorkingDir)
            else -> TerminalSideEffect.None
          }
          return TerminalCommandOutcome(out, sideEffect, newWorkingDir = linuxRes.newWorkingDir)
        }

        // In-memory fallback for pure JVM tests (e.g. ls/cat/touch/rm without disk root)
        when (verb) {
          "ls" -> {
            val lines = mutableListOf(header)
            files.forEach { file ->
              val codeToCheck = if (file.id == activeFile?.id) currentCode else file.content
              val lang = Language.fromFileName(file.name)
              val score = CleanCodeAnalyzer.analyze(codeToCheck, lang, lintConfig).cleanScore
              val marker = if (file.id == activeFile?.id) "*" else " "
              lines += entry("$marker ${file.fullPath.padEnd(22)} [${lang.shortTag}]  ${score}% clean", TerminalLineKind.OUTPUT)
            }
            TerminalCommandOutcome(lines)
          }
          "cat" -> {
            val target = resolveFile(arg1, files, activeFile)
              ?: return TerminalCommandOutcome(listOf(header, entry("File not found: ${arg1 ?: ""}", TerminalLineKind.ERROR)))
            val content = if (target.id == activeFile?.id) currentCode else target.content
            val out = mutableListOf(header)
            content.lines().forEachIndexed { idx, line ->
              out += entry("${(idx + 1).toString().padStart(3)} | $line", TerminalLineKind.OUTPUT)
            }
            TerminalCommandOutcome(out)
          }
          "touch" -> {
            if (arg1 == null) {
              TerminalCommandOutcome(listOf(header, entry("Usage: touch <filename.ext>", TerminalLineKind.WARNING)))
            } else {
              val lang = Language.fromFileName(arg1)
              val folder = arg1.substringBeforeLast('/', "")
              val name = arg1.substringAfterLast('/')
              TerminalCommandOutcome(
                listOf(header, entry("Created $arg1 (${lang.displayName})", TerminalLineKind.SUCCESS)),
                TerminalSideEffect.CreateFile(name, lang, folder),
              )
            }
          }
          else -> TerminalCommandOutcome(
            listOf(
              header,
              entry("Unknown command: '$verb'. Type 'help' for available commands.", TerminalLineKind.ERROR),
            )
          )
        }
      }
    }
  }

  private fun resolveFile(
    arg: String?,
    files: List<CodeFileEntity>,
    activeFile: CodeFileEntity?,
  ): CodeFileEntity? {
    if (arg.isNullOrBlank()) return activeFile
    val clean = arg.trim('/')
    return files.firstOrNull { it.fullPath.equals(clean, ignoreCase = true) }
      ?: files.firstOrNull { it.name.equals(clean, ignoreCase = true) }
  }
}
