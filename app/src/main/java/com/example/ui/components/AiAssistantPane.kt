package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.AiChatMessage
import com.example.engine.McpCallLog
import com.example.engine.McpToolRegistry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun AiAssistantPane(
  messages: List<AiChatMessage>,
  streamingText: String?,
  isLoading: Boolean,
  antigravityEnabled: Boolean,
  mcpEnabled: Boolean,
  activeProviderLabel: String,
  activeFileName: String,
  mcpCallLogs: List<McpCallLog>,
  onSendPrompt: (String) -> Unit,
  onApplyExtractedCode: (String) -> Unit,
  onClearChat: () -> Unit,
  onRunMcpTool: (toolName: String, argsJson: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  var showMcpTools by remember { mutableStateOf(false) }
  var promptInput by remember { mutableStateOf("") }
  val listState = rememberLazyListState()

  LaunchedEffect(messages.size, streamingText) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    // Header
    Surface(
      color = MaterialTheme.colorScheme.surface,
      modifier = Modifier
        .fillMaxWidth()
        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = if (antigravityEnabled) "Antigravity AI Assistant" else "AI Coding Assistant",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
            )
            Text(
              text = "$activeProviderLabel • Context: $activeFileName",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (mcpEnabled) {
            FilterChip(
              selected = showMcpTools,
              onClick = { showMcpTools = !showMcpTools },
              label = { Text("MCP (${McpToolRegistry.tools.size})") },
              leadingIcon = {
                Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(15.dp))
              },
              modifier = Modifier.testTag("toggle_mcp_tools_chip"),
            )
          }
          IconButton(onClick = onClearChat) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = "Clear AI chat",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (showMcpTools && mcpEnabled) {
      McpInspectorView(
        mcpCallLogs = mcpCallLogs,
        onRunMcpTool = onRunMcpTool,
        modifier = Modifier.weight(1f),
      )
    } else {
      // Quick Prompt Chips
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        listOf(
          "Fix lint issues" to "Fix all lint and clean code issues in $activeFileName and return the updated code.",
          "Explain file" to "Explain what $activeFileName does and highlight potential bugs.",
          "Refactor clean" to "Refactor $activeFileName into cleaner functions with modern best practices.",
          "Add unit test" to "Write a unit test for $activeFileName.",
          "Run MCP lint" to "Use MCP analyzer_lint on $activeFileName and summarize what to fix.",
        ).forEach { (label, fullPrompt) ->
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
              .clip(RoundedCornerShape(8.dp))
              .clickable(enabled = !isLoading) { onSendPrompt(fullPrompt) },
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Messages
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .testTag("ai_chat_list"),
      ) {
        if (messages.isEmpty() && streamingText == null) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                Text(
                  text = "Ask Antigravity AI about your workspace",
                  style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "Inspects your active file, runs MCP workspace functions, generates clean code for Web, Python, and C++, and lets you apply code straight to the editor.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        items(messages, key = { it.id }) { msg ->
          val bg = when {
            msg.isError -> ideColors.errorCoral.copy(alpha = 0.14f)
            msg.isUser -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.surfaceVariant
          }
          Surface(
            color = bg,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(
                0.5.dp,
                if (msg.isError) ideColors.errorCoral.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp),
              ),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text = if (msg.isUser) "You" else if (msg.isError) "Error" else "Antigravity AI",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (msg.isError) ideColors.errorCoral else MaterialTheme.colorScheme.primary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = msg.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (msg.mcpCalls.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                msg.mcpCalls.forEach { summary ->
                  Surface(
                    color = ideColors.refactorViolet.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                  ) {
                    Text(
                      text = "MCP Executed: $summary",
                      style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = ideColors.refactorViolet,
                      ),
                      modifier = Modifier.padding(8.dp),
                    )
                  }
                }
              }
              if (!msg.extractedCode.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                  onClick = { onApplyExtractedCode(msg.extractedCode) },
                  modifier = Modifier.testTag("apply_ai_code_button"),
                ) {
                  Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Apply Code to $activeFileName")
                }
              }
            }
          }
        }

        if (isLoading || streamingText != null) {
          item {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "Antigravity AI is thinking...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                if (!streamingText.isNullOrBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(text = streamingText, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }
        }
      }

      // Prompt Input
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Box(modifier = Modifier.weight(1f)) {
            if (promptInput.isEmpty()) {
              Text(
                text = "Ask AI to code, refactor, or run MCP tools...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              )
            }
            BasicTextField(
              value = promptInput,
              onValueChange = { promptInput = it },
              maxLines = 4,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
              cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions = KeyboardActions(
                onSend = {
                  if (promptInput.isNotBlank() && !isLoading) {
                    onSendPrompt(promptInput)
                    promptInput = ""
                  }
                }
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_prompt_input"),
            )
          }
          IconButton(
            enabled = promptInput.isNotBlank() && !isLoading,
            onClick = {
              onSendPrompt(promptInput)
              promptInput = ""
            },
            modifier = Modifier.testTag("ai_send_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = "Send prompt to AI",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun McpInspectorView(
  mcpCallLogs: List<McpCallLog>,
  onRunMcpTool: (toolName: String, argsJson: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  var selectedTool by remember { mutableStateOf(McpToolRegistry.tools.first()) }
  var argsDraft by remember(selectedTool) { mutableStateOf(selectedTool.sampleArgsJson) }

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier
      .fillMaxSize()
      .testTag("mcp_inspector_view"),
  ) {
    item {
      Text(
        text = "MCP Functions (Model Context Protocol)",
        style = MaterialTheme.typography.titleSmall,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        McpToolRegistry.tools.forEach { tool ->
          FilterChip(
            selected = selectedTool.name == tool.name,
            onClick = { selectedTool = tool },
            label = { Text(tool.name) },
          )
        }
      }
    }

    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(selectedTool.uri, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          Text(selectedTool.description, style = MaterialTheme.typography.bodyMedium)
          OutlinedTextField(
            value = argsDraft,
            onValueChange = { argsDraft = it },
            label = { Text("JSON Arguments") },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
            modifier = Modifier.fillMaxWidth(),
          )
          Button(
            onClick = { onRunMcpTool(selectedTool.name, argsDraft) },
            modifier = Modifier.testTag("mcp_invoke_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Invoke ${selectedTool.name}")
          }
        }
      }
    }

    if (mcpCallLogs.isNotEmpty()) {
      item {
        Text("Recent MCP Responses", style = MaterialTheme.typography.labelLarge)
      }
      items(mcpCallLogs.reversed(), key = { it.id }) { log ->
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(
              0.5.dp,
              if (log.isError) ideColors.errorCoral else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
              RoundedCornerShape(10.dp),
            ),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text(
              text = "${log.toolName}(${log.argsJson})",
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (log.isError) ideColors.errorCoral else ideColors.cleanGreen,
              ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = log.resultJson,
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
              ),
            )
          }
        }
      }
    }
  }
}
