package com.example.data

import com.example.engine.Language
import java.io.File

class WorkspaceDiskSync(val workspaceRoot: File) {

  init {
    if (!workspaceRoot.exists()) {
      workspaceRoot.mkdirs()
    }
  }

  fun normalizeFolderPath(raw: String): String {
    return raw.trim()
      .replace("\\", "/")
      .split("/")
      .filter { it.isNotBlank() && it != "." && it != ".." }
      .joinToString("/")
  }

  fun syncAllToDisk(files: List<CodeFileEntity>, folders: List<WorkspaceFolderEntity>) {
    if (!workspaceRoot.exists()) workspaceRoot.mkdirs()

    val expectedDirs = mutableSetOf<String>()
    folders.forEach { folder ->
      val clean = normalizeFolderPath(folder.path)
      if (clean.isNotEmpty()) expectedDirs += clean
    }
    files.forEach { file ->
      val clean = normalizeFolderPath(file.folderPath)
      if (clean.isNotEmpty()) expectedDirs += clean
    }

    expectedDirs.forEach { rel ->
      File(workspaceRoot, rel).mkdirs()
    }

    val expectedFilePaths = files.map { file ->
      val folder = normalizeFolderPath(file.folderPath)
      if (folder.isBlank()) file.name else "$folder/${file.name}"
    }.toSet()

    // Write/update current files
    files.forEach { file ->
      val folder = normalizeFolderPath(file.folderPath)
      val target = if (folder.isBlank()) File(workspaceRoot, file.name) else File(File(workspaceRoot, folder), file.name)
      target.parentFile?.mkdirs()
      if (!target.exists() || target.readText() != file.content) {
        target.writeText(file.content)
      }
    }

    // Remove stale files/dirs that no longer exist in Room
    workspaceRoot.walkBottomUp().forEach { entry ->
      if (entry == workspaceRoot) return@forEach
      val rel = entry.relativeTo(workspaceRoot).invariantSeparatorsPath
      if (entry.isFile && rel !in expectedFilePaths) {
        entry.delete()
      } else if (entry.isDirectory && entry.list()?.isEmpty() == true && rel !in expectedDirs) {
        entry.delete()
      }
    }
  }

  fun readDiskSnapshot(existingFiles: List<CodeFileEntity>): Pair<List<WorkspaceFolderEntity>, List<CodeFileEntity>> {
    if (!workspaceRoot.exists()) workspaceRoot.mkdirs()
    val byPath = existingFiles.associateBy { it.fullPath }
    val folders = mutableListOf<WorkspaceFolderEntity>()
    val files = mutableListOf<CodeFileEntity>()

    workspaceRoot.walkTopDown().forEach { entry ->
      if (entry == workspaceRoot) return@forEach
      val rel = entry.relativeTo(workspaceRoot).invariantSeparatorsPath
      if (entry.isDirectory) {
        folders += WorkspaceFolderEntity(path = rel)
      } else if (entry.isFile) {
        val folderPath = rel.substringBeforeLast('/', "")
        val name = rel.substringAfterLast('/')
        val existing = byPath[rel]
        val content = runCatching { entry.readText() }.getOrDefault("")
        val lang = Language.fromFileName(name)
        files += if (existing != null) {
          existing.copy(
            name = name,
            folderPath = folderPath,
            languageName = lang.name,
            content = content,
            updatedAt = entry.lastModified().coerceAtLeast(existing.updatedAt),
          )
        } else {
          CodeFileEntity(
            name = name,
            folderPath = folderPath,
            languageName = lang.name,
            content = content,
            updatedAt = System.currentTimeMillis(),
          )
        }
      }
    }
    return folders to files
  }
}
