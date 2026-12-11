package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CodeFileEntity
import com.example.data.WorkspaceFolderEntity
import com.example.engine.Language
import com.example.ui.theme.LocalIdeColors

@Composable
fun FileManagerSheetContent(
  files: List<CodeFileEntity>,
  folders: List<WorkspaceFolderEntity>,
  activeFileId: Long?,
  fileScores: Map<Long, Int>,
  onSelectFile: (Long) -> Unit,
  onCreateNewFile: (folderPath: String) -> Unit,
  onCreateFolder: (parentPath: String, folderName: String) -> Unit,
  onRenameOrMoveFile: (CodeFileEntity, newName: String, newFolder: String) -> Unit,
  onRenameFolder: (oldPath: String, newPath: String) -> Unit,
  onDeleteFile: (Long) -> Unit,
  onDeleteFolder: (String) -> Unit,
  onResetSamples: () -> Unit,
) {
  val ideColors = LocalIdeColors.current
  var currentFolder by remember { mutableStateOf("") }
  var showNewFolderDialog by remember { mutableStateOf(false) }
  var fileToEdit by remember { mutableStateOf<CodeFileEntity?>(null) }
  var folderToRename by remember { mutableStateOf<String?>(null) }
  var folderToDelete by remember { mutableStateOf<String?>(null) }

  val childFolders = remember(folders, files, currentFolder) {
    val allFolderPaths = (folders.map { it.path } + files.map { it.folderPath })
      .filter { it.isNotBlank() }
      .toSet()
    val prefix = if (currentFolder.isBlank()) "" else "$currentFolder/"
    allFolderPaths
      .filter { path ->
        if (currentFolder.isBlank()) !path.contains('/')
        else path.startsWith(prefix) && !path.removePrefix(prefix).contains('/')
      }
      .sorted()
  }

  val childFiles = remember(files, currentFolder) {
    files.filter { it.folderPath == currentFolder }.sortedBy { it.name.lowercase() }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    // Banner Header
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(112.dp)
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
          .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC0D1117)))),
      )
      Column(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(14.dp),
      ) {
        Text(
          text = "File & Folder Manager",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
        )
        val avgScore = if (fileScores.isEmpty()) 100 else fileScores.values.average().toInt()
        Text(
          text = "${files.size} files • ${folders.size} folders • Avg clean $avgScore%",
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFD0D7DE),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Action Row
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Button(
        onClick = { onCreateNewFile(currentFolder) },
        modifier = Modifier
          .weight(1f)
          .testTag("workspace_new_file_button"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("File", maxLines = 1)
      }
      OutlinedButton(
        onClick = { showNewFolderDialog = true },
        modifier = Modifier
          .weight(1f)
          .testTag("workspace_new_folder_button"),
      ) {
        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Folder", maxLines = 1)
      }
      OutlinedButton(
        onClick = onResetSamples,
        modifier = Modifier.testTag("workspace_reset_samples_button"),
      ) {
        Icon(Icons.Rounded.Restore, contentDescription = "Reset samples", modifier = Modifier.size(18.dp))
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Breadcrumb Path Strip
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(vertical = 4.dp),
    ) {
      if (currentFolder.isNotEmpty()) {
        IconButton(
          onClick = {
            currentFolder = currentFolder.substringBeforeLast('/', "")
          },
          modifier = Modifier.size(36.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Up one folder",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
      BreadcrumbChip(
        label = "workspace",
        selected = currentFolder.isEmpty(),
        onClick = { currentFolder = "" },
      )
      val segments = if (currentFolder.isEmpty()) emptyList() else currentFolder.split('/')
      var running = ""
      segments.forEach { seg ->
        running = if (running.isEmpty()) seg else "$running/$seg"
        val targetPath = running
        Text(" / ", color = MaterialTheme.colorScheme.onSurfaceVariant)
        BreadcrumbChip(
          label = seg,
          selected = targetPath == currentFolder,
          onClick = { currentFolder = targetPath },
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    LazyColumn(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(childFolders, key = { "dir:$it" }) { folderPath ->
        val folderName = folderPath.substringAfterLast('/')
        val nestedFileCount = files.count {
          it.folderPath == folderPath || it.folderPath.startsWith("$folderPath/")
        }
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable { currentFolder = folderPath }
            .testTag("folder_row_$folderName"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Folder,
              contentDescription = "Folder",
              tint = ideColors.warnAmber,
              modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = folderName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "$nestedFileCount files",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = { folderToRename = folderPath }) {
              Icon(
                imageVector = Icons.Rounded.DriveFileRenameOutline,
                contentDescription = "Rename $folderName",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconButton(onClick = { folderToDelete = folderPath }) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete $folderName",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      items(childFiles, key = { "file:${it.id}" }) { file ->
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
          else MaterialTheme.colorScheme.surface,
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = lang.shortTag,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = file.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${lang.displayName} • $lineCount ln",
                style = MaterialTheme.typography.labelMedium,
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
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
              )
            }
            IconButton(onClick = { fileToEdit = file }) {
              Icon(
                imageVector = Icons.Rounded.DriveFileRenameOutline,
                contentDescription = "Rename or move ${file.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

      if (childFolders.isEmpty() && childFiles.isEmpty()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "This folder is empty. Tap + File or + Folder to create items here.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
    }
  }

  if (showNewFolderDialog) {
    NewFolderDialog(
      parentPath = currentFolder,
      onDismiss = { showNewFolderDialog = false },
      onCreate = { name ->
        onCreateFolder(currentFolder, name)
        showNewFolderDialog = false
      },
    )
  }

  fileToEdit?.let { target ->
    RenameMoveFileDialog(
      file = target,
      availableFolders = listOf("") + folders.map { it.path }.distinct().sorted(),
      onDismiss = { fileToEdit = null },
      onSave = { newName, newFolder ->
        onRenameOrMoveFile(target, newName, newFolder)
        fileToEdit = null
      },
    )
  }

  folderToRename?.let { oldPath ->
    RenameFolderDialog(
      oldPath = oldPath,
      onDismiss = { folderToRename = null },
      onRename = { newPath ->
        onRenameFolder(oldPath, newPath)
        if (currentFolder == oldPath) currentFolder = newPath
        folderToRename = null
      },
    )
  }

  folderToDelete?.let { target ->
    AlertDialog(
      onDismissRequest = { folderToDelete = null },
      title = { Text("Delete folder?") },
      text = { Text("Remove '$target' and all files inside it from your workspace?") },
      confirmButton = {
        Button(onClick = {
          onDeleteFolder(target)
          if (currentFolder == target || currentFolder.startsWith("$target/")) {
            currentFolder = target.substringBeforeLast('/', "")
          }
          folderToDelete = null
        }) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { folderToDelete = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun BreadcrumbChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable { onClick() },
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      ),
      color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}
