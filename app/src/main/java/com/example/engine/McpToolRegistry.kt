package com.example.engine

import com.example.data.CodeFileEntity
import com.example.data.WorkspaceFolderEntity

data class McpToolSpec(
  val name: String,
  val uri: String,
  val description: String,
  val sampleArgsJson: String,
)

data class McpCallLog(
  val id: Long,
  val toolName: String,
  val argsJson: String,
  val resultJson: String,
  val isError: Boolean,
  val timestamp: Long = System.currentTimeMillis(),
)

sealed interface McpSideEffect {
  data object None : McpSideEffect
  data class WriteFile(val folderPath: String, val fileName: String, val language: Language, val content: String) : McpSideEffect
  data class CreateFolder(val path: String) : McpSideEffect
  data class DeleteFile(val fileId: Long) : McpSideEffect
  data class DeleteFolder(val path: String) : McpSideEffect
  data class RunTerminalCommand(val command: String) : McpSideEffect
}

data class McpExecutionOutcome(
  val resultJson: String,
  val isError: Boolean,
  val sideEffect: McpSideEffect = McpSideEffect.None,
)

object McpToolRegistry {

  val tools: List<McpToolSpec> = listOf(
    McpToolSpec(
      name = "workspace_list",
      uri = "mcp://lintcraft/workspace/list",
      description = "List all workspace folders, files, languages, and clean scores.",
      sampleArgsJson = "{}",
    ),
    McpToolSpec(
      name = "workspace_read_file",
      uri = "mcp://lintcraft/workspace/read_file",
      description = "Read the full source code of a file by path (e.g. src/App.vue).",
      sampleArgsJson = """{"path": "index.html"}""",
    ),
    McpToolSpec(
      name = "workspace_write_file",
      uri = "mcp://lintcraft/workspace/write_file",
      description = "Create or update a file at the given workspace path.",
      sampleArgsJson = """{"path": "src/hello.js", "content": "console.log('Hello MCP');"}""",
    ),
    McpToolSpec(
      name = "workspace_mkdir",
      uri = "mcp://lintcraft/workspace/mkdir",
      description = "Create a new folder in the workspace.",
      sampleArgsJson = """{"path": "src/components"}""",
    ),
    McpToolSpec(
      name = "workspace_delete",
      uri = "mcp://lintcraft/workspace/delete",
      description = "Delete a file or folder by path.",
      sampleArgsJson = """{"path": "src/temp.js"}""",
    ),
    McpToolSpec(
      name = "analyzer_lint",
      uri = "mcp://lintcraft/analyzer/lint",
      description = "Run real-time linter diagnostics and compute Clean Score.",
      sampleArgsJson = """{"path": "python/analyzer.py"}""",
    ),
    McpToolSpec(
      name = "analyzer_organize_imports",
      uri = "mcp://lintcraft/analyzer/organize_imports",
      description = "Sort, group, and prune unused imports or C++ #includes.",
      sampleArgsJson = """{"path": "src/dashboard.js"}""",
    ),
    McpToolSpec(
      name = "formatter_prettier",
      uri = "mcp://lintcraft/formatter/prettier",
      description = "Format a file cleanly using the Prettier extension.",
      sampleArgsJson = """{"path": "styles/styles.css"}""",
    ),
    McpToolSpec(
      name = "runtime_exec",
      uri = "mcp://lintcraft/runtime/exec",
      description = "Execute a workspace terminal or Python/C++/Linux command.",
      sampleArgsJson = """{"command": "run python/analyzer.py"}""",
    ),
    McpToolSpec(
      name = "host_status",
      uri = "mcp://lintcraft/host/status",
      description = "Inspect embedded localhost HTTP server URL, port, and state.",
      sampleArgsJson = "{}",
    ),
  )

  fun schemaPromptSummary(): String = tools.joinToString("\n") {
    "- ${it.name}(${it.sampleArgsJson}): ${it.description}"
  }

