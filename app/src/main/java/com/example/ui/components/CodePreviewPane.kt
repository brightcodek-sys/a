package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CodeFileEntity
import com.example.engine.AnalysisResult
import com.example.engine.CodePreviewHelper
import com.example.engine.JsonPreviewResult
import com.example.engine.Language
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlin.math.min
import kotlin.math.roundToInt

enum class PreviewDevicePreset(
  val label: String,
  val widthDp: Int,
  val heightDp: Int,
  val icon: ImageVector,
) {
  FULL("Full", 0, 0, Icons.Rounded.Fullscreen),
  MOBILE("Phone", 390, 844, Icons.Rounded.PhoneAndroid),
  TABLET("Tablet", 768, 1024, Icons.Rounded.TabletAndroid),
  DESKTOP("Desktop", 1280, 800, Icons.Rounded.Computer),
}

@Composable
fun CodePreviewPane(
  activeFile: CodeFileEntity?,
  code: String,
  language: Language,
  workspaceFiles: List<CodeFileEntity>,
  analysis: AnalysisResult,
  isDarkTheme: Boolean,
  livePreviewEnabled: Boolean,
  deviceFramesEnabled: Boolean,
  localhostUrl: String?,
  useLocalhostSource: Boolean,
  onToggleLocalhostSource: (Boolean) -> Unit,
  onRunInTerminal: () -> Unit,
  onJumpToLine: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val fileName = activeFile?.name ?: "untitled.${language.extension}"
  when {
    (language.isWebPreviewable && livePreviewEnabled) || (useLocalhostSource && localhostUrl != null) -> {
      WebLivePreview(
        code = code,
        language = language,
        fileName = fileName,
        workspaceFiles = workspaceFiles,
        isDarkTheme = isDarkTheme,
        deviceFramesEnabled = deviceFramesEnabled,
        localhostUrl = localhostUrl,
        useLocalhostSource = useLocalhostSource,
        onToggleLocalhostSource = onToggleLocalhostSource,
        modifier = modifier,
      )
    }
    language == Language.JSON -> {
      JsonStructurePreview(
        code = code,
        fileName = fileName,
        modifier = modifier,
      )
    }
    else -> {
      NativeOutlinePreview(
        code = code,
        language = language,
        fileName = fileName,
        analysis = analysis,
        onRunInTerminal = onRunInTerminal,
        onJumpToLine = onJumpToLine,
        modifier = modifier,
      )
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLivePreview(
  code: String,
  language: Language,
  fileName: String,
  workspaceFiles: List<CodeFileEntity>,
  isDarkTheme: Boolean,
  deviceFramesEnabled: Boolean,
  localhostUrl: String?,
  useLocalhostSource: Boolean,
  onToggleLocalhostSource: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  var reloadCounter by remember { mutableIntStateOf(0) }
  var selectedDevice by remember { mutableStateOf(PreviewDevicePreset.FULL) }
  var isLandscape by remember { mutableStateOf(false) }
  val consoleLogs = remember { mutableStateListOf<String>() }

  val htmlContent = remember(code, language, fileName, workspaceFiles, isDarkTheme, reloadCounter) {
    CodePreviewHelper.buildWebPreviewHtml(
      code = code,
      language = language,
      fileName = fileName,
      workspaceFiles = workspaceFiles,
      isDarkTheme = isDarkTheme,
    )
  }

  Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
            imageVector = if (useLocalhostSource && localhostUrl != null) Icons.Rounded.Dns else Icons.Rounded.Visibility,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = if (useLocalhostSource && localhostUrl != null) "Localhost Preview" else "Live ${language.displayName} Preview",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (useLocalhostSource && localhostUrl != null) localhostUrl else "$fileName • Sandboxed WebView",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (localhostUrl != null) {
            FilterChip(
              selected = useLocalhostSource,
              onClick = { onToggleLocalhostSource(!useLocalhostSource) },
              label = { Text(if (useLocalhostSource) "Live URL" else "Localhost") },
              modifier = Modifier.padding(end = 4.dp),
            )
          }
          if (deviceFramesEnabled && selectedDevice != PreviewDevicePreset.FULL && selectedDevice != PreviewDevicePreset.DESKTOP) {
            IconButton(
              onClick = { isLandscape = !isLandscape },
              modifier = Modifier.testTag("preview_rotate_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ScreenRotation,
                contentDescription = "Rotate device preview",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(
            onClick = {
              consoleLogs.clear()
              reloadCounter++
            },
            modifier = Modifier.testTag("preview_reload_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Reload preview",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Multi-Device Viewport Frame Strip
    if (deviceFramesEnabled) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 6.dp),
      ) {
        PreviewDevicePreset.entries.forEach { preset ->
          val selected = selectedDevice == preset
          val dimsLabel = if (preset == PreviewDevicePreset.FULL) "Responsive"
          else if (isLandscape && preset != PreviewDevicePreset.DESKTOP) "${preset.heightDp}x${preset.widthDp}"
          else "${preset.widthDp}x${preset.heightDp}"

          FilterChip(
            selected = selected,
            onClick = { selectedDevice = preset },
            leadingIcon = {
              Icon(preset.icon, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("${preset.label} ($dimsLabel)") },
            modifier = Modifier.testTag("device_preset_${preset.name.lowercase()}"),
          )
        }
      }
    }

    // Viewport Area
    BoxWithConstraints(
      contentAlignment = Alignment.Center,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
        .padding(if (selectedDevice == PreviewDevicePreset.FULL || !deviceFramesEnabled) 0.dp else 12.dp),
    ) {
      val webViewComposable: @Composable (Modifier) -> Unit = { wvModifier ->
        AndroidView(
          factory = { context ->
            WebView(context).apply {
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.allowFileAccess = false
              settings.useWideViewPort = true
              settings.loadWithOverviewMode = true
              webViewClient = WebViewClient()
              webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                  consoleMessage?.let { msg ->
                    val tag = msg.messageLevel().name.lowercase()
                    consoleLogs.add("[$tag] ${msg.message()}")
                    if (consoleLogs.size > 30) consoleLogs.removeAt(0)
                  }
                  return true
                }
              }
            }
          },
          update = { webView ->
            if (useLocalhostSource && localhostUrl != null) {
              val key = "url:$localhostUrl:$reloadCounter"
              if (webView.tag != key) {
                webView.tag = key
                consoleLogs.clear()
                webView.loadUrl(localhostUrl)
              }
            } else {
              val key = "html:${htmlContent.hashCode()}:$reloadCounter"
              if (webView.tag != key) {
                webView.tag = key
                consoleLogs.clear()
                webView.loadDataWithBaseURL(
                  "https://lintcraft.local/",
                  htmlContent,
                  "text/html",
                  "UTF-8",
                  null,
                )
              }
            }
          },
          modifier = wvModifier.testTag("code_preview_webview"),
        )
      }

      if (!deviceFramesEnabled || selectedDevice == PreviewDevicePreset.FULL) {
        webViewComposable(Modifier.fillMaxSize())
      } else {
        val targetW = if (isLandscape && selectedDevice != PreviewDevicePreset.DESKTOP) {
          selectedDevice.heightDp.toFloat()
        } else {
          selectedDevice.widthDp.toFloat()
        }
        val targetH = if (isLandscape && selectedDevice != PreviewDevicePreset.DESKTOP) {
          selectedDevice.widthDp.toFloat()
        } else {
          selectedDevice.heightDp.toFloat()
        }

        val availW = maxWidth.value.coerceAtLeast(100f)
        val availH = (maxHeight.value - 28f).coerceAtLeast(100f)
        val scale = min(availW / targetW, availH / targetH).coerceAtMost(1f)
        val scaledW = (targetW * scale).dp
        val scaledH = (targetH * scale).dp

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          // Simulated Device Frame Bezel
          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(if (selectedDevice == PreviewDevicePreset.DESKTOP) 10.dp else 20.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
              .width(scaledW)
              .height(scaledH)
              .border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                shape = RoundedCornerShape(if (selectedDevice == PreviewDevicePreset.DESKTOP) 10.dp else 20.dp),
              ),
          ) {
            Column(modifier = Modifier.fillMaxSize()) {
              // Simulated Browser / Device Top Bar
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              ) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ideColors.errorCoral))
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ideColors.warnAmber))
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ideColors.cleanGreen))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "${selectedDevice.label} • ${targetW.toInt()}x${targetH.toInt()}px",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }

              // Render WebView at exact target CSS pixel dimensions and scale cleanly to fit
              Box(modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))) {
                webViewComposable(
                  Modifier
                    .layout { measurable, _ ->
                      val placeable = measurable.measure(
                        androidx.compose.ui.unit.Constraints.fixed(
                          width = (targetW * density).roundToInt(),
                          height = ((targetH - 24f) * density).roundToInt().coerceAtLeast(100),
                        )
                      )
                      layout(
                        (targetW * scale * density).roundToInt(),
                        ((targetH - 24f) * scale * density).roundToInt().coerceAtLeast(100),
                      ) {
                        placeable.place(0, 0)
                      }
                    }
                    .graphicsLayer {
                      scaleX = scale
                      scaleY = scale
                      transformOrigin = TransformOrigin(0f, 0f)
                    }
                )
              }
            }
          }
        }
      }
    }

    if (consoleLogs.isNotEmpty()) {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
          .fillMaxWidth()
          .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
          Text(
            text = "Preview Console (${consoleLogs.size})",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = ideColors.warnAmber,
          )
          Spacer(modifier = Modifier.height(4.dp))
          consoleLogs.takeLast(4).forEach { line ->
            Text(
              text = line,
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
              ),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun JsonStructurePreview(
  code: String,
  fileName: String,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  val result = remember(code) { CodePreviewHelper.parseJsonPreview(code) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(16.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = if (result is JsonPreviewResult.Valid) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
        contentDescription = null,
        tint = if (result is JsonPreviewResult.Valid) ideColors.cleanGreen else ideColors.errorCoral,
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = when (result) {
          is JsonPreviewResult.Valid -> "$fileName • Valid JSON (${result.keyCount} entries)"
          is JsonPreviewResult.Invalid -> "$fileName • Invalid JSON"
        },
        style = MaterialTheme.typography.titleSmall,
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .fillMaxSize()
        .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
    ) {
      Text(
        text = when (result) {
          is JsonPreviewResult.Valid -> result.formatted
          is JsonPreviewResult.Invalid -> result.errorMessage
        },
        style = TextStyle(
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 13.sp,
          lineHeight = 20.sp,
          color = if (result is JsonPreviewResult.Valid) MaterialTheme.colorScheme.onSurface else ideColors.errorCoral,
        ),
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(14.dp),
      )
    }
  }
}

@Composable
private fun NativeOutlinePreview(
  code: String,
  language: Language,
  fileName: String,
  analysis: AnalysisResult,
  onRunInTerminal: () -> Unit,
  onJumpToLine: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  val symbols = remember(code, language) { CodePreviewHelper.extractSymbols(code, language) }
  val lineCount = remember(code) { code.lines().size }

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("native_outline_preview"),
  ) {
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Code,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${language.displayName} Module Summary",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "$fileName • $lineCount lines • Clean Score ${analysis.cleanScore}%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Button(
            onClick = onRunInTerminal,
            modifier = Modifier.testTag("preview_run_in_terminal_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Run ${language.displayName} in Terminal")
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    item {
      Text(
        text = "Detected Symbols & Dependencies (${symbols.size})",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (symbols.isEmpty()) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "No top-level functions, classes, or imports detected yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(symbols) { sym ->
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .clickable { onJumpToLine(sym.line) },
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Surface(
              color = ideColors.refactorViolet.copy(alpha = 0.16f),
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = sym.kind,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = ideColors.refactorViolet,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = sym.name,
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
              ),
              modifier = Modifier.weight(1f),
            )
            Text(
              text = "Ln ${sym.line}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
