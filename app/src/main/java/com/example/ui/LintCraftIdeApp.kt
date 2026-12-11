package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.ExtensionRegistry
import com.example.ui.components.AiAssistantPane
import com.example.ui.components.CodeEditorCanvas
import com.example.ui.components.CodePreviewPane
import com.example.ui.components.DeveloperSymbolToolbar
import com.example.ui.components.DiagnosticFilter
import com.example.ui.components.ExtensionsSheetContent
import com.example.ui.components.FileManagerSheetContent
import com.example.ui.components.FileTabStrip
import com.example.ui.components.HostAndLinuxPane
import com.example.ui.components.LintRulesSheetContent
import com.example.ui.components.LiveLintStatusStrip
import com.example.ui.components.NewFileDialog
import com.example.ui.components.ProblemsAndRefactorPanel
import com.example.ui.components.TerminalPane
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
  var showExtensionsSheet by remember { mutableStateOf(false) }
  var showNewFileDialog by remember { mutableStateOf(false) }
  var newFileDefaultFolder by remember { mutableStateOf("") }

  LaunchedEffect(Unit) {
    viewModel.events.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val anyModalOpen = showProblemsSheet || showWorkspaceSheet || showRulesSheet || showExtensionsSheet || showNewFileDialog
  BackHandler(enabled = anyModalOpen) {
    showProblemsSheet = false
    showWorkspaceSheet = false
    showRulesSheet = false
    showExtensionsSheet = false
    showNewFileDialog = false
  }

  BackHandler(enabled = !anyModalOpen && uiState.viewMode != IdeViewMode.EDITOR) {
    viewModel.switchViewMode(IdeViewMode.EDITOR)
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
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
              )
              Text(
                text = uiState.activeFile?.fullPath ?: "No file open",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          actions = {
            IconButton(
              onClick = { viewModel.undo() },
              enabled = uiState.canUndo,
              modifier = Modifier.testTag("undo_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.action_undo))
            }
            IconButton(
              onClick = { viewModel.redo() },
              enabled = uiState.canRedo,
              modifier = Modifier.testTag("redo_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.action_redo))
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
              onClick = { showExtensionsSheet = true },
              modifier = Modifier.testTag("open_extensions_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Extension,
                contentDescription = "Extensions",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = { showRulesSheet = true },
              modifier = Modifier.testTag("open_rules_button"),
            ) {
              Icon(Icons.Rounded.Tune, contentDescription = stringResource(R.string.action_rules))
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
          Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
              FileTabStrip(
                files = uiState.files,
                activeFileId = uiState.activeFile?.id,
                fileScores = uiState.fileScores,
                onSelectFile = viewModel::selectFile,
                onNewFileClick = {
                  newFileDefaultFolder = uiState.activeFile?.folderPath ?: ""
                  showNewFileDialog = true
                },
              )
              IdeModeSwitcherBar(
                activeMode = uiState.viewMode,
                isHostRunning = uiState.hostState.isRunning,
                onSelectMode = viewModel::switchViewMode,
              )
              WorkspaceModeBody(
                uiState = uiState,
                viewModel = viewModel,
                isExpandedScreen = true,
                onOpenProblems = { problemsFilter = DiagnosticFilter.ALL },
                onLineDiagnosticTap = { line -> viewModel.focusLine(line) },
                modifier = Modifier.weight(1f),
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
              onSelectDiagnostic = { viewModel.jumpToLineInEditor(it.line) },
              onApplyQuickFix = viewModel::applyQuickFix,
              onOrganizeImports = viewModel::organizeImports,
              onFixAllSafe = viewModel::fixAllSafeIssues,
              modifier = Modifier.weight(0.38f).fillMaxHeight(),
            )
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            FileTabStrip(
              files = uiState.files,
              activeFileId = uiState.activeFile?.id,
              fileScores = uiState.fileScores,
              onSelectFile = viewModel::selectFile,
              onNewFileClick = {
                newFileDefaultFolder = uiState.activeFile?.folderPath ?: ""
                showNewFileDialog = true
              },
            )
            IdeModeSwitcherBar(
              activeMode = uiState.viewMode,
              isHostRunning = uiState.hostState.isRunning,
              onSelectMode = viewModel::switchViewMode,
            )
            WorkspaceModeBody(
              uiState = uiState,
              viewModel = viewModel,
              isExpandedScreen = false,
              onOpenProblems = {
                problemsFilter = DiagnosticFilter.ALL
                showProblemsSheet = true
              },
              onLineDiagnosticTap = { line ->
                viewModel.focusLine(line)
                problemsFilter = DiagnosticFilter.ALL
                showProblemsSheet = true
              },
              modifier = Modifier.weight(1f),
            )

            if (uiState.viewMode == IdeViewMode.EDITOR || uiState.viewMode == IdeViewMode.PREVIEW) {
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
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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
              viewModel.jumpToLineInEditor(diag.line)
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
        Box(modifier = Modifier.fillMaxHeight(0.84f)) {
          FileManagerSheetContent(
            files = uiState.files,
            folders = uiState.folders,
            activeFileId = uiState.activeFile?.id,
            fileScores = uiState.fileScores,
            onSelectFile = { id ->
              viewModel.selectFile(id)
              showWorkspaceSheet = false
            },
            onCreateNewFile = { folderPath ->
              newFileDefaultFolder = folderPath
              showWorkspaceSheet = false
              showNewFileDialog = true
            },
            onCreateFolder = viewModel::createFolder,
            onRenameOrMoveFile = viewModel::renameOrMoveFile,
            onRenameFolder = viewModel::renameFolder,
            onDeleteFile = viewModel::deleteFile,
            onDeleteFolder = viewModel::deleteFolder,
            onResetSamples = {
              viewModel.resetSampleWorkspace()
              showWorkspaceSheet = false
            },
          )
        }
      }
    }

    if (showExtensionsSheet) {
      val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
      ModalBottomSheet(
        onDismissRequest = { showExtensionsSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
      ) {
        Box(modifier = Modifier.fillMaxHeight(0.86f)) {
          ExtensionsSheetContent(
            enabledExtensionIds = uiState.enabledExtensionIds,
            preferredAiProvider = uiState.preferredAiProvider,
            openAiEndpoint = uiState.openAiEndpoint,
            openAiModel = uiState.openAiModel,
            openAiApiKey = uiState.openAiApiKey,
            onToggleExtension = viewModel::toggleExtension,
            onSaveOpenAiConfig = viewModel::saveOpenAiConfig,
          )
        }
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
        defaultFolderPath = newFileDefaultFolder,
        onDismiss = { showNewFileDialog = false },
        onCreate = { name, lang, folderPath ->
          viewModel.createNewFile(name, lang, folderPath)
          showNewFileDialog = false
        },
      )
    }
  }
}

@Composable
private fun WorkspaceModeBody(
  uiState: IdeUiState,
  viewModel: IdeViewModel,
  isExpandedScreen: Boolean,
  onOpenProblems: () -> Unit,
  onLineDiagnosticTap: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val navPaddingMod = if (!isExpandedScreen &&
    uiState.viewMode in setOf(IdeViewMode.TERMINAL, IdeViewMode.ASSISTANT, IdeViewMode.HOST_LINUX)
  ) {
    modifier.navigationBarsPadding()
  } else {
    modifier
  }

  Column(modifier = navPaddingMod.fillMaxSize()) {
    when (uiState.viewMode) {
      IdeViewMode.EDITOR -> {
        LiveLintStatusStrip(
          analysis = uiState.analysis,
          prettierEnabled = ExtensionRegistry.EXT_PRETTIER in uiState.enabledExtensionIds,
          onOpenProblems = onOpenProblems,
          onOrganizeImports = viewModel::organizeImports,
          onFormatPrettier = viewModel::formatWithPrettier,
          onFixAllSafe = viewModel::fixAllSafeIssues,
        )
        CodeEditorCanvas(
          editorValue = uiState.editorValue,
          language = uiState.language,
          diagnostics = uiState.analysis.diagnostics,
          highlightedLine = uiState.highlightedLine,
          onValueChange = viewModel::onEditorValueChange,
          onLineDiagnosticTap = onLineDiagnosticTap,
          modifier = Modifier.weight(1f),
        )
        DeveloperSymbolToolbar(
          language = uiState.language,
          onInsertSnippet = viewModel::insertSnippet,
        )
      }
      IdeViewMode.PREVIEW -> {
        CodePreviewPane(
          activeFile = uiState.activeFile,
          code = uiState.editorValue.text,
          language = uiState.language,
          workspaceFiles = uiState.files,
          analysis = uiState.analysis,
          isDarkTheme = uiState.isDarkTheme,
          livePreviewEnabled = ExtensionRegistry.EXT_LIVE_PREVIEW in uiState.enabledExtensionIds,
          deviceFramesEnabled = ExtensionRegistry.EXT_DEVICE_FRAMES in uiState.enabledExtensionIds,
          localhostUrl = if (uiState.hostState.isRunning) uiState.hostState.url else null,
          useLocalhostSource = uiState.useLocalhostPreview && uiState.hostState.isRunning,
          onToggleLocalhostSource = viewModel::setUseLocalhostPreview,
          onRunInTerminal = viewModel::runActiveFileInTerminal,
          onJumpToLine = viewModel::jumpToLineInEditor,
          modifier = Modifier.fillMaxSize(),
        )
      }
      IdeViewMode.TERMINAL -> {
        TerminalPane(
          entries = uiState.terminalEntries,
          commandHistory = uiState.commandHistory,
          pendingJsRun = uiState.pendingJsRun,
          onRunCommand = viewModel::executeTerminalCommand,
          onClearTerminal = viewModel::clearTerminal,
          onJsRunCompleted = viewModel::onJsRunCompleted,
          modifier = Modifier.fillMaxSize(),
        )
      }
      IdeViewMode.ASSISTANT -> {
        val providerLabel = if (uiState.preferredAiProvider == "openai" &&
          ExtensionRegistry.EXT_OPENAI in uiState.enabledExtensionIds
        ) "OpenAI (${uiState.openAiModel})" else "Gemini (Firebase AI)"
        AiAssistantPane(
          messages = uiState.aiMessages,
          streamingText = uiState.aiStreamingText,
          isLoading = uiState.aiIsLoading,
          antigravityEnabled = ExtensionRegistry.EXT_ANTIGRAVITY in uiState.enabledExtensionIds,
          mcpEnabled = ExtensionRegistry.EXT_MCP in uiState.enabledExtensionIds,
          activeProviderLabel = providerLabel,
          activeFileName = uiState.activeFile?.name ?: "file",
          mcpCallLogs = uiState.mcpCallLogs,
          onSendPrompt = viewModel::sendAiPrompt,
          onApplyExtractedCode = viewModel::applyAiCodeToEditor,
          onClearChat = viewModel::clearAiChat,
          onRunMcpTool = viewModel::invokeMcpTool,
          modifier = Modifier.fillMaxSize(),
        )
      }
      IdeViewMode.HOST_LINUX -> {
        HostAndLinuxPane(
          hostState = uiState.hostState,
          linuxInfo = uiState.linuxInfo,
          linuxQuickOutput = uiState.linuxQuickOutput,
          onToggleServer = viewModel::toggleLocalhostServer,
          onSelectPort = viewModel::selectLocalhostPort,
          onOpenLocalhostInPreview = viewModel::openLocalhostInPreview,
          onClearServerLogs = viewModel::clearLocalhostLogs,
          onRunQuickLinuxCommand = viewModel::runQuickLinuxCommand,
          onOpenFullTerminal = { viewModel.switchViewMode(IdeViewMode.TERMINAL) },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun IdeModeSwitcherBar(
  activeMode: IdeViewMode,
  isHostRunning: Boolean,
  onSelectMode: (IdeViewMode) -> Unit,
) {
  val items: List<Triple<IdeViewMode, String, ImageVector>> = listOf(
    Triple(IdeViewMode.EDITOR, "Code", Icons.Rounded.Code),
    Triple(IdeViewMode.PREVIEW, "Preview", Icons.Rounded.Visibility),
    Triple(IdeViewMode.TERMINAL, "Terminal", Icons.Rounded.Terminal),
    Triple(IdeViewMode.ASSISTANT, "AI + MCP", Icons.Rounded.AutoAwesome),
    Triple(IdeViewMode.HOST_LINUX, if (isHostRunning) "Host • Live" else "Host & Linux", Icons.Rounded.Dns),
  )
  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
      items.forEach { (mode, label, icon) ->
        val selected = mode == activeMode
        Surface(
          color = if (selected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onSelectMode(mode) }
            .testTag("mode_tab_${mode.name.lowercase()}"),
        ) {
          Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = icon,
              contentDescription = label,
              tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              ),
              color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}
