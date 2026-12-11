package com.example.ui

import android.app.Application
import android.util.Log
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiCodingAssistant
import com.example.ai.AiStreamChunk
import com.example.data.CodeFileEntity
import com.example.data.LintPreferencesRepository
import com.example.data.StarterSamples
import com.example.data.WorkspaceDatabase
import com.example.data.WorkspaceFolderEntity
import com.example.data.WorkspaceRepository
import com.example.engine.AnalysisResult
import com.example.engine.CleanCodeAnalyzer
import com.example.engine.ExtensionRegistry
import com.example.engine.ImportOrganizer
import com.example.engine.Language
import com.example.engine.LintConfig
import com.example.engine.LintDiagnostic
import com.example.engine.McpCallLog
import com.example.engine.McpSideEffect
import com.example.engine.McpToolRegistry
import com.example.engine.PrettierFormatter
import com.example.engine.TerminalEngine
import com.example.engine.TerminalEntry
import com.example.engine.TerminalLineKind
import com.example.engine.TerminalSideEffect
import com.example.runtime.LinuxEnvInfo
import com.example.runtime.LinuxShellEngine
import com.example.runtime.LocalHostState
import com.example.runtime.LocalWebServer
import com.example.ui.components.PendingJsRunRequest
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "IdeViewModel"

enum class IdeViewMode {
  EDITOR,
  PREVIEW,
  TERMINAL,
  ASSISTANT,
  HOST_LINUX,
}

data class IdeUiState(
  val files: List<CodeFileEntity> = emptyList(),
  val folders: List<WorkspaceFolderEntity> = emptyList(),
  val activeFile: CodeFileEntity? = null,
  val editorValue: TextFieldValue = TextFieldValue(""),
  val language: Language = Language.VUE,
  val analysis: AnalysisResult = AnalysisResult(
    diagnostics = emptyList(),
    cleanScore = 100,
    errorCount = 0,
    warningCount = 0,
    refactorCount = 0,
    importIssueCount = 0,
    isImportsOrganized = true,
  ),
  val lintConfig: LintConfig = LintConfig(),
  val enabledExtensionIds: Set<String> = ExtensionRegistry.defaultEnabledIds,
  val preferredAiProvider: String = "gemini",
  val openAiEndpoint: String = "https://api.openai.com/v1/chat/completions",
  val openAiModel: String = "gpt-4o-mini",
  val openAiApiKey: String = "",
  val isDarkTheme: Boolean = true,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val highlightedLine: Int? = null,
  val fileScores: Map<Long, Int> = emptyMap(),
  val viewMode: IdeViewMode = IdeViewMode.EDITOR,
  val terminalEntries: List<TerminalEntry> = TerminalEngine.welcomeEntries(),
  val commandHistory: List<String> = emptyList(),
  val workingDir: String = "",
  val pendingJsRun: PendingJsRunRequest? = null,
  val hostState: LocalHostState = LocalHostState(),
  val useLocalhostPreview: Boolean = false,
  val linuxInfo: LinuxEnvInfo = LinuxEnvInfo("Linux", "aarch64", "/workspace", 0L),
  val linuxQuickOutput: List<String> = emptyList(),
  val aiMessages: List<AiChatMessage> = emptyList(),
  val aiStreamingText: String? = null,
  val aiIsLoading: Boolean = false,
  val mcpCallLogs: List<McpCallLog> = emptyList(),
)

class IdeViewModel(application: Application) : AndroidViewModel(application) {

  private var workspaceRepo: WorkspaceRepository? = null
  private var prefsRepo: LintPreferencesRepository? = null
  private val workspaceRoot = File(application.filesDir, "workspace")
  private var localServer: LocalWebServer? = null
  private val aiAssistant by lazy { AiCodingAssistant() }

  private val _uiState = MutableStateFlow(IdeUiState())
  val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

  private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val events: SharedFlow<String> = _events.asSharedFlow()

  private val undoStack = ArrayDeque<String>()
  private val redoStack = ArrayDeque<String>()
  private var saveJob: Job? = null