  fun invoke(
    toolName: String,
    argsJson: String,
    files: List<CodeFileEntity>,
    folders: List<WorkspaceFolderEntity>,
    activeFile: CodeFileEntity?,
    currentCode: String,
    lintConfig: LintConfig,
    isServerRunning: Boolean,
    serverPort: Int,
  ): McpExecutionOutcome {
    val args = parseJsonObjectArgs(argsJson)
      ?: return errorOutcome("Invalid JSON arguments object.")

    return when (toolName.trim()) {
      "workspace_list" -> {
        val filter = args["path"].orEmpty().trim('/')
        val matchingFiles = files.filter { filter.isEmpty() || it.fullPath.startsWith(filter) }
        val fileObjects = matchingFiles.map { f ->
          val text = if (f.id == activeFile?.id) currentCode else f.content
          val lang = Language.fromFileName(f.name)
          val score = CleanCodeAnalyzer.analyze(text, lang, lintConfig).cleanScore
          jsonObject(
            "path" to jsonStr(f.fullPath),
            "language" to jsonStr(lang.displayName),
            "cleanScore" to score.toString(),
            "lines" to text.lines().size.toString(),
          )
        }
        val folderArray = jsonArray(folders.map { jsonStr(it.path) })
        val filesArray = jsonArray(fileObjects)
        McpExecutionOutcome(
          resultJson = jsonObject(
            "folders" to folderArray,
            "files" to filesArray,
          ),
          isError = false,
        )
      }

      "workspace_read_file" -> {
        val path = args["path"].orEmpty().trim('/')
        val target = resolveByPathOrActive(path, files, activeFile)
          ?: return errorOutcome("File not found: $path")
        val content = if (target.id == activeFile?.id) currentCode else target.content
        McpExecutionOutcome(
          resultJson = jsonObject(
            "path" to jsonStr(target.fullPath),
            "language" to jsonStr(Language.fromFileName(target.name).displayName),
            "content" to jsonStr(content),
          ),
          isError = false,
        )
      }

      "workspace_write_file" -> {
        val rawPath = args["path"].orEmpty().trim('/')
        if (rawPath.isBlank()) return errorOutcome("Missing required 'path' argument.")
        val content = args["content"].orEmpty()
        val folderPath = rawPath.substringBeforeLast('/', "")
        val fileName = rawPath.substringAfterLast('/')
        val lang = Language.fromFileName(fileName)
        McpExecutionOutcome(
          resultJson = jsonObject(
            "status" to jsonStr("written"),
            "path" to jsonStr(rawPath),
            "bytes" to content.length.toString(),
          ),
          isError = false,
          sideEffect = McpSideEffect.WriteFile(folderPath, fileName, lang, content),
        )
      }

      "workspace_mkdir" -> {
        val path = args["path"].orEmpty().trim('/')
        if (path.isBlank()) return errorOutcome("Missing required 'path' argument.")
        McpExecutionOutcome(
          resultJson = jsonObject(
            "status" to jsonStr("created"),
            "folder" to jsonStr(path),
          ),
          isError = false,
          sideEffect = McpSideEffect.CreateFolder(path),
        )
      }

      "workspace_delete" -> {
        val path = args["path"].orEmpty().trim('/')
        if (path.isBlank()) return errorOutcome("Missing required 'path' argument.")
        val fileMatch = files.firstOrNull { it.fullPath.equals(path, ignoreCase = true) || it.name.equals(path, ignoreCase = true) }
        if (fileMatch != null) {
          if (files.size <= 1) return errorOutcome("Cannot delete the last remaining file.")
          return McpExecutionOutcome(
            resultJson = jsonObject(
              "status" to jsonStr("deleted_file"),
              "path" to jsonStr(fileMatch.fullPath),
            ),
            isError = false,
            sideEffect = McpSideEffect.DeleteFile(fileMatch.id),
          )
        }
        val folderMatch = folders.firstOrNull { it.path.equals(path, ignoreCase = true) }
        if (folderMatch != null) {
          return McpExecutionOutcome(
            resultJson = jsonObject(
              "status" to jsonStr("deleted_folder"),
              "path" to jsonStr(folderMatch.path),
            ),
            isError = false,
            sideEffect = McpSideEffect.DeleteFolder(folderMatch.path),
          )
        }
        errorOutcome("Path not found: $path")
      }

      "analyzer_lint" -> {
        val path = args["path"].orEmpty().trim('/')
        val target = resolveByPathOrActive(path, files, activeFile)
          ?: return errorOutcome("File not found: $path")
        val content = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val analysis = CleanCodeAnalyzer.analyze(content, lang, lintConfig)
        val diagObjects = analysis.diagnostics.map { d ->
          jsonObject(
            "line" to d.line.toString(),
            "severity" to jsonStr(d.severity.name),
            "ruleId" to jsonStr(d.ruleId),
            "title" to jsonStr(d.title),
          )
        }
        McpExecutionOutcome(
          resultJson = jsonObject(
            "path" to jsonStr(target.fullPath),
            "cleanScore" to analysis.cleanScore.toString(),
            "diagnostics" to jsonArray(diagObjects),
          ),
          isError = false,
        )
      }

      "analyzer_organize_imports" -> {
        val path = args["path"].orEmpty().trim('/')
        val target = resolveByPathOrActive(path, files, activeFile)
          ?: return errorOutcome("File not found: $path")
        val content = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val organized = ImportOrganizer.organize(content, lang)
        McpExecutionOutcome(
          resultJson = jsonObject(
            "path" to jsonStr(target.fullPath),
            "changed" to (organized != content).toString(),
          ),
          isError = false,
          sideEffect = if (organized != content) {
            McpSideEffect.WriteFile(target.folderPath, target.name, lang, organized)
          } else McpSideEffect.None,
        )
      }

      "formatter_prettier" -> {
        val path = args["path"].orEmpty().trim('/')
        val target = resolveByPathOrActive(path, files, activeFile)
          ?: return errorOutcome("File not found: $path")
        val content = if (target.id == activeFile?.id) currentCode else target.content
        val lang = Language.fromFileName(target.name)
        val formatted = PrettierFormatter.format(content, lang)
        McpExecutionOutcome(
          resultJson = jsonObject(
            "path" to jsonStr(target.fullPath),
            "formatted" to (formatted != content).toString(),
          ),
          isError = false,
          sideEffect = if (formatted != content) {
            McpSideEffect.WriteFile(target.folderPath, target.name, lang, formatted)
          } else McpSideEffect.None,
        )
      }

      "runtime_exec" -> {
        val command = args["command"].orEmpty().trim()
        if (command.isBlank()) return errorOutcome("Missing 'command' argument.")
        val res = TerminalEngine.execute(command, files, activeFile, currentCode, lintConfig)
        val outArray = jsonArray(res.entries.map { jsonStr(it.text) })
        McpExecutionOutcome(
          resultJson = jsonObject(
            "command" to jsonStr(command),
            "output" to outArray,
          ),
          isError = false,
          sideEffect = McpSideEffect.RunTerminalCommand(command),
        )
      }

      "host_status" -> {
        McpExecutionOutcome(
          resultJson = jsonObject(
            "running" to isServerRunning.toString(),
            "host" to jsonStr("127.0.0.1"),
            "port" to serverPort.toString(),
            "url" to jsonStr(if (isServerRunning) "http://127.0.0.1:$serverPort/" else ""),
          ),
          isError = false,
        )
      }

      else -> errorOutcome("Unknown MCP tool: $toolName")
    }
  }

