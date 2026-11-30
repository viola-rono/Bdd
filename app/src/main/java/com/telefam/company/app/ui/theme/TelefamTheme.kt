package com.telefam.company.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class TelefamExtendedColors(
    val isDark: Boolean,
    val headerRed: Color,
    val sheetBackground: Color,
    val cardSurface: Color,
    val inputSurface: Color,
    val bottomBarSurface: Color,
    val searchPillSurface: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textHint: Color,
    val avatarCircleTint: Color,
    val errorSurface: Color,
    val errorText: Color
)

val LocalTelefamColors = staticCompositionLocalOf {
    TelefamExtendedColors(
        isDark = true,
        headerRed = TelefamColors.CrimsonRed,
        sheetBackground = TelefamColors.DarkBackground,
        cardSurface = TelefamColors.DarkSurfaceCard,
        inputSurface = TelefamColors.DarkSurfaceInput,
        bottomBarSurface = TelefamColors.DarkBottomBar,
        searchPillSurface = TelefamColors.DarkSearchPill,
        border = TelefamColors.DarkBorder,
        divider = TelefamColors.DarkDivider,
        textPrimary = TelefamColors.DarkTextPrimary,
        textSecondary = TelefamColors.DarkTextSecondary,
        textHint = TelefamColors.DarkTextHint,
        avatarCircleTint = TelefamColors.DarkAvatarTint,
        errorSurface = TelefamColors.ErrorSurfaceDark,
        errorText = TelefamColors.ErrorText
    )
}

private val TelefamLightColorScheme = lightColorScheme(
    primary = TelefamColors.CrimsonRed,
    onPrimary = TelefamColors.PureWhite,
    secondary = TelefamColors.CrimsonDeep,
    onSecondary = TelefamColors.PureWhite,
    background = TelefamColors.LightBackground,
    onBackground = TelefamColors.LightTextPrimary,
    surface = TelefamColors.LightSurfaceCard,
    onSurface = TelefamColors.LightTextPrimary,
    surfaceVariant = TelefamColors.LightSurfaceInput,
    onSurfaceVariant = TelefamColors.LightTextSecondary,
    outline = TelefamColors.LightBorder,
    error = TelefamColors.ErrorText,
    onError = TelefamColors.PureWhite
)

private val TelefamDarkColorScheme = darkColorScheme(
    primary = TelefamColors.CrimsonRed,
    onPrimary = TelefamColors.PureWhite,
    secondary = TelefamColors.CrimsonDeep,
    onSecondary = TelefamColors.PureWhite,
    background = TelefamColors.DarkBackground,
    onBackground = TelefamColors.DarkTextPrimary,
    surface = TelefamColors.DarkSurfaceCard,
    onSurface = TelefamColors.DarkTextPrimary,
    surfaceVariant = TelefamColors.DarkSurfaceInput,
    onSurfaceVariant = TelefamColors.DarkTextSecondary,
    outline = TelefamColors.DarkBorder,
    error = TelefamColors.ErrorText,
    onError = TelefamColors.PureWhite
)

private val TelefamShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun TelefamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val extended = if (darkTheme) {
        TelefamExtendedColors(
            isDark = true,
            headerRed = TelefamColors.CrimsonRed,
            sheetBackground = TelefamColors.DarkBackground,
            cardSurface = TelefamColors.DarkSurfaceCard,
            inputSurface = TelefamColors.DarkSurfaceInput,
            bottomBarSurface = TelefamColors.DarkBottomBar,
            searchPillSurface = TelefamColors.DarkSearchPill,
            border = TelefamColors.DarkBorder,
            divider = TelefamColors.DarkDivider,
            textPrimary = TelefamColors.DarkTextPrimary,
            textSecondary = TelefamColors.DarkTextSecondary,
            textHint = TelefamColors.DarkTextHint,
            avatarCircleTint = TelefamColors.DarkAvatarTint,
            errorSurface = TelefamColors.ErrorSurfaceDark,
            errorText = TelefamColors.ErrorText
        )
    } else {
        TelefamExtendedColors(
            isDark = false,
            headerRed = TelefamColors.CrimsonRed,
            sheetBackground = TelefamColors.LightBackground,
            cardSurface = TelefamColors.LightSurfaceCard,
            inputSurface = TelefamColors.LightSurfaceInput,
            bottomBarSurface = TelefamColors.LightBackground,
            searchPillSurface = TelefamColors.LightSearchPill,
            border = TelefamColors.LightBorder,
            divider = TelefamColors.LightDivider,
            textPrimary = TelefamColors.LightTextPrimary,
            textSecondary = TelefamColors.LightTextSecondary,
            textHint = TelefamColors.LightTextHint,
            avatarCircleTint = TelefamColors.LightAvatarTint,
            errorSurface = TelefamColors.ErrorSurfaceLight,
            errorText = TelefamColors.ErrorText
        )
    }

    CompositionLocalProvider(LocalTelefamColors provides extended) {
        MaterialTheme(
            colorScheme = if (darkTheme) TelefamDarkColorScheme else TelefamLightColorScheme,
            typography = TelefamTypography,
            shapes = TelefamShapes,
            content = content
        )
    }
}
