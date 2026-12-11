package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CodeFileEntity
import com.example.engine.AnalysisResult
import com.example.engine.CodeSyntaxVisualTransformation
import com.example.engine.Language
import com.example.engine.LintDiagnostic
import com.example.engine.LintSeverity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun FileTabStrip(
  files: List<CodeFileEntity>,
  activeFileId: Long?,
  fileScores: Map<Long, Int>,
  onSelectFile: (Long) -> Unit,
  onNewFileClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items(files, key = { it.id }) { file ->
        val isActive = file.id == activeFileId
        val lang = Language.fromFileName(file.name)
        val score = fileScores[file.id] ?: 100
        val badgeColor = when (lang) {
          Language.HTML -> ideColors.errorCoral
          Language.CSS, Language.SCSS -> MaterialTheme.colorScheme.primary
          Language.JAVASCRIPT -> ideColors.warnAmber
          Language.TYPESCRIPT -> Color(0xFF60A5FA)
          Language.JSX -> Color(0xFF22D3EE)
          Language.VUE -> ideColors.cleanGreen
          Language.JSON -> MaterialTheme.colorScheme.tertiary
          Language.PYTHON -> Color(0xFF3B82F6)
          Language.CPP -> ideColors.refactorViolet
        }
        val tabBg by animateColorAsState(
          targetValue = if (isActive) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
          label = "tabBg"
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tabBg)
            .border(
              width = if (isActive) 1.dp else 0.5.dp,
              color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
              else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
              shape = RoundedCornerShape(10.dp),
            )
            .clickable { onSelectFile(file.id) }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("file_tab_${file.name}"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(badgeColor.copy(alpha = 0.18f))
              .padding(horizontal = 5.dp, vertical = 2.dp),
          ) {
            Text(
              text = lang.shortTag,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
              ),
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = file.name,
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
              color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Box(
            modifier = Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(
                when {
                  score >= 85 -> ideColors.cleanGreen
                  score >= 60 -> ideColors.warnAmber
                  else -> ideColors.errorCoral
                }
              )
          )
        }
      }
      item {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onNewFileClick() }
            .testTag("new_file_tab_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "New file",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "New",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
fun LiveLintStatusStrip(
  analysis: AnalysisResult,
  prettierEnabled: Boolean,
  onOpenProblems: () -> Unit,
  onOrganizeImports: () -> Unit,
  onFormatPrettier: () -> Unit,
  onFixAllSafe: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  val scoreColor by animateColorAsState(
    targetValue = when {
      analysis.cleanScore >= 85 -> ideColors.cleanGreen
      analysis.cleanScore >= 60 -> ideColors.warnAmber
      else -> ideColors.errorCoral
    },
    label = "scoreColor",
  )

  Surface(
    color = MaterialTheme.colorScheme.surface,
    modifier = modifier
      .fillMaxWidth()
      .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      // Clean Score Pill
      Surface(
        color = scoreColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .clickable { onOpenProblems() }
          .testTag("clean_score_pill"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = "Clean score",
            tint = scoreColor,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text(
            text = "${analysis.cleanScore}% Clean",
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.Bold,
              color = scoreColor,
            ),
          )
        }
      }

      // Counts
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .clickable { onOpenProblems() }
          .testTag("open_problems_pill"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          DiagnosticCountBadge(
            icon = Icons.Rounded.Error,
            count = analysis.errorCount,
            tint = ideColors.errorCoral,
          )
          DiagnosticCountBadge(
            icon = Icons.Rounded.Warning,
            count = analysis.warningCount,
            tint = ideColors.warnAmber,
          )
          DiagnosticCountBadge(
            icon = Icons.Rounded.Lightbulb,
            count = analysis.refactorCount,
            tint = ideColors.refactorViolet,
          )
        }
      }

      // Organize Imports Action
      val importsDirty = !analysis.isImportsOrganized || analysis.importIssueCount > 0
      Surface(
        color = if (importsDirty) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .clickable { onOrganizeImports() }
          .testTag("organize_imports_chip"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ImportExport,
            contentDescription = "Organize imports",
            tint = if (importsDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (analysis.importIssueCount > 0) "Organize Imports (${analysis.importIssueCount})" else "Organize Imports",
            style = MaterialTheme.typography.labelMedium,
            color = if (importsDirty) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Prettier Format Action
      if (prettierEnabled) {
        Surface(
          color = ideColors.refactorViolet.copy(alpha = 0.14f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .clickable { onFormatPrettier() }
            .testTag("prettier_format_chip"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoFixHigh,
              contentDescription = "Format with Prettier",
              tint = ideColors.refactorViolet,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Prettier",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = ideColors.refactorViolet,
            )
          }
        }
      }

      // Fix Safe Issues Action
      val safeFixCount = analysis.diagnostics.count { it.fix?.isSafeAutoFix == true }
      if (safeFixCount > 0) {
        Surface(
          color = ideColors.cleanGreen.copy(alpha = 0.16f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .clickable { onFixAllSafe() }
            .testTag("fix_all_safe_chip"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoFixHigh,
              contentDescription = "Auto fix safe issues",
              tint = ideColors.cleanGreen,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Fix Safe ($safeFixCount)",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = ideColors.cleanGreen,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DiagnosticCountBadge(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  count: Int,
  tint: Color,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (count > 0) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier.size(14.dp),
    )
    Spacer(modifier = Modifier.width(3.dp))
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
        color = if (count > 0) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
      ),
    )
  }
}

@Composable
fun CodeEditorCanvas(
  editorValue: TextFieldValue,
  language: Language,
  diagnostics: List<LintDiagnostic>,
  highlightedLine: Int?,
  onValueChange: (TextFieldValue) -> Unit,
  onLineDiagnosticTap: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val ideColors = LocalIdeColors.current
  val verticalScroll = rememberScrollState()
  val horizontalScroll = rememberScrollState()

  val lineCount = remember(editorValue.text) {
    editorValue.text.count { it == '\n' } + 1
  }
  val lineSeverityMap = remember(diagnostics) {
    diagnostics.groupBy { it.line }.mapValues { (_, list) ->
      list.minByOrNull { it.severity.ordinal }?.severity
    }
  }

  val codeLineHeight = 22.sp
  val codeFontSize = 13.5.sp
  val codeTextStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontSize = codeFontSize,
    lineHeight = codeLineHeight,
    color = ideColors.syntaxPalette.defaultText,
  )

  val visualTransformation = remember(language, diagnostics, ideColors.syntaxPalette) {
    CodeSyntaxVisualTransformation(
      language = language,
      diagnostics = diagnostics,
      palette = ideColors.syntaxPalette,
    )
  }

  val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

  Row(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .verticalScroll(verticalScroll),
  ) {
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    // Line Number & Diagnostic Gutter
    Column(
      horizontalAlignment = Alignment.End,
      modifier = Modifier
        .background(ideColors.editorGutterBg)
        .drawBehind {
          drawLine(
            color = dividerColor,
            start = Offset(size.width, 0f),
            end = Offset(size.width, size.height),
            strokeWidth = 1.dp.toPx(),
          )
        }
        .padding(top = 12.dp, bottom = 36.dp, start = 6.dp, end = 8.dp)
        .widthIn(min = 46.dp),
    ) {
      for (lineNum in 1..lineCount) {
        val severity = lineSeverityMap[lineNum]
        val isHighlighted = highlightedLine == lineNum
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
          modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isHighlighted) highlightColor else Color.Transparent)
            .clickable(enabled = severity != null) { onLineDiagnosticTap(lineNum) }
            .padding(horizontal = 3.dp),
        ) {
          if (severity != null) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                  when (severity) {
                    LintSeverity.ERROR -> ideColors.errorCoral
                    LintSeverity.WARNING -> ideColors.warnAmber
                    LintSeverity.REFACTOR -> ideColors.refactorViolet
                  }
                )
            )
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text(
            text = lineNum.toString(),
            style = TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.5.sp,
              lineHeight = 22.sp,
              color = if (isHighlighted || severity != null) MaterialTheme.colorScheme.onSurface
              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            ),
          )
        }
      }
    }

    // Code Editing Area
    Box(
      modifier = Modifier
        .weight(1f)
        .horizontalScroll(horizontalScroll)
        .drawBehind {
          if (highlightedLine != null && highlightedLine in 1..lineCount) {
            val lineHeightPx = 22.dp.toPx()
            val topY = 12.dp.toPx() + (highlightedLine - 1) * lineHeightPx
            drawRect(
              color = highlightColor,
              topLeft = Offset(0f, topY),
              size = Size(size.width, lineHeightPx),
            )
          }
        }
        .padding(start = 12.dp, end = 32.dp, top = 12.dp, bottom = 36.dp),
    ) {
      BasicTextField(
        value = editorValue,
        onValueChange = onValueChange,
        textStyle = codeTextStyle,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = visualTransformation,
        modifier = Modifier
          .widthIn(min = 340.dp)
          .testTag("code_editor_field"),
      )
    }
  }
}

