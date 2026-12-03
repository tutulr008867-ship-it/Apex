package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TradingDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = BgBlack,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldBright,
    secondary = BullGreen,
    onSecondary = BgBlack,
    secondaryContainer = BullGreenContainer,
    onSecondaryContainer = BullGreenBright,
    tertiary = ElectricBlue,
    onTertiary = TextPrimary,
    error = BearRed,
    onError = TextPrimary,
    errorContainer = BearRedContainer,
    onErrorContainer = BearRed,
    background = BgBlack,
    onBackground = TextPrimary,
    surface = BgNavy,
    onSurface = TextPrimary,
    surfaceVariant = CardNavy,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder,
    outlineVariant = DividerNavy
)

private val TradingShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TradingCommandTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TradingDarkColorScheme,
        typography = TradingTypography,
        shapes = TradingShapes,
        content = content
    )
}
