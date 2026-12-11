package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.ExtensionRegistry
import com.example.engine.LintConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lintPrefsDataStore by preferencesDataStore(name = "lintcraft_prefs")

data class IdePreferences(
  val lintConfig: LintConfig = LintConfig(),
  val enabledExtensionIds: Set<String> = ExtensionRegistry.defaultEnabledIds,
  val preferredAiProvider: String = "gemini",
  val openAiEndpoint: String = "https://api.openai.com/v1/chat/completions",
  val openAiModel: String = "gpt-4o-mini",
  val openAiApiKey: String = "",
)

class LintPreferencesRepository(private val context: Context) {

  private object Keys {
    val CHECK_UNUSED_IMPORTS = booleanPreferencesKey("check_unused_imports")
    val CHECK_IMPORT_ORDER = booleanPreferencesKey("check_import_order")
    val CHECK_MUTABILITY = booleanPreferencesKey("check_mutability")
    val CHECK_DEBUG_LOGS = booleanPreferencesKey("check_debug_logs")
    val CHECK_MAGIC_NUMBERS = booleanPreferencesKey("check_magic_numbers")
    val CHECK_DEEP_NESTING = booleanPreferencesKey("check_deep_nesting")
    val CHECK_REDUNDANT_LOGIC = booleanPreferencesKey("check_redundant_logic")
    val CHECK_EMPTY_CATCH = booleanPreferencesKey("check_empty_catch")
    val CHECK_LINE_LENGTH = booleanPreferencesKey("check_line_length")
    val MAX_LINE_LENGTH = intPreferencesKey("max_line_length")
    val AUTO_ORGANIZE_ON_SAVE = booleanPreferencesKey("auto_organize_on_save")
    val ENABLED_EXTENSIONS = stringSetPreferencesKey("enabled_extensions")
    val PREFERRED_AI_PROVIDER = stringPreferencesKey("preferred_ai_provider")
    val OPENAI_ENDPOINT = stringPreferencesKey("openai_endpoint")
    val OPENAI_MODEL = stringPreferencesKey("openai_model")
    val OPENAI_API_KEY = stringPreferencesKey("openai_api_key")
  }

  val prefsFlow: Flow<IdePreferences> = context.lintPrefsDataStore.data.map { prefs ->
    IdePreferences(
      lintConfig = LintConfig(
        checkUnusedImports = prefs[Keys.CHECK_UNUSED_IMPORTS] ?: true,
        checkImportOrder = prefs[Keys.CHECK_IMPORT_ORDER] ?: true,
        checkMutability = prefs[Keys.CHECK_MUTABILITY] ?: true,
        checkDebugLogs = prefs[Keys.CHECK_DEBUG_LOGS] ?: true,
        checkMagicNumbers = prefs[Keys.CHECK_MAGIC_NUMBERS] ?: true,
        checkDeepNesting = prefs[Keys.CHECK_DEEP_NESTING] ?: true,
        checkRedundantLogic = prefs[Keys.CHECK_REDUNDANT_LOGIC] ?: true,
        checkEmptyCatch = prefs[Keys.CHECK_EMPTY_CATCH] ?: true,
        checkLineLength = prefs[Keys.CHECK_LINE_LENGTH] ?: true,
        maxLineLength = prefs[Keys.MAX_LINE_LENGTH] ?: 90,
        autoOrganizeOnSave = prefs[Keys.AUTO_ORGANIZE_ON_SAVE] ?: true,
      ),
      enabledExtensionIds = prefs[Keys.ENABLED_EXTENSIONS] ?: ExtensionRegistry.defaultEnabledIds,
      preferredAiProvider = prefs[Keys.PREFERRED_AI_PROVIDER] ?: "gemini",
      openAiEndpoint = prefs[Keys.OPENAI_ENDPOINT] ?: "https://api.openai.com/v1/chat/completions",
      openAiModel = prefs[Keys.OPENAI_MODEL] ?: "gpt-4o-mini",
      openAiApiKey = prefs[Keys.OPENAI_API_KEY] ?: "",
    )
  }

  suspend fun updateConfig(transform: (LintConfig) -> LintConfig) {
    context.lintPrefsDataStore.edit { prefs ->
      val current = LintConfig(
        checkUnusedImports = prefs[Keys.CHECK_UNUSED_IMPORTS] ?: true,
        checkImportOrder = prefs[Keys.CHECK_IMPORT_ORDER] ?: true,
        checkMutability = prefs[Keys.CHECK_MUTABILITY] ?: true,
        checkDebugLogs = prefs[Keys.CHECK_DEBUG_LOGS] ?: true,
        checkMagicNumbers = prefs[Keys.CHECK_MAGIC_NUMBERS] ?: true,
        checkDeepNesting = prefs[Keys.CHECK_DEEP_NESTING] ?: true,
        checkRedundantLogic = prefs[Keys.CHECK_REDUNDANT_LOGIC] ?: true,
        checkEmptyCatch = prefs[Keys.CHECK_EMPTY_CATCH] ?: true,
        checkLineLength = prefs[Keys.CHECK_LINE_LENGTH] ?: true,
        maxLineLength = prefs[Keys.MAX_LINE_LENGTH] ?: 90,
        autoOrganizeOnSave = prefs[Keys.AUTO_ORGANIZE_ON_SAVE] ?: true,
      )
      val next = transform(current)
      prefs[Keys.CHECK_UNUSED_IMPORTS] = next.checkUnusedImports
      prefs[Keys.CHECK_IMPORT_ORDER] = next.checkImportOrder
      prefs[Keys.CHECK_MUTABILITY] = next.checkMutability
      prefs[Keys.CHECK_DEBUG_LOGS] = next.checkDebugLogs
      prefs[Keys.CHECK_MAGIC_NUMBERS] = next.checkMagicNumbers
      prefs[Keys.CHECK_DEEP_NESTING] = next.checkDeepNesting
      prefs[Keys.CHECK_REDUNDANT_LOGIC] = next.checkRedundantLogic
      prefs[Keys.CHECK_EMPTY_CATCH] = next.checkEmptyCatch
      prefs[Keys.CHECK_LINE_LENGTH] = next.checkLineLength
      prefs[Keys.MAX_LINE_LENGTH] = next.maxLineLength
      prefs[Keys.AUTO_ORGANIZE_ON_SAVE] = next.autoOrganizeOnSave
    }
  }

  suspend fun setExtensionEnabled(extensionId: String, enabled: Boolean) {
    context.lintPrefsDataStore.edit { prefs ->
      val current = prefs[Keys.ENABLED_EXTENSIONS] ?: ExtensionRegistry.defaultEnabledIds
      prefs[Keys.ENABLED_EXTENSIONS] = if (enabled) current + extensionId else current - extensionId
    }
  }

  suspend fun updateOpenAiConfig(
    provider: String,
    endpoint: String,
    model: String,
    apiKey: String,
  ) {
    context.lintPrefsDataStore.edit { prefs ->
      prefs[Keys.PREFERRED_AI_PROVIDER] = provider
      prefs[Keys.OPENAI_ENDPOINT] = endpoint
      prefs[Keys.OPENAI_MODEL] = model
      prefs[Keys.OPENAI_API_KEY] = apiKey
    }
  }
}
