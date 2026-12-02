package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class GatewayStatusColors(
    val connected: Color,
    val connectedContainer: Color,
    val onConnectedContainer: Color,
    val disconnected: Color,
    val disconnectedContainer: Color,
    val onDisconnectedContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color
)

val LocalGatewayStatusColors = staticCompositionLocalOf {
    GatewayStatusColors(
        connected = EmeraldConnected,
        connectedContainer = EmeraldContainerLight,
        onConnectedContainer = EmeraldOnContainerLight,
        disconnected = CrimsonDisconnected,
        disconnectedContainer = CrimsonContainerLight,
        onDisconnectedContainer = CrimsonOnContainerLight,
        warning = AmberWarning,
        warningContainer = AmberContainerLight,
        onWarningContainer = AmberOnContainerLight,
        cardBorder = SlateBorderLight,
        heroStart = NavyDeep,
        heroEnd = NavyElevated
    )
}

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = PureWhite,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = CobaltOnContainerLight,
    secondary = NavyCard,
    onSecondary = PureWhite,
    secondaryContainer = SlateSurfaceSubtle,
    onSecondaryContainer = InkPrimary,
    tertiary = EmeraldConnected,
    onTertiary = PureWhite,
    background = AlabasterCanvas,
    onBackground = InkPrimary,
    surface = PureWhite,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurfaceSubtle,
    onSurfaceVariant = InkSecondary,
    outline = SlateBorderLight,
    outlineVariant = SlateBorderLight,
    error = CrimsonDisconnected,
    onError = PureWhite,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = CrimsonOnContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = NavyDeep,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = LightInkPrimary,
    secondary = CobaltPrimaryDark,
    onSecondary = NavyDeep,
    secondaryContainer = NavyElevated,
    onSecondaryContainer = LightInkPrimary,
    tertiary = EmeraldTextDark,
    onTertiary = NavyDeep,
    background = NavyDeep,
    onBackground = LightInkPrimary,
    surface = NavyCard,
    onSurface = LightInkPrimary,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = LightInkSecondary,
    outline = SlateBorderDark,
    outlineVariant = SlateBorderDark,
    error = CrimsonTextDark,
    onError = NavyDeep,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = LightInkPrimary
)

private val DotGatewayShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DotSmsGatewayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        GatewayStatusColors(
            connected = EmeraldTextDark,
            connectedContainer = EmeraldContainerDark,
            onConnectedContainer = EmeraldTextDark,
            disconnected = CrimsonTextDark,
            disconnectedContainer = CrimsonContainerDark,
            onDisconnectedContainer = CrimsonTextDark,
            warning = AmberTextDark,
            warningContainer = AmberContainerDark,
            onWarningContainer = AmberTextDark,
            cardBorder = SlateBorderDark,
            heroStart = Color(0xFF070C16),
            heroEnd = Color(0xFF162238)
        )
    } else {
        GatewayStatusColors(
            connected = EmeraldConnected,
            connectedContainer = EmeraldContainerLight,
            onConnectedContainer = EmeraldOnContainerLight,
            disconnected = CrimsonDisconnected,
            disconnectedContainer = CrimsonContainerLight,
            onDisconnectedContainer = CrimsonOnContainerLight,
            warning = AmberWarning,
            warningContainer = AmberContainerLight,
            onWarningContainer = AmberOnContainerLight,
            cardBorder = SlateBorderLight,
            heroStart = NavyDeep,
            heroEnd = NavyElevated
        )
    }

    CompositionLocalProvider(LocalGatewayStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DotGatewayTypography,
            shapes = DotGatewayShapes,
            content = content
        )
    }
}