  private fun resolveByPathOrActive(
    path: String,
    files: List<CodeFileEntity>,
    activeFile: CodeFileEntity?,
  ): CodeFileEntity? {
    if (path.isBlank()) return activeFile
    return files.firstOrNull {
      it.fullPath.equals(path, ignoreCase = true) || it.name.equals(path, ignoreCase = true)
    }
  }

  private fun errorOutcome(message: String): McpExecutionOutcome =
    McpExecutionOutcome(
      resultJson = jsonObject("error" to jsonStr(message)),
      isError = true,
    )

  private fun parseJsonObjectArgs(raw: String): Map<String, String>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyMap()
    if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
    val result = linkedMapOf<String, String>()
    var i = 1
    val end = trimmed.length - 1
    while (i < end) {
      while (i < end && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
      if (i >= end) break
      if (trimmed[i] != '"') return null
      val keyRes = readJsonString(trimmed, i) ?: return null
      i = keyRes.second
      while (i < end && trimmed[i].isWhitespace()) i++
      if (i >= end || trimmed[i] != ':') return null
      i++
      while (i < end && trimmed[i].isWhitespace()) i++
      if (i >= end) return null
      val value = when (trimmed[i]) {
        '"' -> {
          val valRes = readJsonString(trimmed, i) ?: return null
          i = valRes.second
          valRes.first
        }
        else -> {
          val start = i
          while (i < end && trimmed[i] != ',') i++
          trimmed.substring(start, i).trim()
        }
      }
      result[keyRes.first] = value
    }
    return result
  }

  private fun readJsonString(src: String, startQuoteIdx: Int): Pair<String, Int>? {
    val sb = StringBuilder()
    var i = startQuoteIdx + 1
    while (i < src.length) {
      val ch = src[i]
      when {
        ch == '"' -> return sb.toString() to (i + 1)
        ch == '\\' && i + 1 < src.length -> {
          val next = src[i + 1]
          when (next) {
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            else -> sb.append(next)
          }
          i += 2
        }
        else -> {
          sb.append(ch)
          i++
        }
      }
    }
    return null
  }

  private fun jsonStr(value: String): String {
    val escaped = buildString(value.length + 8) {
      for (c in value) {
        when (c) {
          '\\' -> append("\\\\")
          '"' -> append("\\\"")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> append(c)
        }
      }
    }
    return "\"$escaped\""
  }

  private fun jsonObject(vararg entries: Pair<String, String>): String {
    if (entries.isEmpty()) return "{}"
    val body = entries.joinToString(",\n") { (k, v) ->
      "  ${jsonStr(k)}: ${indentNested(v, 2)}"
    }
    return "{\n$body\n}"
  }

  private fun jsonArray(items: List<String>): String {
    if (items.isEmpty()) return "[]"
    val body = items.joinToString(",\n") { item ->
      "  ${indentNested(item, 2)}"
    }
    return "[\n$body\n]"
  }

  private fun indentNested(raw: String, spaces: Int): String {
    val pad = " ".repeat(spaces)
    val lines = raw.lines()
    return if (lines.size <= 1) raw else lines.first() + "\n" + lines.drop(1).joinToString("\n") { "$pad$it" }
  }
}
