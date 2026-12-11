package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CodeFileEntity
import com.example.engine.Language
import com.example.engine.LintConfig
import com.example.ui.theme.LocalIdeColors

@Composable
fun WorkspaceExplorerSheetContent(
  files: List<CodeFileEntity>,
  activeFileId: Long?,
  fileScores: Map<Long, Int>,
  onSelectFile: (Long) -> Unit,
  onCreateNewFile: () -> Unit,
  onDeleteFile: (Long) -> Unit,
  onResetSamples: () -> Unit,
) {
  val ideColors = LocalIdeColors.current
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    // Hero banner artwork
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(128.dp)
        .clip(RoundedCornerShape(16.dp))
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_ide_banner_1796937520200),
        contentDescription = stringResource(R.string.desc_ide_banner),
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier = Modifier
          .matchParentSize()
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, Color(0xCC0D1117))
            )
          )
      )
      Column(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(14.dp),
      ) {
        Text(
          text = "Workspace Explorer",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
        )
        val avgScore = if (fileScores.isEmpty()) 100 else fileScores.values.average().toInt()
        Text(
          text = "${files.size} files • Average clean score $avgScore%",
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFD0D7DE),
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Button(
        onClick = onCreateNewFile,
        modifier = Modifier
          .weight(1f)
          .testTag("workspace_new_file_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("New File")
      }
      OutlinedButton(
        onClick = onResetSamples,
        modifier = Modifier.testTag("workspace_reset_samples_button"),
      ) {
        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Reset Samples")
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    LazyColumn(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(files, key = { it.id }) { file ->
        val isActive = file.id == activeFileId
        val lang = Language.fromFileName(file.name)
        val score = fileScores[file.id] ?: 100
        val lineCount = file.content.lines().size
        val scoreColor = when {
          score >= 85 -> ideColors.cleanGreen
          score >= 60 -> ideColors.warnAmber
          else -> ideColors.errorCoral
        }
        Surface(
          color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
          else MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(
              width = if (isActive) 1.dp else 0.5.dp,
              color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
              shape = RoundedCornerShape(12.dp),
            )
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelectFile(file.id) },
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.background,
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = lang.shortTag,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = file.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${lang.displayName} • $lineCount lines",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              color = scoreColor.copy(alpha = 0.16f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = "$score%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = scoreColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
            if (files.size > 1) {
              IconButton(onClick = { onDeleteFile(file.id) }) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = "Delete ${file.name}",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewFileDialog(
  onDismiss: () -> Unit,
  onCreate: (name: String, language: Language) -> Unit,
) {
  var fileName by remember { mutableStateOf("Widget") }
  var selectedLanguage by remember { mutableStateOf(Language.VUE) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Web File", style = MaterialTheme.typography.titleMedium) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it },
          label = { Text("File name") },
          singleLine = true,
          suffix = {
            if (!fileName.contains('.')) {
              Text(".${selectedLanguage.extension}")
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("new_file_name_input"),
        )
        Text("Web Language", style = MaterialTheme.typography.labelMedium)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Language.entries.forEach { lang ->
            FilterChip(
              selected = selectedLanguage == lang,
              onClick = { selectedLanguage = lang },
              label = { Text(lang.displayName) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(fileName, selectedLanguage) },
        modifier = Modifier.testTag("confirm_create_file_button"),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun LintRulesSheetContent(
  config: LintConfig,
  isDarkTheme: Boolean,
  onToggleTheme: () -> Unit,
  onUpdateConfig: ((LintConfig) -> LintConfig) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = "IDE & Clean Code Rules",
      style = MaterialTheme.typography.headlineSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = "Customize real-time diagnostics, import automation, and editor theme.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(6.dp))

    // Theme Switch Card
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        Icon(
          imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text("Obsidian Dark IDE", style = MaterialTheme.typography.titleSmall)
          Text(
            text = "High-contrast developer syntax theme",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = isDarkTheme,
          onCheckedChange = { onToggleTheme() },
          modifier = Modifier.testTag("theme_toggle_switch"),
        )
      }
    }

    RuleToggleRow(
      title = "Auto-organize imports on save",
      subtitle = "Sort, group, and prune unused imports when saving",
      checked = config.autoOrganizeOnSave,
      onCheckedChange = { v -> onUpdateConfig { it.copy(autoOrganizeOnSave = v) } },
    )
    RuleToggleRow(
      title = "Flag unused & duplicate imports",
      subtitle = "Detect unreferenced symbols and repeated import lines",
      checked = config.checkUnusedImports,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkUnusedImports = v) } },
    )
    RuleToggleRow(
      title = "Enforce import grouping & sorting",
      subtitle = "Suggest organizing imports into clean alphabetical groups",
      checked = config.checkImportOrder,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkImportOrder = v) } },
    )
    RuleToggleRow(
      title = "Prefer const & avoid var",
      subtitle = "Convert legacy var and non-reassigned let to const",
      checked = config.checkMutability,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkMutability = v) } },
    )
    RuleToggleRow(
      title = "Modern JS & clean boolean logic",
      subtitle = "Enforce ===, template literals, and concise returns",
      checked = config.checkRedundantLogic,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkRedundantLogic = v) } },
    )
    RuleToggleRow(
      title = "Flag leftover console logs",
      subtitle = "Highlight console.log, debug, and warn calls",
      checked = config.checkDebugLogs,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkDebugLogs = v) } },
    )
    RuleToggleRow(
      title = "Flag magic numbers",
      subtitle = "Offer quick extraction into named constants",
      checked = config.checkMagicNumbers,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkMagicNumbers = v) } },
    )
    RuleToggleRow(
      title = "Flag deep nesting",
      subtitle = "Recommend guard clauses for deeply nested branches",
      checked = config.checkDeepNesting,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkDeepNesting = v) } },
    )
    RuleToggleRow(
      title = "Flag empty catch / except blocks",
      subtitle = "Prevent silently swallowed runtime exceptions",
      checked = config.checkEmptyCatch,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkEmptyCatch = v) } },
    )
    RuleToggleRow(
      title = "Max line length (${config.maxLineLength} chars)",
      subtitle = "Highlight overly long expressions",
      checked = config.checkLineLength,
      onCheckedChange = { v -> onUpdateConfig { it.copy(checkLineLength = v) } },
    )

    if (config.checkLineLength) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
      ) {
        listOf(80, 90, 100, 120).forEach { limit ->
          FilterChip(
            selected = config.maxLineLength == limit,
            onClick = { onUpdateConfig { it.copy(maxLineLength = limit) } },
            label = { Text("$limit ch") },
          )
        }
      }
    } else {
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun RuleToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(10.dp))
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 6.dp, vertical = 8.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
