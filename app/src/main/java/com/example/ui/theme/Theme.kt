package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = EucalyptusPrimary,
    onPrimary = OnEucalyptus,
    primaryContainer = SageContainer,
    onPrimaryContainer = OnSageContainer,
    secondary = TerracottaSecondary,
    onSecondary = OnTerracotta,
    secondaryContainer = ApricotContainer,
    onSecondaryContainer = OnApricotContainer,
    tertiary = SlateTertiary,
    onTertiary = OnSlate,
    tertiaryContainer = MistContainer,
    onTertiaryContainer = OnMistContainer,
    background = AlabasterBackground,
    onBackground = InkCharcoal,
    surface = PureIvorySurface,
    onSurface = InkCharcoal,
    surfaceVariant = LinenSurfaceVariant,
    onSurfaceVariant = StoneMuted,
    surfaceContainerLowest = PureIvorySurface,
    surfaceContainerLow = SoftAlabasterLow,
    surfaceContainer = WarmPaperContainer,
    surfaceContainerHigh = LinenSurfaceVariant,
    surfaceContainerHighest = SandSurfaceHighest,
    outline = HairlineOutline,
    outlineVariant = LinenSurfaceVariant,
    error = ClinicalError,
    onError = OnClinicalError,
    errorContainer = ClinicalErrorContainer,
    onErrorContainer = OnClinicalErrorContainer
)

private val ColorErrorDark = Color(0xFFF2B8B5)
private val ColorOnErrorDark = Color(0xFF59120E)
private val ColorErrorContainerDark = Color(0xFF7D1E19)
private val ColorOnErrorContainerDark = Color(0xFFFCE2E0)

private val DarkColors = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = OnMintDark,
    primaryContainer = ForestContainerDark,
    onPrimaryContainer = OnForestContainerDark,
    secondary = CoralSecondaryDark,
    onSecondary = OnCoralDark,
    secondaryContainer = ClayContainerDark,
    onSecondaryContainer = OnClayContainerDark,
    tertiary = MistTertiaryDark,
    onTertiary = OnMistDark,
    tertiaryContainer = DeepSlateContainerDark,
    onTertiaryContainer = OnDeepSlateContainerDark,
    background = ObsidianBackgroundDark,
    onBackground = BoneInkDark,
    surface = MossSurfaceDark,
    onSurface = BoneInkDark,
    surfaceVariant = SpruceSurfaceVariantDark,
    onSurfaceVariant = AshMutedDark,
    surfaceContainerLowest = ObsidianLowestDark,
    surfaceContainerLow = DeepMossLowDark,
    surfaceContainer = MossSurfaceDark,
    surfaceContainerHigh = SpruceSurfaceVariantDark,
    surfaceContainerHighest = PineSurfaceHighestDark,
    outline = DarkOutline,
    outlineVariant = SpruceSurfaceVariantDark,
    error = ColorErrorDark,
    onError = ColorOnErrorDark,
    errorContainer = ColorErrorContainerDark,
    onErrorContainer = ColorOnErrorContainerDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun EquilibreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