  init {
    viewModelScope.launch(Dispatchers.IO) {
      val repo = runCatching {
        val db = WorkspaceDatabase.getInstance(application)
        WorkspaceRepository(db.codeFileDao(), application).also {
          workspaceRepo = it
          it.ensureSeeded()
        }
      }.getOrNull()

      val prefs = runCatching {
        LintPreferencesRepository(application).also { prefsRepo = it }
      }.getOrNull()

      val server = runCatching {
        LocalWebServer(workspaceRoot).also { localServer = it }
      }.getOrNull()

      val envInfo = LinuxShellEngine.inspectEnvironment(workspaceRoot)
      _uiState.update { it.copy(linuxInfo = envInfo) }

      if (server != null) {
        launch {
          server.state.collect { hs ->
            _uiState.update { it.copy(hostState = hs) }
          }
        }
      }

      if (prefs != null) {
        launch {
          prefs.prefsFlow.collect { pref ->
            _uiState.update { state ->
              val analysis = CleanCodeAnalyzer.analyze(state.editorValue.text, state.language, pref.lintConfig)
              state.copy(
                lintConfig = pref.lintConfig,
                enabledExtensionIds = pref.enabledExtensionIds,
                preferredAiProvider = pref.preferredAiProvider,
                openAiEndpoint = pref.openAiEndpoint,
                openAiModel = pref.openAiModel,
                openAiApiKey = pref.openAiApiKey,
                analysis = analysis,
              )
            }
          }
        }
      }

      if (repo != null) {
        launch {
          repo.foldersFlow.collect { folders ->
            _uiState.update { it.copy(folders = folders) }
          }
        }
        launch {
          repo.filesFlow.collect { files ->
            applyFilesUpdate(files)
          }
        }
      } else {
        val fallbackFiles = StarterSamples.defaultFiles().mapIndexed { idx, file ->
          file.copy(id = (idx + 1).toLong())
        }
        _uiState.update { it.copy(folders = StarterSamples.defaultFolders()) }
        applyFilesUpdate(fallbackFiles)
      }
    }
  }

  override fun onCleared() {
    localServer?.stop()
    super.onCleared()
  }

  private fun applyFilesUpdate(files: List<CodeFileEntity>) {
    _uiState.update { state ->
      val currentActiveId = state.activeFile?.id
      val active = files.firstOrNull { it.id == currentActiveId } ?: files.firstOrNull()
      val scores = files.associate { file ->
        val lang = Language.fromFileName(file.name)
        file.id to CleanCodeAnalyzer.analyze(file.content, lang, state.lintConfig).cleanScore
      }
      if (active != null && (currentActiveId == null || files.none { it.id == currentActiveId })) {
        val lang = Language.fromFileName(active.name)
        undoStack.clear()
        redoStack.clear()
        val analysis = CleanCodeAnalyzer.analyze(active.content, lang, state.lintConfig)
        state.copy(
          files = files,
          activeFile = active,
          editorValue = TextFieldValue(active.content),
          language = lang,
          analysis = analysis,
          canUndo = false,
          canRedo = false,
          highlightedLine = null,
          fileScores = scores,
        )
      } else {
        state.copy(
          files = files,
          activeFile = active ?: state.activeFile,
          fileScores = scores,
        )
      }
    }
  }

  fun selectFile(fileId: Long) {
    val file = _uiState.value.files.firstOrNull { it.id == fileId } ?: return
    if (file.id == _uiState.value.activeFile?.id) return
    saveJob?.cancel()
    persistCurrentImmediately()

    val lang = Language.fromFileName(file.name)
    undoStack.clear()
    redoStack.clear()
    _uiState.update { state ->
      val analysis = CleanCodeAnalyzer.analyze(file.content, lang, state.lintConfig)
      state.copy(
        activeFile = file,
        editorValue = TextFieldValue(file.content),
        language = lang,
        analysis = analysis,
        canUndo = false,
        canRedo = false,
        highlightedLine = null,
      )
    }
  }

