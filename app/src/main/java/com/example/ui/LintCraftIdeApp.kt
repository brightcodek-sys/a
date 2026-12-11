package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.CodeEditorCanvas
import com.example.ui.components.DeveloperSymbolToolbar
import com.example.ui.components.DiagnosticFilter
import com.example.ui.components.FileTabStrip
import com.example.ui.components.LintRulesSheetContent
import com.example.ui.components.LiveLintStatusStrip
import com.example.ui.components.NewFileDialog
import com.example.ui.components.ProblemsAndRefactorPanel
import com.example.ui.components.WorkspaceExplorerSheetContent
import com.example.ui.theme.LintCraftTheme
import com.example.ui.theme.LocalIdeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LintCraftIdeApp(viewModel: IdeViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  var showProblemsSheet by remember { mutableStateOf(false) }
  var problemsFilter by remember { mutableStateOf(DiagnosticFilter.ALL) }
  var showWorkspaceSheet by remember { mutableStateOf(false) }
  var showRulesSheet by remember { mutableStateOf(false) }
  var showNewFileDialog by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    viewModel.events.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  BackHandler(enabled = showProblemsSheet || showWorkspaceSheet || showRulesSheet || showNewFileDialog) {
    showProblemsSheet = false
    showWorkspaceSheet = false
    showRulesSheet = false
    showNewFileDialog = false
  }

  LintCraftTheme(darkTheme = uiState.isDarkTheme) {
    val ideColors = LocalIdeColors.current
    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
          navigationIcon = {
            IconButton(
              onClick = { showWorkspaceSheet = true },
              modifier = Modifier.testTag("open_workspace_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = stringResource(R.string.action_files),
              )
            }
          },
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Code,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .padding(6.dp)
                    .size(18.dp),
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.titleMedium,
                  maxLines = 1,
                )
                Text(
                  text = uiState.activeFile?.name ?: "No file open",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          },
          actions = {
            IconButton(
              onClick = { viewModel.undo() },
              enabled = uiState.canUndo,
              modifier = Modifier.testTag("undo_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = stringResource(R.string.action_undo),
              )
            }
            IconButton(
              onClick = { viewModel.redo() },
              enabled = uiState.canRedo,
              modifier = Modifier.testTag("redo_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = stringResource(R.string.action_redo),
              )
            }
            IconButton(
              onClick = { viewModel.saveWithAutoOrganize() },
              modifier = Modifier.testTag("save_organize_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Save,
                contentDescription = "Save and organize imports",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = { showRulesSheet = true },
              modifier = Modifier.testTag("open_rules_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.action_rules),
              )
            }
          },
        )
      },
    ) { innerPadding ->
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .imePadding(),
      ) {
        val isExpandedScreen = maxWidth >= 840.dp

        if (isExpandedScreen) {
          // Adaptive Side-by-Side Canonical Layout (Editor + Supporting Problems Pane)
          Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(0.60f).fillMaxHeight()) {
              FileTabStrip(
                files = uiState.files,
                activeFileId = uiState.activeFile?.id,
                fileScores = uiState.fileScores,
                onSelectFile = viewModel::selectFile,
                onNewFileClick = { showNewFileDialog = true },
              )
              LiveLintStatusStrip(
                analysis = uiState.analysis,
                onOpenProblems = { problemsFilter = DiagnosticFilter.ALL },
                onOrganizeImports = viewModel::organizeImports,
                onFixAllSafe = viewModel::fixAllSafeIssues,
              )
              CodeEditorCanvas(
                editorValue = uiState.editorValue,
                language = uiState.language,
                diagnostics = uiState.analysis.diagnostics,
                highlightedLine = uiState.highlightedLine,
                onValueChange = viewModel::onEditorValueChange,
                onLineDiagnosticTap = { line -> viewModel.focusLine(line) },
                modifier = Modifier.weight(1f),
              )
              DeveloperSymbolToolbar(
                language = uiState.language,
                onInsertSnippet = viewModel::insertSnippet,
              )
            }

            Box(
              modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            )

            ProblemsAndRefactorPanel(
              analysis = uiState.analysis,
              initialFilter = problemsFilter,
              onSelectDiagnostic = { viewModel.focusLine(it.line) },
              onApplyQuickFix = viewModel::applyQuickFix,
              onOrganizeImports = viewModel::organizeImports,
              onFixAllSafe = viewModel::fixAllSafeIssues,
              modifier = Modifier.weight(0.40f).fillMaxHeight(),
            )
          }
        } else {
          // Handheld Mobile Layout: Editor + Bottom Problems Dock
          Column(modifier = Modifier.fillMaxSize()) {
            FileTabStrip(
              files = uiState.files,
              activeFileId = uiState.activeFile?.id,
              fileScores = uiState.fileScores,
              onSelectFile = viewModel::selectFile,
              onNewFileClick = { showNewFileDialog = true },
            )
            LiveLintStatusStrip(
              analysis = uiState.analysis,
              onOpenProblems = {
                problemsFilter = DiagnosticFilter.ALL
                showProblemsSheet = true
              },
              onOrganizeImports = viewModel::organizeImports,
              onFixAllSafe = viewModel::fixAllSafeIssues,
            )
            CodeEditorCanvas(
              editorValue = uiState.editorValue,
              language = uiState.language,
              diagnostics = uiState.analysis.diagnostics,
              highlightedLine = uiState.highlightedLine,
              onValueChange = viewModel::onEditorValueChange,
              onLineDiagnosticTap = { line ->
                viewModel.focusLine(line)
                problemsFilter = DiagnosticFilter.ALL
                showProblemsSheet = true
              },
              modifier = Modifier.weight(1f),
            )
            DeveloperSymbolToolbar(
              language = uiState.language,
              onInsertSnippet = viewModel::insertSnippet,
            )

            // Bottom Problems & Refactoring Trigger Bar
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              tonalElevation = 4.dp,
              modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clickable {
                  problemsFilter = DiagnosticFilter.ALL
                  showProblemsSheet = true
                }
                .testTag("bottom_problems_bar"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = if (uiState.analysis.errorCount > 0) ideColors.errorCoral
                    else if (uiState.analysis.diagnostics.isNotEmpty()) ideColors.warnAmber
                    else ideColors.cleanGreen,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  val firstIssue = uiState.analysis.diagnostics.firstOrNull()
                  Column {
                    Text(
                      text = if (firstIssue != null) {
                        "${uiState.analysis.diagnostics.size} issues • Ln ${firstIssue.line}: ${firstIssue.title}"
                      } else {
                        stringResource(R.string.label_all_clean)
                      },
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = if (firstIssue?.fix != null) "Tap to inspect diffs & apply quick fixes"
                      else "Tap to open Problems & Refactorings",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                    )
                  }
                }
                Surface(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.clip(RoundedCornerShape(8.dp)),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  ) {
                    Text(
                      text = "Inspect",
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                      imageVector = Icons.Rounded.KeyboardArrowUp,
                      contentDescription = "Open problems panel",
                      tint = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (showProblemsSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showProblemsSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
      ) {
        Box(modifier = Modifier.fillMaxHeight(0.78f)) {
          ProblemsAndRefactorPanel(
            analysis = uiState.analysis,
            initialFilter = problemsFilter,
            onSelectDiagnostic = { diag ->
              viewModel.focusLine(diag.line)
              showProblemsSheet = false
            },
            onApplyQuickFix = { diag -> viewModel.applyQuickFix(diag) },
            onOrganizeImports = { viewModel.organizeImports() },
            onFixAllSafe = { viewModel.fixAllSafeIssues() },
          )
        }
      }
    }

    if (showWorkspaceSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showWorkspaceSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
      ) {
        WorkspaceExplorerSheetContent(
          files = uiState.files,
          activeFileId = uiState.activeFile?.id,
          fileScores = uiState.fileScores,
          onSelectFile = { id ->
            viewModel.selectFile(id)
            showWorkspaceSheet = false
          },
          onCreateNewFile = {
            showWorkspaceSheet = false
            showNewFileDialog = true
          },
          onDeleteFile = viewModel::deleteFile,
          onResetSamples = {
            viewModel.resetSampleWorkspace()
            showWorkspaceSheet = false
          },
        )
      }
    }

    if (showRulesSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showRulesSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
      ) {
        LintRulesSheetContent(
          config = uiState.lintConfig,
          isDarkTheme = uiState.isDarkTheme,
          onToggleTheme = viewModel::toggleTheme,
          onUpdateConfig = viewModel::updateLintConfig,
        )
      }
    }

    if (showNewFileDialog) {
      NewFileDialog(
        onDismiss = { showNewFileDialog = false },
        onCreate = { name, lang ->
          viewModel.createNewFile(name, lang)
          showNewFileDialog = false
        },
      )
    }
  }
}
