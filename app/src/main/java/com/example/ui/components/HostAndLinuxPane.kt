package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.runtime.LinuxEnvInfo
import com.example.runtime.LocalHostState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostAndLinuxPane(
  hostState: LocalHostState,
  linuxInfo: LinuxEnvInfo,
  linuxQuickOutput: List<String>,
  onToggleServer: (port: Int) -> Unit,
  onSelectPort: (Int) -> Unit,
  onOpenLocalhostInPreview: () -> Unit,
  onClearServerLogs: () -> Unit,
  onRunQuickLinuxCommand: (String) -> Unit,
  onOpenFullTerminal: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current

  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .testTag("host_linux_pane"),
  ) {
    // Local Hosting Panel
    item {
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(
            0.5.dp,
            if (hostState.isRunning) ideColors.cleanGreen.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            RoundedCornerShape(16.dp),
          ),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.Dns,
              contentDescription = null,
              tint = if (hostState.isRunning) ideColors.cleanGreen else MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Localhost Dev Server", style = MaterialTheme.typography.titleMedium)
              Text(
                text = if (hostState.isRunning) "Serving workspace at ${hostState.url}" else "Stopped • HTTP/1.1 Loopback",
                style = MaterialTheme.typography.bodyMedium,
                color = if (hostState.isRunning) ideColors.cleanGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Surface(
              color = if (hostState.isRunning) ideColors.cleanGreen else MaterialTheme.colorScheme.outline,
              shape = CircleShape,
              modifier = Modifier.size(10.dp),
            ) {}
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text("Port", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(modifier = Modifier.height(4.dp))
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
          ) {
            listOf(8080, 3000, 5173, 8000).forEach { port ->
              FilterChip(
                selected = hostState.port == port,
                onClick = { onSelectPort(port) },
                label = { Text(":$port") },
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = { onToggleServer(hostState.port) },
              colors = ButtonDefaults.buttonColors(
                containerColor = if (hostState.isRunning) ideColors.errorCoral else ideColors.cleanGreen,
              ),
              modifier = Modifier
                .weight(1f)
                .testTag("toggle_localhost_button"),
            ) {
              Icon(
                imageVector = if (hostState.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (hostState.isRunning) "Stop Server" else "Start Server")
            }

            if (hostState.isRunning) {
              OutlinedButton(
                onClick = onOpenLocalhostInPreview,
                modifier = Modifier.testTag("open_localhost_preview_button"),
              ) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Preview URL")
              }
            }
          }

          if (hostState.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = hostState.errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = ideColors.errorCoral,
            )
          }

          if (hostState.requestLogs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("HTTP Request Logs (${hostState.requestLogs.size})", style = MaterialTheme.typography.labelLarge)
              Text(
                text = "Clear",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onClearServerLogs() },
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                hostState.requestLogs.takeLast(6).reversed().forEach { log ->
                  Text(
                    text = "${log.method} ${log.path} -> ${log.statusCode} (${log.bytesSent} B)",
                    style = TextStyle(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontSize = 11.5.sp,
                      color = if (log.statusCode == 200) ideColors.cleanGreen else ideColors.warnAmber,
                    ),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Linux Environment Panel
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
            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Linux POSIX Workspace", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Kernel: ${linuxInfo.kernelSummary}",
            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
          )
          Text(
            text = "Arch: ${linuxInfo.arch} • Free: ${linuxInfo.freeDiskMb} MB",
            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
          )
          Text(
            text = "RootFS: ${linuxInfo.workspacePath}",
            style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          Spacer(modifier = Modifier.height(12.dp))
          Text("Quick Linux Utilities", style = MaterialTheme.typography.labelLarge)
          Spacer(modifier = Modifier.height(6.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf("uname -a", "tree", "ls -la", "df -h", "env", "ps", "find").forEach { cmd ->
              Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                  .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { onRunQuickLinuxCommand(cmd) }
                  .testTag("linux_quick_${cmd.replace(" ", "_").replace("-", "")}"),
              ) {
                Text(
                  text = cmd,
                  style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                  ),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
              }
            }
          }

          if (linuxQuickOutput.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
              color = MaterialTheme.colorScheme.surface,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                linuxQuickOutput.take(20).forEach { line ->
                  Text(
                    text = line,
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

          Spacer(modifier = Modifier.height(12.dp))
          OutlinedButton(
            onClick = onOpenFullTerminal,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open Interactive Linux Terminal")
          }
        }
      }
    }
  }
}