  fun onEditorValueChange(newValue: TextFieldValue) {
    val prevText = _uiState.value.editorValue.text
    if (newValue.text != prevText) {
      pushUndo(prevText)
    }
    _uiState.update { state ->
      val analysis = CleanCodeAnalyzer.analyze(newValue.text, state.language, state.lintConfig)
      val activeId = state.activeFile?.id
      val updatedScores = if (activeId != null) {
        state.fileScores + (activeId to analysis.cleanScore)
      } else state.fileScores

      state.copy(
        editorValue = newValue,
        analysis = analysis,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        fileScores = updatedScores,
      )
    }
    if (newValue.text != prevText) {
      scheduleSave(newValue.text)
    }
  }

  fun insertSnippet(snippet: String) {
    val current = _uiState.value.editorValue
    val text = current.text
    val start = current.selection.start.coerceIn(0, text.length)
    val end = current.selection.end.coerceIn(start, text.length)
    val updatedText = text.substring(0, start) + snippet + text.substring(end)
    val cursorOffset = when {
      snippet in listOf("{}", "()", "\"\"", "''", "<>", "[]") -> start + 1
      snippet.endsWith("=\"\"") -> start + snippet.length - 1
      snippet == "var(--)" -> start + 6
      snippet == "<!--  -->" -> start + 5
      else -> start + snippet.length
    }
    onEditorValueChange(
      TextFieldValue(
        text = updatedText,
        selection = TextRange(cursorOffset),
      )
    )
  }

  fun organizeImports() {
    val state = _uiState.value
    val analysisBefore = ImportOrganizer.analyze(state.editorValue.text, state.language)
    val organized = analysisBefore.organizedCode
    if (organized == state.editorValue.text) {
      emitMessage("Imports are already clean and organized")
      return
    }
    applyCodeTransformation(organized)
    val removedCount = analysisBefore.unusedStatements.size + analysisBefore.duplicateStatements.size
    val msg = if (removedCount > 0) {
      "Organized imports & removed $removedCount unused/duplicate"
    } else {
      "Imports grouped & sorted alphabetically"
    }
    emitMessage(msg)
  }

  fun formatWithPrettier() {
    val state = _uiState.value
    val formatted = PrettierFormatter.format(state.editorValue.text, state.language)
    if (formatted == state.editorValue.text) {
      emitMessage("Already formatted with Prettier")
      return
    }
    applyCodeTransformation(formatted)
    emitMessage("Formatted ${state.activeFile?.name ?: "file"} with Prettier")
  }

  fun fixAllSafeIssues() {
    val state = _uiState.value
    val fixed = CleanCodeAnalyzer.fixAllSafeIssues(
      state.editorValue.text,
      state.language,
      state.lintConfig,
    )
    if (fixed == state.editorValue.text) {
      emitMessage("No safe auto-fixes remaining")
      return
    }
    applyCodeTransformation(fixed)
    emitMessage("Applied safe refactorings & organized imports")
  }

  fun applyQuickFix(diagnostic: LintDiagnostic) {
    val fix = diagnostic.fix ?: return
    applyCodeTransformation(fix.replacementCode)
    emitMessage("Applied: ${fix.title}")
  }

  fun focusLine(line: Int) {
    _uiState.update { it.copy(highlightedLine = line) }
  }

  fun undo() {
    if (undoStack.isEmpty()) return
    val currentText = _uiState.value.editorValue.text
    redoStack.addLast(currentText)
    val restored = undoStack.removeLast()
    setEditorTextWithoutUndoPush(restored)
  }

  fun redo() {
    if (redoStack.isEmpty()) return
    val currentText = _uiState.value.editorValue.text
    undoStack.addLast(currentText)
    val restored = redoStack.removeLast()
    setEditorTextWithoutUndoPush(restored)
  }

  fun toggleTheme() {
    _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
  }

  fun saveWithAutoOrganize() {
    val state = _uiState.value
    if (state.lintConfig.autoOrganizeOnSave) {
      val organized = ImportOrganizer.organize(state.editorValue.text, state.language)
      if (organized != state.editorValue.text) {
        applyCodeTransformation(organized)
        emitMessage("Saved & auto-organized imports")
        return
      }
    }
    persistCurrentImmediately()
    emitMessage("Saved ${state.activeFile?.name ?: "file"}")
  }

