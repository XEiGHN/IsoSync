package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class IsoSyncSemanticColors(
    val conceptEmerald: Color = EmeraldConcept,
    val conceptContainer: Color = EmeraldContainer,
    val theoryIndigo: Color = IndigoTheory,
    val theoryContainer: Color = IndigoContainer,
    val projectCyan: Color = ElectricCyan,
    val projectContainer: Color = CyanContainer,
    val warningAmber: Color = AmberPending,
    val warningContainer: Color = AmberContainer,
    val subtleBorder: Color = SlateOutlineSubtle,
    val mutedInk: Color = SlateInkMuted
)

val LocalIsoSyncColors = staticCompositionLocalOf { IsoSyncSemanticColors() }

private val IsoSyncDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = CyanDeep,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanOnContainer,
    secondary = SkyAccent,
    onSecondary = SkyDeep,
    secondaryContainer = SkyContainer,
    onSecondaryContainer = SkyOnContainer,
    tertiary = IndigoTheory,
    onTertiary = IndigoDeep,
    tertiaryContainer = IndigoContainer,
    onTertiaryContainer = IndigoOnContainer,
    background = ObsidianCanvas,
    onBackground = SlateInkPrimary,
    surface = SlateSurface,
    onSurface = SlateInkPrimary,
    surfaceVariant = SlateSurfaceContainer,
    onSurfaceVariant = SlateInkSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceContainer,
    surfaceContainerHigh = SlateSurfaceContainerHigh,
    surfaceContainerHighest = SlateSurfaceContainerHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = CoralError,
    onError = Color(0xFF3A0713),
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val IsoSyncShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun IsoSyncTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalIsoSyncColors provides IsoSyncSemanticColors()) {
        MaterialTheme(
            colorScheme = IsoSyncDarkColorScheme,
            typography = IsoSyncTypography,
            shapes = IsoSyncShapes,
            content = content
        )
    }
}
