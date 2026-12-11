package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebView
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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine.TerminalEntry
import com.example.engine.TerminalLineKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import org.json.JSONObject

data class PendingJsRunRequest(
  val id: Long,
  val fileName: String,
  val script: String,
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TerminalPane(
  entries: List<TerminalEntry>,
  commandHistory: List<String>,
  pendingJsRun: PendingJsRunRequest?,
  onRunCommand: (String) -> Unit,
  onClearTerminal: () -> Unit,
  onJsRunCompleted: (runId: Long, lines: List<String>, isError: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  var input by remember { mutableStateOf("") }
  var historyIdx by remember(commandHistory) { mutableStateOf(commandHistory.size) }
  val listState = rememberLazyListState()
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  LaunchedEffect(entries.size) {
    if (entries.isNotEmpty()) {
      listState.animateScrollToItem(entries.lastIndex)
    }
  }

  // Headless WebView evaluation for JS/TS/Vue scripts triggered via `run`
  LaunchedEffect(pendingJsRun?.id, webViewRef) {
    val req = pendingJsRun ?: return@LaunchedEffect
    val wv = webViewRef ?: return@LaunchedEffect
    val cleanScript = req.script
      .replace(Regex("""^\s*import\s+[\s\S]*?;\s*$""", RegexOption.MULTILINE), "")
      .replace(Regex("""^\s*import\s+[^\n]*from\s+['"][^'"]+['"]\s*;?\s*$""", RegexOption.MULTILINE), "")
      .replace(Regex("""\bexport\s+default\s+"""), "")
      .replace(Regex("""\bexport\s+(?=(?:async\s+)?function|const|let|var|class|interface|type)"""), "")

    val jsWrapper = """
      (function() {
        var __logs = [];
        var __origLog = console.log;
        var __origWarn = console.warn;
        var __origErr = console.error;
        function __fmt(a) { return Array.from(a).map(function(x){ return typeof x==='object'?JSON.stringify(x):String(x); }).join(' '); }
        console.log = function() { __logs.push(__fmt(arguments)); };
        console.warn = function() { __logs.push('[warn] ' + __fmt(arguments)); };
        console.error = function() { __logs.push('[error] ' + __fmt(arguments)); };
        function ref(v){ return { value: v }; }
        function computed(fn){ return { get value(){ return fn(); } }; }
        try {
          var __res = eval(${JSONObject.quote(cleanScript)});
          if (__logs.length === 0 && __res !== undefined) __logs.push(String(__res));
          return JSON.stringify({ ok: true, logs: __logs });
        } catch(e) {
          return JSON.stringify({ ok: false, logs: __logs.concat(['Error: ' + e.message]) });
        } finally {
          console.log = __origLog;
          console.warn = __origWarn;
          console.error = __origErr;
        }
      })();
    """.trimIndent()

    wv.evaluateJavascript(jsWrapper) { jsonResult ->
      val parsed = runCatching {
        val rawStr = JSONObject("{\"v\":$jsonResult}").optString("v", "")
        val obj = JSONObject(rawStr)
        val ok = obj.optBoolean("ok", true)
        val arr = obj.optJSONArray("logs")
        val lines = buildList {
          if (arr != null) {
            for (i in 0 until arr.length()) add(arr.optString(i))
          }
          if (isEmpty()) add("Completed with no console output.")
        }
        Triple(ok, lines, false)
      }.getOrElse {
        Triple(false, listOf("JS evaluation completed."), false)
      }
      onJsRunCompleted(req.id, parsed.second, !parsed.first)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    // Hidden 0dp headless WebView for `run` on JS/TS/Vue files
    AndroidView(
      factory = { context ->
        WebView(context).apply {
          settings.javaScriptEnabled = true
          settings.allowFileAccess = false
          loadDataWithBaseURL("https://lintcraft.local/", "<html><body></body></html>", "text/html", "UTF-8", null)
        }.also { webViewRef = it }
      },
      modifier = Modifier.size(0.dp),
    )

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
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Terminal,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Workspace Terminal",
            style = MaterialTheme.typography.titleSmall,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Surface(
            color = ideColors.cleanGreen.copy(alpha = 0.16f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable { onRunCommand("run") }
              .testTag("terminal_quick_run_button"),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Run active file",
                tint = ideColors.cleanGreen,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Run",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ideColors.cleanGreen,
              )
            }
          }
          IconButton(
            onClick = onClearTerminal,
            modifier = Modifier.testTag("terminal_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteSweep,
              contentDescription = "Clear terminal",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // Quick command bar
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
      listOf("run", "lint", "lint --all", "organize", "fix", "ls", "help").forEach { quickCmd ->
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .clickable { onRunCommand(quickCmd) }
            .testTag("terminal_chip_${quickCmd.replace(" ", "_").replace("-", "")}"),
        ) {
          Text(
            text = quickCmd,
            style = TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }

    // Console Log
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .testTag("terminal_output_list"),
    ) {
      items(entries, key = { it.id }) { line ->
        val color = when (line.kind) {
          TerminalLineKind.COMMAND -> MaterialTheme.colorScheme.primary
          TerminalLineKind.SUCCESS -> ideColors.cleanGreen
          TerminalLineKind.WARNING -> ideColors.warnAmber
          TerminalLineKind.ERROR -> ideColors.errorCoral
          TerminalLineKind.OUTPUT -> MaterialTheme.colorScheme.onSurface
          TerminalLineKind.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
          text = line.text,
          style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            fontWeight = if (line.kind == TerminalLineKind.COMMAND) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
          ),
        )
      }
    }

    // Command Input Bar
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
        Text(
          text = "$",
          style = TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
          if (input.isEmpty()) {
            Text(
              text = "Enter command (e.g. run, lint, organize, ls)...",
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              ),
            )
          }
          BasicTextField(
            value = input,
            onValueChange = { input = it },
            singleLine = true,
            textStyle = TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 13.5.sp,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(
              onSend = {
                if (input.isNotBlank()) {
                  onRunCommand(input)
                  input = ""
                }
              }
            ),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("terminal_command_input"),
          )
        }
        if (commandHistory.isNotEmpty()) {
          IconButton(
            onClick = {
              val nextIdx = (historyIdx - 1).coerceAtLeast(0)
              historyIdx = nextIdx
              input = commandHistory[nextIdx]
            },
          ) {
            Icon(
              imageVector = Icons.Rounded.KeyboardArrowUp,
              contentDescription = "Previous command",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton(
          onClick = {
            if (input.isNotBlank()) {
              onRunCommand(input)
              input = ""
            }
          },
          modifier = Modifier.testTag("terminal_send_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Execute command",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}
