package com.example.data

import android.content.Context
import com.example.engine.Language
import java.io.File
import kotlinx.coroutines.flow.Flow

class WorkspaceRepository(
  private val dao: CodeFileDao,
  context: Context? = null,
) {

  val filesFlow: Flow<List<CodeFileEntity>> = dao.observeAllFiles()
  val foldersFlow: Flow<List<WorkspaceFolderEntity>> = dao.observeAllFolders()

  val diskSync: WorkspaceDiskSync? = context?.let {
    WorkspaceDiskSync(File(it.filesDir, "workspace"))
  }

  suspend fun ensureSeeded() {
    if (dao.countFiles() == 0) {
      dao.insertFolders(StarterSamples.defaultFolders())
      dao.insertAll(StarterSamples.defaultFiles())
    }
    syncRoomToDisk()
  }

  suspend fun syncRoomToDisk() {
    val files = dao.getAllFilesOnce()
    val folders = dao.getAllFoldersOnce()
    diskSync?.syncAllToDisk(files, folders)
  }

  suspend fun syncDiskToRoom() {
    val sync = diskSync ?: return
    val existing = dao.getAllFilesOnce()
    val (diskFolders, diskFiles) = sync.readDiskSnapshot(existing)
    if (diskFiles.isEmpty()) return
    dao.deleteAll()
    dao.deleteAllFolders()
    dao.insertFolders(diskFolders)
    dao.insertAll(diskFiles)
  }

  suspend fun saveFile(file: CodeFileEntity) {
    dao.upsertFile(file.copy(updatedAt = System.currentTimeMillis()))
    syncRoomToDisk()
  }

  suspend fun createFile(
    rawName: String,
    language: Language,
    folderPath: String = "",
    initialContent: String? = null,
  ): Long {
    val cleanFolder = diskSync?.normalizeFolderPath(folderPath) ?: folderPath.trim('/')
    val sanitized = rawName.trim().ifBlank { "Snippet" }.substringAfterLast('/')
    val finalName = if (sanitized.contains('.')) sanitized else "$sanitized.${language.extension}"

    // Ensure parent folder path exists in folder table
    if (cleanFolder.isNotEmpty()) {
      ensureFolderHierarchy(cleanFolder)
    }

    val existing = dao.getAllFilesOnce().firstOrNull {
      it.folderPath == cleanFolder && it.name.equals(finalName, ignoreCase = true)
    }
    val entity = CodeFileEntity(
      id = existing?.id ?: 0L,
      name = finalName,
      folderPath = cleanFolder,
      languageName = language.name,
      content = initialContent ?: StarterSamples.templateFor(finalName, language),
      updatedAt = System.currentTimeMillis(),
    )
    val id = dao.upsertFile(entity)
    syncRoomToDisk()
    return id
  }

  suspend fun renameOrMoveFile(file: CodeFileEntity, newRawName: String, newFolderPath: String) {
    val cleanFolder = diskSync?.normalizeFolderPath(newFolderPath) ?: newFolderPath.trim('/')
    val cleanName = newRawName.trim().ifBlank { file.name }.substringAfterLast('/')
    val newLang = Language.fromFileName(cleanName)
    if (cleanFolder.isNotEmpty()) {
      ensureFolderHierarchy(cleanFolder)
    }
    dao.upsertFile(
      file.copy(
        name = cleanName,
        folderPath = cleanFolder,
        languageName = newLang.name,
        updatedAt = System.currentTimeMillis(),
      )
    )
    syncRoomToDisk()
  }

  suspend fun deleteFile(id: Long) {
    dao.deleteFileById(id)
    syncRoomToDisk()
  }

  suspend fun createFolder(rawPath: String) {
    val clean = diskSync?.normalizeFolderPath(rawPath) ?: rawPath.trim('/')
    if (clean.isEmpty()) return
    ensureFolderHierarchy(clean)
    syncRoomToDisk()
  }

  suspend fun renameFolder(oldPath: String, newRawPath: String) {
    val cleanOld = diskSync?.normalizeFolderPath(oldPath) ?: oldPath.trim('/')
    val cleanNew = diskSync?.normalizeFolderPath(newRawPath) ?: newRawPath.trim('/')
    if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) return

    val allFolders = dao.getAllFoldersOnce()
    val allFiles = dao.getAllFilesOnce()

    allFolders.forEach { folder ->
      if (folder.path == cleanOld || folder.path.startsWith("$cleanOld/")) {
        val suffix = folder.path.removePrefix(cleanOld)
        val updatedPath = cleanNew + suffix
        dao.upsertFolder(WorkspaceFolderEntity(path = updatedPath, createdAt = folder.createdAt))
      }
    }
    dao.deleteFolderTree(cleanOld, "$cleanOld/%")

    allFiles.forEach { file ->
      if (file.folderPath == cleanOld || file.folderPath.startsWith("$cleanOld/")) {
        val suffix = file.folderPath.removePrefix(cleanOld)
        val updatedFolder = cleanNew + suffix
        dao.upsertFile(file.copy(folderPath = updatedFolder, updatedAt = System.currentTimeMillis()))
      }
    }
    ensureFolderHierarchy(cleanNew)
    syncRoomToDisk()
  }

  suspend fun deleteFolder(folderPath: String) {
    val clean = diskSync?.normalizeFolderPath(folderPath) ?: folderPath.trim('/')
    if (clean.isEmpty()) return
    dao.deleteFilesInFolderTree(clean, "$clean/%")
    dao.deleteFolderTree(clean, "$clean/%")
    syncRoomToDisk()
  }

  suspend fun resetSamples() {
    dao.deleteAll()
    dao.deleteAllFolders()
    dao.insertFolders(StarterSamples.defaultFolders())
    dao.insertAll(StarterSamples.defaultFiles())
    syncRoomToDisk()
  }

  private suspend fun ensureFolderHierarchy(cleanFolder: String) {
    val parts = cleanFolder.split('/').filter { it.isNotBlank() }
    var acc = ""
    for (part in parts) {
      acc = if (acc.isEmpty()) part else "$acc/$part"
      dao.upsertFolder(WorkspaceFolderEntity(path = acc))
    }
  }
}
