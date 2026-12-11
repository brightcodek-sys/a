package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.engine.ExtensionCategory
import com.example.engine.ExtensionRegistry
import com.example.engine.IdeExtension
import com.example.ui.theme.LocalIdeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtensionsSheetContent(
  enabledExtensionIds: Set<String>,
  preferredAiProvider: String,
  openAiEndpoint: String,
  openAiModel: String,
  openAiApiKey: String,
  onToggleExtension: (id: String, enabled: Boolean) -> Unit,
  onSaveOpenAiConfig: (provider: String, endpoint: String, model: String, apiKey: String) -> Unit,
) {
  val ideColors = LocalIdeColors.current
  var query by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<ExtensionCategory?>(null) }

  var endpointDraft by remember(openAiEndpoint) { mutableStateOf(openAiEndpoint) }
  var modelDraft by remember(openAiModel) { mutableStateOf(openAiModel) }
  var apiKeyDraft by remember(openAiApiKey) { mutableStateOf(openAiApiKey) }
  var providerDraft by remember(preferredAiProvider) { mutableStateOf(preferredAiProvider) }

  val filtered = remember(query, selectedCategory) {
    ExtensionRegistry.builtInExtensions.filter { ext ->
      val catOk = selectedCategory == null || ext.category == selectedCategory
      val qOk = query.isBlank() ||
        ext.name.contains(query, ignoreCase = true) ||
        ext.description.contains(query, ignoreCase = true)
      catOk && qOk
    }
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Rounded.Extension,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Spacer(modifier = Modifier.width(8.dp))
      Column {
        Text(
          text = "Extensions Marketplace",
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = "${enabledExtensionIds.size} of ${ExtensionRegistry.builtInExtensions.size} built-in extensions active",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    OutlinedTextField(
      value = query,
      onValueChange = { query = it },
      placeholder = { Text("Search extensions (Prettier, Python, Antigravity, MCP...)") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("extensions_search_input"),
    )

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
    ) {
      FilterChip(
        selected = selectedCategory == null,
        onClick = { selectedCategory = null },
        label = { Text("All (${ExtensionRegistry.builtInExtensions.size})") },
      )
      ExtensionCategory.entries.forEach { category ->
        FilterChip(
          selected = selectedCategory == category,
          onClick = { selectedCategory = category },
          label = { Text(category.label) },
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyColumn(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 24.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      items(filtered, key = { it.id }) { ext ->
        val enabled = ext.id in enabledExtensionIds
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(
              width = if (enabled) 1.dp else 0.5.dp,
              color = if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
              else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
              shape = RoundedCornerShape(14.dp),
            )
            .testTag("extension_card_${ext.id}"),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  imageVector = extensionIcon(ext),
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier
                    .padding(8.dp)
                    .size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = ext.name,
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "v${ext.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(
                  text = "${ext.publisher} • ${ext.category.label}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = enabled,
                onCheckedChange = { onToggleExtension(ext.id, it) },
                modifier = Modifier.testTag("extension_toggle_${ext.id}"),
              )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = ext.description,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ext.capabilities.forEach { cap ->
                Surface(
                  color = ideColors.cleanGreen.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = cap,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = ideColors.cleanGreen,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }

            // Optional user-configured OpenAI-compatible provider controls
            if (ext.id == ExtensionRegistry.EXT_OPENAI && enabled) {
              Spacer(modifier = Modifier.height(12.dp))
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
              ) {
                Column(
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(12.dp),
                ) {
                  Text(
                    text = "Assistant Backend Provider",
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                      selected = providerDraft == "gemini",
                      onClick = { providerDraft = "gemini" },
                      label = { Text("Gemini (Built-in)") },
                    )
                    FilterChip(
                      selected = providerDraft == "openai",
                      onClick = { providerDraft = "openai" },
                      label = { Text("OpenAI Compatible") },
                    )
                  }
                  if (providerDraft == "openai") {
                    OutlinedTextField(
                      value = endpointDraft,
                      onValueChange = { endpointDraft = it },
                      label = { Text("Endpoint URL") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                      value = modelDraft,
                      onValueChange = { modelDraft = it },
                      label = { Text("Model ID") },
                      singleLine = true,
                      modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                      value = apiKeyDraft,
                      onValueChange = { apiKeyDraft = it },
                      label = { Text("Your API Key (optional)") },
                      singleLine = true,
                      visualTransformation = PasswordVisualTransformation(),
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  Button(
                    onClick = {
                      onSaveOpenAiConfig(providerDraft, endpointDraft, modelDraft, apiKeyDraft)
                    },
                    modifier = Modifier.align(Alignment.End),
                  ) {
                    Text("Save Provider")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun extensionIcon(ext: IdeExtension): ImageVector = when (ext.id) {
  ExtensionRegistry.EXT_LIVE_PREVIEW -> Icons.Rounded.Visibility
  ExtensionRegistry.EXT_DEVICE_FRAMES -> Icons.Rounded.Devices
  ExtensionRegistry.EXT_PRETTIER -> Icons.AutoMirrored.Rounded.FormatAlignLeft
  ExtensionRegistry.EXT_PYTHON, ExtensionRegistry.EXT_CPP -> Icons.Rounded.Code
  ExtensionRegistry.EXT_ANTIGRAVITY, ExtensionRegistry.EXT_OPENAI -> Icons.Rounded.AutoAwesome
  ExtensionRegistry.EXT_MCP -> Icons.Rounded.Hub
  ExtensionRegistry.EXT_LOCALHOST -> Icons.Rounded.Dns
  else -> Icons.Rounded.Terminal
}
