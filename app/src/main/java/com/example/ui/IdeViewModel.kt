package com.example.ui

import android.app.Application
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CodeFileEntity
import com.example.data.LintPreferencesRepository
import com.example.data.StarterSamples
import com.example.data.WorkspaceDatabase
import com.example.data.WorkspaceRepository
import com.example.engine.AnalysisResult
import com.example.engine.CleanCodeAnalyzer
import com.example.engine.ImportOrganizer
import com.example.engine.Language
import com.example.engine.LintConfig
import com.example.engine.LintDiagnostic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IdeUiState(
  val files: List<CodeFileEntity> = emptyList(),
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
  val isDarkTheme: Boolean = true,
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val highlightedLine: Int? = null,
  val fileScores: Map<Long, Int> = emptyMap(),
)

class IdeViewModel(application: Application) : AndroidViewModel(application) {

  private var workspaceRepo: WorkspaceRepository? = null
  private var prefsRepo: LintPreferencesRepository? = null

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
        WorkspaceRepository(db.codeFileDao()).also {
          workspaceRepo = it
          it.ensureSeeded()
        }
      }.getOrNull()

      val prefs = runCatching {
        LintPreferencesRepository(application).also { prefsRepo = it }
      }.getOrNull()

      if (prefs != null) {
        launch {
          prefs.configFlow.collect { config ->
            _uiState.update { state ->
              val analysis = CleanCodeAnalyzer.analyze(state.editorValue.text, state.language, config)
              state.copy(lintConfig = config, analysis = analysis)
            }
          }
        }
      }

      if (repo != null) {
        launch {
          repo.filesFlow.collect { files ->
            applyFilesUpdate(files)
          }
        }
      } else {
        // Fallback in-memory workspace if database initialization fails
        val fallbackFiles = StarterSamples.defaultFiles().mapIndexed { idx, file ->
          file.copy(id = (idx + 1).toLong())
        }
        applyFilesUpdate(fallbackFiles)
      }
    }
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

  fun clearFocusedLine() {
    _uiState.update { it.copy(highlightedLine = null) }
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

  fun createNewFile(name: String, language: Language) {
    viewModelScope.launch(Dispatchers.IO) {
      persistCurrentImmediately()
      val newId = workspaceRepo?.createFile(name, language)
      if (newId != null) {
        val created = _uiState.value.files.firstOrNull { it.id == newId }
        if (created != null) {
          selectFile(created.id)
        }
      }
      emitMessage("Created file")
    }
  }

  fun deleteFile(fileId: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      workspaceRepo?.deleteFile(fileId)
      emitMessage("Deleted file")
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
