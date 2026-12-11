package com.example.data

import com.example.engine.Language
import kotlinx.coroutines.flow.Flow

class WorkspaceRepository(private val dao: CodeFileDao) {

  val filesFlow: Flow<List<CodeFileEntity>> = dao.observeAllFiles()

  suspend fun ensureSeeded() {
    if (dao.countFiles() == 0) {
      dao.insertAll(StarterSamples.defaultFiles())
    }
  }

  suspend fun saveFile(file: CodeFileEntity) {
    dao.upsertFile(file.copy(updatedAt = System.currentTimeMillis()))
  }

  suspend fun createFile(rawName: String, language: Language): Long {
    val sanitized = rawName.trim().ifBlank { "Snippet" }
    val finalName = if (sanitized.contains('.')) sanitized else "$sanitized.${language.extension}"
    val entity = CodeFileEntity(
      name = finalName,
      languageName = language.name,
      content = StarterSamples.templateFor(finalName, language),
      updatedAt = System.currentTimeMillis(),
    )
    return dao.upsertFile(entity)
  }

  suspend fun deleteFile(id: Long) {
    dao.deleteFileById(id)
  }

  suspend fun resetSamples() {
    dao.deleteAll()
    dao.insertAll(StarterSamples.defaultFiles())
  }
}
