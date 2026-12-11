package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.engine.SyntaxPalette

data class IdeExtendedColors(
  val syntaxPalette: SyntaxPalette,
  val cleanGreen: Color,
  val warnAmber: Color,
  val errorCoral: Color,
  val refactorViolet: Color,
  val editorGutterBg: Color,
  val diffRemovedBg: Color,
  val diffAddedBg: Color,
)

private val DarkIdeColors = IdeExtendedColors(
  syntaxPalette = SyntaxPalette(
    defaultText = DarkSyntaxText,
    keyword = DarkSyntaxKeyword,
    type = DarkSyntaxType,
    string = DarkSyntaxString,
    comment = DarkSyntaxComment,
    number = DarkSyntaxNumber,
    functionCall = DarkSyntaxFunction,
    annotation = DarkSyntaxAnnotation,
    errorUnderline = CoralError,
    warningUnderline = AmberWarn,
    refactorUnderline = VioletRefactor,
  ),
  cleanGreen = EmeraldClean,
  warnAmber = AmberWarn,
  errorCoral = CoralError,
  refactorViolet = VioletRefactor,
  editorGutterBg = Color(0xFF10151C),
  diffRemovedBg = Color(0x2EF87171),
  diffAddedBg = Color(0x2E34D399),
)

private val LightIdeColors = IdeExtendedColors(
  syntaxPalette = SyntaxPalette(
    defaultText = LightSyntaxText,
    keyword = LightSyntaxKeyword,
    type = LightSyntaxType,
    string = LightSyntaxString,
    comment = LightSyntaxComment,
    number = LightSyntaxNumber,
    functionCall = LightSyntaxFunction,
    annotation = LightSyntaxAnnotation,
    errorUnderline = CoralErrorDark,
    warningUnderline = AmberWarnDark,
    refactorUnderline = VioletRefactorDark,
  ),
  cleanGreen = EmeraldCleanDark,
  warnAmber = AmberWarnDark,
  errorCoral = CoralErrorDark,
  refactorViolet = VioletRefactorDark,
  editorGutterBg = Color(0xFFF0F3F6),
  diffRemovedBg = Color(0x24DC2626),
  diffAddedBg = Color(0x24059669),
)

val LocalIdeColors = staticCompositionLocalOf { DarkIdeColors }

private val DarkColorScheme = darkColorScheme(
  primary = CyanAccent,
  onPrimary = Color(0xFF062030),
  primaryContainer = Color(0xFF0E3A54),
  onPrimaryContainer = Color(0xFFC6EAFF),
  secondary = EmeraldClean,
  onSecondary = Color(0xFF052E1E),
  secondaryContainer = Color(0xFF0E3F2E),
  onSecondaryContainer = Color(0xFFA7F3D0),
  tertiary = VioletRefactor,
  onTertiary = Color(0xFF231347),
  background = ObsidianBg,
  onBackground = DarkSyntaxText,
  surface = ObsidianSurface,
  onSurface = DarkSyntaxText,
  surfaceVariant = ObsidianSurfaceElevated,
  onSurfaceVariant = Color(0xFF9DA7B3),
  outline = ObsidianOutline,
  error = CoralError,
  onError = Color(0xFF3F0B0B),
)

private val LightColorScheme = lightColorScheme(
  primary = CyanAccentDark,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFE0F2FE),
  onPrimaryContainer = Color(0xFF0C4A6E),
  secondary = EmeraldCleanDark,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFD1FAE5),
  onSecondaryContainer = Color(0xFF064E3B),
  tertiary = VioletRefactorDark,
  onTertiary = Color.White,
  background = PaperBg,
  onBackground = LightSyntaxText,
  surface = PaperSurface,
  onSurface = LightSyntaxText,
  surfaceVariant = PaperSurfaceElevated,
  onSurfaceVariant = Color(0xFF57606A),
  outline = PaperOutline,
  error = CoralErrorDark,
  onError = Color.White,
)

@Composable
fun LintCraftTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  val extendedColors = if (darkTheme) DarkIdeColors else LightIdeColors

  CompositionLocalProvider(LocalIdeColors provides extendedColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      content = content,
    )
  }
}
