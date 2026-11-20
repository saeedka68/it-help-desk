package com.example.ui.theme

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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class CloudThemeTokens(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val cloudSurface: Color,
    val cloudSurfaceElevated: Color,
    val cloudShadow: Color,
    val cloudHighlightRim: Color,
    val adminBadgeBg: Color,
    val adminBadgeText: Color,
    val navMenuAccent: Color,
    val navFavoritesAccent: Color,
    val navNotesAccent: Color,
    val navIpToolsAccent: Color,
    val navVaultAccent: Color,
    val navManageAccent: Color,
    val notePinBg: Color,
    val notePinText: Color
)

val LocalCloudTokens = staticCompositionLocalOf {
    CloudThemeTokens(
        isDark = false,
        backgroundTop = SkyBackgroundTop,
        backgroundBottom = SkyBackgroundBottom,
        cloudSurface = CloudSurface,
        cloudSurfaceElevated = CloudSurfaceVariant,
        cloudShadow = CloudShadowLight,
        cloudHighlightRim = CloudHighlightLight,
        adminBadgeBg = AdminBadgeBg,
        adminBadgeText = AdminBadgeText,
        navMenuAccent = NavMenuLight,
        navFavoritesAccent = NavFavoritesLight,
        navNotesAccent = NavNotesLight,
        navIpToolsAccent = NavIpToolsLight,
        navVaultAccent = NavVaultLight,
        navManageAccent = NavManageLight,
        notePinBg = NotesPinBgLight,
        notePinText = NotesPinLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = SkyPrimary,
    onPrimary = SkyOnPrimary,
    primaryContainer = SkyPrimaryContainer,
    onPrimaryContainer = SkyOnPrimaryContainer,
    secondary = SkySecondary,
    onSecondary = SkyOnSecondary,
    secondaryContainer = SkySecondaryContainer,
    onSecondaryContainer = SkyOnSecondaryContainer,
    tertiary = SkyTertiary,
    onTertiary = SkyOnTertiary,
    tertiaryContainer = SkyTertiaryContainer,
    onTertiaryContainer = SkyOnTertiaryContainer,
    background = SkyBackgroundBottom,
    onBackground = CloudOnSurface,
    surface = CloudSurface,
    onSurface = CloudOnSurface,
    surfaceVariant = CloudSurfaceVariant,
    onSurfaceVariant = CloudOnSurfaceVariant,
    outline = CloudOutline,
    error = Color(0xFFC62828),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = NightPrimary,
    onPrimary = NightOnPrimary,
    primaryContainer = NightPrimaryContainer,
    onPrimaryContainer = NightOnPrimaryContainer,
    secondary = NightSecondary,
    onSecondary = NightOnSecondary,
    secondaryContainer = NightSecondaryContainer,
    onSecondaryContainer = NightOnSecondaryContainer,
    tertiary = NightTertiary,
    onTertiary = NightOnTertiary,
    tertiaryContainer = NightTertiaryContainer,
    onTertiaryContainer = NightOnTertiaryContainer,
    background = NightBackgroundBottom,
    onBackground = NightCloudOnSurface,
    surface = NightCloudSurface,
    onSurface = NightCloudOnSurface,
    surfaceVariant = NightCloudSurfaceVariant,
    onSurfaceVariant = NightCloudOnSurfaceVariant,
    outline = NightCloudOutline,
    error = Color(0xFFEF5350),
    onError = Color(0xFF370002)
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Composable
fun ITCommandsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val cloudTokens = if (darkTheme) {
        CloudThemeTokens(
            isDark = true,
            backgroundTop = NightBackgroundTop,
            backgroundBottom = NightBackgroundBottom,
            cloudSurface = NightCloudSurface,
            cloudSurfaceElevated = NightCloudSurfaceVariant,
            cloudShadow = CloudShadowDark,
            cloudHighlightRim = CloudHighlightDark,
            adminBadgeBg = AdminBadgeBgDark,
            adminBadgeText = AdminBadgeTextDark,
            navMenuAccent = NavMenuDark,
            navFavoritesAccent = NavFavoritesDark,
            navNotesAccent = NavNotesDark,
            navIpToolsAccent = NavIpToolsDark,
            navVaultAccent = NavVaultDark,
            navManageAccent = NavManageDark,
            notePinBg = NotesPinBgDark,
            notePinText = NotesPinDark
        )
    } else {
        CloudThemeTokens(
            isDark = false,
            backgroundTop = SkyBackgroundTop,
            backgroundBottom = SkyBackgroundBottom,
            cloudSurface = CloudSurface,
            cloudSurfaceElevated = CloudSurfaceVariant,
            cloudShadow = CloudShadowLight,
            cloudHighlightRim = CloudHighlightLight,
            adminBadgeBg = AdminBadgeBg,
            adminBadgeText = AdminBadgeText,
            navMenuAccent = NavMenuLight,
            navFavoritesAccent = NavFavoritesLight,
            navNotesAccent = NavNotesLight,
            navIpToolsAccent = NavIpToolsLight,
            navVaultAccent = NavVaultLight,
            navManageAccent = NavManageLight,
            notePinBg = NotesPinBgLight,
            notePinText = NotesPinLight
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalCloudTokens provides cloudTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