@Composable
fun DeveloperSymbolToolbar(
  language: Language,
  onInsertSnippet: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val snippets = remember(language) {
    when (language) {
      Language.HTML -> listOf(
        "  " to "Tab",
        "<>" to "< >",
        "</>" to "</>",
        "class=\"\"" to "class",
        "id=\"\"" to "id",
        "href=\"\"" to "href",
        "alt=\"\"" to "alt",
        "<!--  -->" to "<!--",
      )
      Language.VUE -> listOf(
        "  " to "Tab",
        "<>" to "< >",
        "v-if=\"\"" to "v-if",
        "v-for=\"\"" to "v-for",
        ":key=\"\"" to ":key",
        "@click=\"\"" to "@click",
        "{{ }}" to "{{ }}",
        "=>" to "=>",
      )
      Language.CSS, Language.SCSS -> listOf(
        "  " to "Tab",
        "{}" to "{ }",
        ": " to ":",
        ";" to ";",
        "var(--)" to "var()",
        "rem" to "rem",
        "#" to "#",
        "/*  */" to "/* */",
      )
      Language.JSON -> listOf(
        "  " to "Tab",
        "{}" to "{ }",
        "[]" to "[ ]",
        "\"\"" to "\" \"",
        ": " to ":",
        "," to ",",
        "true" to "true",
        "null" to "null",
      )
      Language.JAVASCRIPT, Language.TYPESCRIPT, Language.JSX -> listOf(
        "  " to "Tab",
        "{}" to "{ }",
        "()" to "( )",
        "const " to "const",
        "=>" to "=>",
        "===" to "===",
        "``" to "` `",
        "// " to "//",
      )
      Language.PYTHON -> listOf(
        "    " to "Tab",
        "def " to "def",
        "():" to "():",
        "is None" to "is None",
        "f\"\"" to "f\"\"",
        "[]" to "[ ]",
        "{}" to "{ }",
        "# " to "#",
      )
      Language.CPP -> listOf(
        "    " to "Tab",
        "#include <>" to "#include",
        "std::" to "std::",
        "nullptr" to "nullptr",
        "{}" to "{ }",
        "()" to "( )",
        "<<" to "<<",
        "// " to "//",
      )
    }
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = modifier
      .fillMaxWidth()
      .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
      snippets.forEach { (insertText, label) ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onInsertSnippet(insertText) },
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text = label,
              style = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
              ),
            )
          }
        }
      }
    }
  }
}
