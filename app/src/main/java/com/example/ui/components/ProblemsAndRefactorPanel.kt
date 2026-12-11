package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.AnalysisResult
import com.example.engine.LintCategory
import com.example.engine.LintDiagnostic
import com.example.engine.LintSeverity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

enum class DiagnosticFilter(val label: String) {
  ALL("All"),
  ERRORS("Errors"),
  WARNINGS("Warnings"),
  REFACTORS("Refactor"),
  IMPORTS("Imports"),
}

@Composable
fun ProblemsAndRefactorPanel(
  analysis: AnalysisResult,
  initialFilter: DiagnosticFilter = DiagnosticFilter.ALL,
  onSelectDiagnostic: (LintDiagnostic) -> Unit,
  onApplyQuickFix: (LintDiagnostic) -> Unit,
  onOrganizeImports: () -> Unit,
  onFixAllSafe: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  var activeFilter by remember(initialFilter) { mutableStateOf(initialFilter) }

  val filteredDiagnostics = remember(analysis.diagnostics, activeFilter) {
    when (activeFilter) {
      DiagnosticFilter.ALL -> analysis.diagnostics
      DiagnosticFilter.ERRORS -> analysis.diagnostics.filter { it.severity == LintSeverity.ERROR }
      DiagnosticFilter.WARNINGS -> analysis.diagnostics.filter { it.severity == LintSeverity.WARNING }
      DiagnosticFilter.REFACTORS -> analysis.diagnostics.filter { it.severity == LintSeverity.REFACTOR }
      DiagnosticFilter.IMPORTS -> analysis.diagnostics.filter { it.category == LintCategory.IMPORTS }
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.surface),
  ) {
    // Panel Header
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      Column {
        Text(
          text = stringResource(R.string.label_problems),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${analysis.diagnostics.size} total • Clean Score ${analysis.cleanScore}%",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onOrganizeImports,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.testTag("panel_organize_imports_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.ImportExport,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("Imports", style = MaterialTheme.typography.labelMedium)
        }
        val safeCount = analysis.diagnostics.count { it.fix?.isSafeAutoFix == true }
        if (safeCount > 0) {
          Button(
            onClick = onFixAllSafe,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = ideColors.cleanGreen,
              contentColor = Color(0xFF052E1E),
            ),
            modifier = Modifier.testTag("panel_fix_all_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoFixHigh,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Fix $safeCount", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
          }
        }
      }
    }

    // Filter Chips
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
      DiagnosticFilter.entries.forEach { filter ->
        val count = when (filter) {
          DiagnosticFilter.ALL -> analysis.diagnostics.size
          DiagnosticFilter.ERRORS -> analysis.errorCount
          DiagnosticFilter.WARNINGS -> analysis.warningCount
          DiagnosticFilter.REFACTORS -> analysis.refactorCount
          DiagnosticFilter.IMPORTS -> analysis.importIssueCount
        }
        FilterChip(
          selected = activeFilter == filter,
          onClick = { activeFilter = filter },
          label = { Text("${filter.label} ($count)", style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    if (filteredDiagnostics.isEmpty()) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxSize()
          .padding(24.dp),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = ideColors.cleanGreen,
            modifier = Modifier.size(48.dp),
          )
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = if (analysis.diagnostics.isEmpty()) stringResource(R.string.label_all_clean)
            else "No issues in ${activeFilter.label}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Keep coding—real-time checks and refactoring hints appear here automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        items(filteredDiagnostics, key = { it.id }) { diag ->
          DiagnosticCard(
            diagnostic = diag,
            onTapCard = { onSelectDiagnostic(diag) },
            onApplyFix = { onApplyQuickFix(diag) },
          )
        }
      }
    }
  }
}

@Composable
private fun DiagnosticCard(
  diagnostic: LintDiagnostic,
  onTapCard: () -> Unit,
  onApplyFix: () -> Unit,
) {
  val ideColors = LocalIdeColors.current
  var showDiff by remember(diagnostic.id) { mutableStateOf(false) }

  val (severityColor, severityIcon) = when (diagnostic.severity) {
    LintSeverity.ERROR -> ideColors.errorCoral to Icons.Rounded.Error
    LintSeverity.WARNING -> ideColors.warnAmber to Icons.Rounded.Warning
    LintSeverity.REFACTOR -> ideColors.refactorViolet to Icons.Rounded.Lightbulb
  }

  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, severityColor.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
      .clip(RoundedCornerShape(14.dp))
      .clickable { onTapCard() }
      .testTag("diagnostic_card_${diagnostic.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = severityIcon,
          contentDescription = diagnostic.severity.name,
          tint = severityColor,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = diagnostic.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          color = MaterialTheme.colorScheme.background,
          shape = RoundedCornerShape(6.dp),
        ) {
          Text(
            text = "Ln ${diagnostic.line}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = diagnostic.message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(8.dp))
      Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        ) {
          Text(
            text = diagnostic.snippet,
            style = TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.5.sp,
              color = MaterialTheme.colorScheme.onSurface,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = diagnostic.ruleId,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = severityColor,
          )
        }
      }

      val fix = diagnostic.fix
      if (fix != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          TextButton(
            onClick = { showDiff = !showDiff },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Difference,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (showDiff) stringResource(R.string.action_hide_diff)
              else stringResource(R.string.action_preview_diff),
              style = MaterialTheme.typography.labelMedium,
            )
          }

          Button(
            onClick = onApplyFix,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag("quick_fix_${diagnostic.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoFixHigh,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = fix.title,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            )
          }
        }

        AnimatedVisibility(visible = showDiff) {
          Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 8.dp)
              .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
          ) {
            Column(
              modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              fix.diffBefore.lines().forEach { line ->
                Text(
                  text = "- $line",
                  style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = ideColors.errorCoral,
                  ),
                  modifier = Modifier
                    .background(ideColors.diffRemovedBg, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
              fix.diffAfter.lines().forEach { line ->
                Text(
                  text = "+ $line",
                  style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = ideColors.cleanGreen,
                  ),
                  modifier = Modifier
                    .background(ideColors.diffAddedBg, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
