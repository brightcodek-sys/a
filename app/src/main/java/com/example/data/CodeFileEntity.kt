package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "code_files")
data class CodeFileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val languageName: String,
  val content: String,
  val updatedAt: Long = System.currentTimeMillis(),
)