  fun createNewFile(name: String, language: Language, folderPath: String = "") {
    viewModelScope.launch(Dispatchers.IO) {
      persistCurrentImmediately()
      val newId = workspaceRepo?.createFile(name, language, folderPath)
      if (newId != null) {
        val created = _uiState.value.files.firstOrNull { it.id == newId }
        if (created != null) {
          selectFile(created.id)
        }
      }
      emitMessage("Created file")
    }
  }

  fun renameOrMoveFile(file: CodeFileEntity, newName: String, newFolder: String) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.renameOrMoveFile(file, newName, newFolder)
      emitMessage("Updated ${newName.trim()}")
    }
  }

  fun deleteFile(fileId: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.deleteFile(fileId)
      emitMessage("Deleted file")
    }
  }

  fun createFolder(parentPath: String, folderName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val cleanParent = parentPath.trim('/')
      val cleanName = folderName.trim('/')
      val target = if (cleanParent.isEmpty()) cleanName else "$cleanParent/$cleanName"
      workspaceRepo?.createFolder(target)
      emitMessage("Created folder $target")
    }
  }

  fun renameFolder(oldPath: String, newPath: String) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.renameFolder(oldPath, newPath)
      emitMessage("Renamed folder")
    }
  }

  fun deleteFolder(folderPath: String) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.deleteFolder(folderPath)
      emitMessage("Deleted folder $folderPath")
    }
  }

  fun resetSampleWorkspace() {
    viewModelScope.launch(Dispatchers.IO) {
      undoStack.clear()
      redoStack.clear()
      workspaceRepo?.resetSamples()
      emitMessage("Restored starter clean-code samples")
    }
  }

  fun updateLintConfig(transform: (LintConfig) -> LintConfig) {
    viewModelScope.launch(Dispatchers.IO) {
      prefsRepo?.updateConfig(transform)
    }
  }

  fun toggleExtension(extensionId: String, enabled: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      prefsRepo?.setExtensionEnabled(extensionId, enabled)
      emitMessage("${if (enabled) "Enabled" else "Disabled"} extension")
    }
  }

  fun saveOpenAiConfig(provider: String, endpoint: String, model: String, apiKey: String) {
    viewModelScope.launch(Dispatchers.IO) {
      prefsRepo?.updateOpenAiConfig(provider, endpoint, model, apiKey)
      emitMessage("Saved AI provider settings")
    }
  }

  fun switchViewMode(mode: IdeViewMode) {
    _uiState.update { it.copy(viewMode = mode) }
  }

  fun jumpToLineInEditor(line: Int) {
    _uiState.update { it.copy(viewMode = IdeViewMode.EDITOR, highlightedLine = line) }
  }

  fun runActiveFileInTerminal() {
    _uiState.update { it.copy(viewMode = IdeViewMode.TERMINAL) }
    executeTerminalCommand("run")
  }

  fun clearTerminal() {
    _uiState.update { it.copy(terminalEntries = TerminalEngine.welcomeEntries()) }
  }

  fun executeTerminalCommand(rawCommand: String) {
    val trimmed = rawCommand.trim()
    if (trimmed.isEmpty()) return
    val state = _uiState.value
    val outcome = TerminalEngine.execute(
      rawCommand = trimmed,
      files = state.files,
      activeFile = state.activeFile,
      currentCode = state.editorValue.text,
      lintConfig = state.lintConfig,
      workspaceRoot = workspaceRoot,
      workingDir = state.workingDir,
      isServerRunning = state.hostState.isRunning,
      serverPort = state.hostState.port,
    )

    var nextPendingJsRun: PendingJsRunRequest? = state.pendingJsRun
    when (val effect = outcome.sideEffect) {
      TerminalSideEffect.None -> Unit
      TerminalSideEffect.ClearTerminal -> {
        _uiState.update {
          it.copy(
            terminalEntries = TerminalEngine.welcomeEntries(),
            commandHistory = (it.commandHistory + trimmed).takeLast(30),
          )
        }
        return
      }
      TerminalSideEffect.SyncDiskToRoom -> {
        viewModelScope.launch(Dispatchers.IO) {
          workspaceRepo?.syncDiskToRoom()
        }
      }
      is TerminalSideEffect.UpdateWorkingDir -> {
        _uiState.update { it.copy(workingDir = effect.cwd) }
      }
      is TerminalSideEffect.SelectFile -> selectFile(effect.fileId)
      is TerminalSideEffect.CreateFile -> createNewFile(effect.name, effect.language, effect.folderPath)
      is TerminalSideEffect.DeleteFile -> deleteFile(effect.fileId)
      is TerminalSideEffect.UpdateActiveCode -> applyCodeTransformation(effect.newCode)
      is TerminalSideEffect.UpdateOtherFile -> {
        viewModelScope.launch(Dispatchers.IO) {
          workspaceRepo?.saveFile(effect.file.copy(content = effect.newCode))
        }
      }
      is TerminalSideEffect.RunJsInWebView -> {
        nextPendingJsRun = PendingJsRunRequest(
          id = System.nanoTime(),
          fileName = effect.fileName,
          script = effect.script,
        )
      }
      is TerminalSideEffect.ToggleHostServer -> {
        if (effect.start) startLocalServer(effect.port ?: state.hostState.port)
        else localServer?.stop()
      }
    }

    _uiState.update { current ->
      current.copy(
        terminalEntries = (current.terminalEntries + outcome.entries).takeLast(250),
        commandHistory = (current.commandHistory + trimmed).takeLast(30),
        workingDir = outcome.newWorkingDir ?: current.workingDir,
        pendingJsRun = nextPendingJsRun,
      )
    }
  }

  fun onJsRunCompleted(runId: Long, lines: List<String>, isError: Boolean) {
    _uiState.update { state ->
      if (state.pendingJsRun?.id != runId) return@update state
      val kind = if (isError) TerminalLineKind.ERROR else TerminalLineKind.OUTPUT
      val baseId = System.nanoTime()
      val newEntries = lines.mapIndexed { idx, line ->
        TerminalEntry(id = baseId + idx, text = line, kind = kind)
      }
      state.copy(
        terminalEntries = (state.terminalEntries + newEntries).takeLast(250),
        pendingJsRun = null,
      )
    }
  }

  // Local Host & Linux Controls
  fun toggleLocalhostServer(port: Int) {
    val running = _uiState.value.hostState.isRunning
    if (running) {
      localServer?.stop()
      emitMessage("Stopped localhost server")
    } else {
      startLocalServer(port)
    }
  }

  fun selectLocalhostPort(port: Int) {
    val running = _uiState.value.hostState.isRunning
    _uiState.update { it.copy(hostState = it.hostState.copy(port = port, url = "http://127.0.0.1:$port/")) }
    if (running) {
      startLocalServer(port)
    }
  }

  private fun startLocalServer(port: Int) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.syncRoomToDisk()
      localServer?.start(port)
      emitMessage("Localhost server listening on 127.0.0.1:$port")
    }
  }

  fun openLocalhostInPreview() {
    if (!_uiState.value.hostState.isRunning) {
      startLocalServer(_uiState.value.hostState.port)
    }
    _uiState.update { it.copy(useLocalhostPreview = true, viewMode = IdeViewMode.PREVIEW) }
  }

  fun setUseLocalhostPreview(enabled: Boolean) {
    _uiState.update { it.copy(useLocalhostPreview = enabled) }
  }

  fun clearLocalhostLogs() {
    localServer?.clearLogs()
  }

  fun runQuickLinuxCommand(command: String) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.syncRoomToDisk()
      val res = LinuxShellEngine.execute(command, workspaceRoot, _uiState.value.workingDir)
      if (res.mutatedDisk) workspaceRepo?.syncDiskToRoom()
      _uiState.update {
        it.copy(
          linuxQuickOutput = listOf("$ $command") + res.outputLines,
          workingDir = res.newWorkingDir,
        )
      }
    }
  }

  // AI Coding Assistant & MCP Functions
  fun sendAiPrompt(rawPrompt: String) {
    val prompt = rawPrompt.trim()
    if (prompt.isEmpty() || _uiState.value.aiIsLoading) return

    val state = _uiState.value
    val userMsg = AiChatMessage(id = System.nanoTime(), isUser = true, text = prompt)
    val priorHistory = state.aiMessages

    _uiState.update {
      it.copy(
        aiMessages = it.aiMessages + userMsg,
        aiIsLoading = true,
        aiStreamingText = null,
      )
    }

    val activePath = state.activeFile?.fullPath ?: "untitled.${state.language.extension}"
    val contextPrompt = """
      Active file: $activePath (${state.language.displayName}, Clean Score: ${state.analysis.cleanScore}%)
      Diagnostics (${state.analysis.diagnostics.size}):
      ${state.analysis.diagnostics.take(8).joinToString("\n") { "- Ln ${it.line} [${it.ruleId}]: ${it.title}" }}

      Active file content:
      ```${state.language.extension}
      ${state.editorValue.text}
      ```

      User request: $prompt
    """.trimIndent()

    val useOpenAi = state.preferredAiProvider == "openai" &&
      ExtensionRegistry.EXT_OPENAI in state.enabledExtensionIds

    viewModelScope.launch {
      try {
        val rawReply = if (useOpenAi) {
          aiAssistant.callOpenAiCompatible(
            endpoint = state.openAiEndpoint,
            model = state.openAiModel,
            apiKey = state.openAiApiKey,
            history = priorHistory,
            userPromptWithContext = contextPrompt,
          )
        } else {
          var finalText = ""
          aiAssistant.streamGeminiChat(priorHistory, contextPrompt).collect { chunk ->
            when (chunk) {
              is AiStreamChunk.Delta -> {
                _uiState.update { it.copy(aiStreamingText = chunk.accumulatedText) }
              }
              is AiStreamChunk.Completed -> {
                finalText = chunk.fullText
              }
            }
          }
          finalText
        }

        if (rawReply.isBlank()) {
          _uiState.update {
            it.copy(
              aiIsLoading = false,
              aiStreamingText = null,
              aiMessages = it.aiMessages + AiChatMessage(
                id = System.nanoTime(),
                isUser = false,
                text = "Model returned an empty response.",
                isError = true,
              ),
            )
          }
          return@launch
        }

        val mcpEnabled = ExtensionRegistry.EXT_MCP in state.enabledExtensionIds
        val antigravityEnabled = ExtensionRegistry.EXT_ANTIGRAVITY in state.enabledExtensionIds
        val mcpSummaries = mutableListOf<String>()
        if (mcpEnabled && antigravityEnabled) {
          val callPattern = Regex("""\[\[MCP_CALL:\s*([A-Za-z0-9_]+)\s*(\{[^\n]*\})?\s*\]\]""")
          callPattern.findAll(rawReply).forEach { match ->
            val toolName = match.groupValues[1]
            val argsJson = match.groupValues[2].ifBlank { "{}" }
            val result = invokeMcpToolInternal(toolName, argsJson)
            mcpSummaries += "$toolName -> ${if (result.isError) "error" else "ok"}"
          }
        }

        val extractedCode = extractFirstCodeBlock(rawReply)
        _uiState.update {
          it.copy(
            aiIsLoading = false,
            aiStreamingText = null,
            aiMessages = it.aiMessages + AiChatMessage(
              id = System.nanoTime(),
              isUser = false,
              text = rawReply,
              mcpCalls = mcpSummaries,
              extractedCode = extractedCode,
            ),
          )
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "AI request timed out", e)
        _uiState.update {
          it.copy(
            aiIsLoading = false,
            aiStreamingText = null,
            aiMessages = it.aiMessages + AiChatMessage(
              id = System.nanoTime(),
              isUser = false,
              text = "AI request timed out. Please try again.",
              isError = true,
            ),
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "AI assistant error", e)
        _uiState.update {
          it.copy(
            aiIsLoading = false,
            aiStreamingText = null,
            aiMessages = it.aiMessages + AiChatMessage(
              id = System.nanoTime(),
              isUser = false,
              text = e.localizedMessage ?: "AI request failed.",
              isError = true,
            ),
          )
        }
      }
    }
  }

  fun applyAiCodeToEditor(code: String) {
    applyCodeTransformation(code)
    emitMessage("Applied AI code to ${_uiState.value.activeFile?.name ?: "editor"}")
  }

  fun clearAiChat() {
    _uiState.update { it.copy(aiMessages = emptyList(), aiStreamingText = null) }
  }

  fun invokeMcpTool(toolName: String, argsJson: String) {
    invokeMcpToolInternal(toolName, argsJson)
  }

  private fun invokeMcpToolInternal(toolName: String, argsJson: String): com.example.engine.McpExecutionOutcome {
    val state = _uiState.value
    val outcome = McpToolRegistry.invoke(
      toolName = toolName,
      argsJson = argsJson,
      files = state.files,
      folders = state.folders,
      activeFile = state.activeFile,
      currentCode = state.editorValue.text,
      lintConfig = state.lintConfig,
      isServerRunning = state.hostState.isRunning,
      serverPort = state.hostState.port,
    )

    when (val effect = outcome.sideEffect) {
      McpSideEffect.None -> Unit
      is McpSideEffect.WriteFile -> {
        val active = state.activeFile
        if (active != null && active.folderPath == effect.folderPath && active.name.equals(effect.fileName, ignoreCase = true)) {
          applyCodeTransformation(effect.content)
        } else {
          viewModelScope.launch(Dispatchers.IO) {
            workspaceRepo?.createFile(effect.fileName, effect.language, effect.folderPath, effect.content)
          }
        }
      }
      is McpSideEffect.CreateFolder -> {
        viewModelScope.launch(Dispatchers.IO) { workspaceRepo?.createFolder(effect.path) }
      }
      is McpSideEffect.DeleteFile -> deleteFile(effect.fileId)
      is McpSideEffect.DeleteFolder -> deleteFolder(effect.path)
      is McpSideEffect.RunTerminalCommand -> executeTerminalCommand(effect.command)
    }

    val logEntry = McpCallLog(
      id = System.nanoTime(),
      toolName = toolName,
      argsJson = argsJson,
      resultJson = outcome.resultJson,
      isError = outcome.isError,
    )
    _uiState.update { it.copy(mcpCallLogs = (it.mcpCallLogs + logEntry).takeLast(30)) }
    return outcome
  }

  private fun extractFirstCodeBlock(markdown: String): String? {
    val match = Regex("""```[A-Za-z0-9_+-]*\r?\n([\s\S]*?)```""").find(markdown)
    return match?.groupValues?.get(1)?.trimEnd()
  }

  private fun applyCodeTransformation(newCode: String) {
    val prev = _uiState.value.editorValue.text
    if (newCode == prev) return
    pushUndo(prev)
    setEditorTextWithoutUndoPush(newCode)
  }

  private fun setEditorTextWithoutUndoPush(newCode: String) {
    _uiState.update { state ->
      val analysis = CleanCodeAnalyzer.analyze(newCode, state.language, state.lintConfig)
      val activeId = state.activeFile?.id
      val updatedScores = if (activeId != null) {
        state.fileScores + (activeId to analysis.cleanScore)
      } else state.fileScores
      state.copy(
        editorValue = TextFieldValue(
          text = newCode,
          selection = TextRange(newCode.length.coerceAtMost(state.editorValue.selection.start)),
        ),
        analysis = analysis,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        fileScores = updatedScores,
      )
    }
    scheduleSave(newCode)
  }

  private fun pushUndo(snapshot: String) {
    if (undoStack.lastOrNull() == snapshot) return
    if (undoStack.size >= 40) {
      undoStack.removeFirst()
    }
    undoStack.addLast(snapshot)
    redoStack.clear()
  }

  private fun scheduleSave(content: String) {
    val active = _uiState.value.activeFile ?: return
    saveJob?.cancel()
    saveJob = viewModelScope.launch(Dispatchers.IO) {
      delay(350)
      workspaceRepo?.saveFile(active.copy(content = content))
    }
  }

  private fun persistCurrentImmediately() {
    val active = _uiState.value.activeFile ?: return
    val text = _uiState.value.editorValue.text
    if (active.content != text) {
      viewModelScope.launch(Dispatchers.IO) {
        workspaceRepo?.saveFile(active.copy(content = text))
      }
    }
  }

  private fun emitMessage(message: String) {
    _events.tryEmit(message)
  }
}
