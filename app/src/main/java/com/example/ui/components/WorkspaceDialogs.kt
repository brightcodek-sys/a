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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewFileDialog(
  defaultFolderPath: String = "",
  onDismiss: () -> Unit,
  onCreate: (name: String, language: Language, folderPath: String) -> Unit,
) {
  var fileName by remember { mutableStateOf("Widget") }
  var folderPath by remember { mutableStateOf(defaultFolderPath) }
  var selectedLanguage by remember { mutableStateOf(Language.VUE) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Source File", style = MaterialTheme.typography.titleMedium) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        OutlinedTextField(
          value = folderPath,
          onValueChange = { folderPath = it },
          label = { Text("Folder (optional, e.g. src/utils)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Language", style = MaterialTheme.typography.labelMedium)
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
        onClick = { onCreate(fileName, selectedLanguage, folderPath) },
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
fun NewFolderDialog(
  parentPath: String,
  onDismiss: () -> Unit,
  onCreate: (folderName: String) -> Unit,
) {
  var folderName by remember { mutableStateOf("components") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Folder", style = MaterialTheme.typography.titleMedium) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = if (parentPath.isBlank()) "Inside workspace root" else "Inside /$parentPath",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = folderName,
          onValueChange = { folderName = it },
          label = { Text("Folder name") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("new_folder_name_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (folderName.isNotBlank()) onCreate(folderName.trim()) },
        modifier = Modifier.testTag("confirm_create_folder_button"),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenameMoveFileDialog(
  file: CodeFileEntity,
  availableFolders: List<String>,
  onDismiss: () -> Unit,
  onSave: (newName: String, newFolder: String) -> Unit,
) {
  var newName by remember { mutableStateOf(file.name) }
  var newFolder by remember { mutableStateOf(file.folderPath) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Modify File", style = MaterialTheme.typography.titleMedium) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text("File name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = newFolder,
          onValueChange = { newFolder = it },
          label = { Text("Folder path (empty = root)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (availableFolders.size > 1) {
          Text("Quick folders", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            availableFolders.forEach { folder ->
              FilterChip(
                selected = newFolder == folder,
                onClick = { newFolder = folder },
                label = { Text(if (folder.isBlank()) "root" else folder) },
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onSave(newName, newFolder) }) { Text("Save") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun RenameFolderDialog(
  oldPath: String,
  onDismiss: () -> Unit,
  onRename: (newPath: String) -> Unit,
) {
  var newPath by remember { mutableStateOf(oldPath) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Rename or Move Folder", style = MaterialTheme.typography.titleMedium) },
    text = {
      OutlinedTextField(
        value = newPath,
        onValueChange = { newPath = it },
        label = { Text("Folder path") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(onClick = { if (newPath.isNotBlank()) onRename(newPath.trim()) }) { Text("Save") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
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
