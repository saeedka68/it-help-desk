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

data class Soft3DSectionStyle(
    val accent: Color,
    val gradientStart: Color,
    val gradientEnd: Color
)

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
    val navRemoteAccent: Color,
    val navVaultAccent: Color,
    val navManageAccent: Color,
    val menuStyle: Soft3DSectionStyle,
    val favoritesStyle: Soft3DSectionStyle,
    val notesStyle: Soft3DSectionStyle,
    val ipToolsStyle: Soft3DSectionStyle,
    val remoteStyle: Soft3DSectionStyle,
    val vaultStyle: Soft3DSectionStyle,
    val manageStyle: Soft3DSectionStyle,
    val notePinBg: Color,
    val notePinText: Color
)

private val LightCloudTokens = CloudThemeTokens(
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
    navRemoteAccent = NavRemoteLight,
    navVaultAccent = NavVaultLight,
    navManageAccent = NavManageLight,
    menuStyle = Soft3DSectionStyle(NavMenuLight, NavMenuGradientStartLight, NavMenuGradientEndLight),
    favoritesStyle = Soft3DSectionStyle(NavFavoritesLight, NavFavoritesGradientStartLight, NavFavoritesGradientEndLight),
    notesStyle = Soft3DSectionStyle(NavNotesLight, NavNotesGradientStartLight, NavNotesGradientEndLight),
    ipToolsStyle = Soft3DSectionStyle(NavIpToolsLight, NavIpToolsGradientStartLight, NavIpToolsGradientEndLight),
    remoteStyle = Soft3DSectionStyle(NavRemoteLight, NavRemoteGradientStartLight, NavRemoteGradientEndLight),
    vaultStyle = Soft3DSectionStyle(NavVaultLight, NavVaultGradientStartLight, NavVaultGradientEndLight),
    manageStyle = Soft3DSectionStyle(NavManageLight, NavManageGradientStartLight, NavManageGradientEndLight),
    notePinBg = NotesPinBgLight,
    notePinText = NotesPinLight
)

private val DarkCloudTokens = CloudThemeTokens(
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
    navRemoteAccent = NavRemoteDark,
    navVaultAccent = NavVaultDark,
    navManageAccent = NavManageDark,
    menuStyle = Soft3DSectionStyle(NavMenuDark, NavMenuGradientStartDark, NavMenuGradientEndDark),
    favoritesStyle = Soft3DSectionStyle(NavFavoritesDark, NavFavoritesGradientStartDark, NavFavoritesGradientEndDark),
    notesStyle = Soft3DSectionStyle(NavNotesDark, NavNotesGradientStartDark, NavNotesGradientEndDark),
    ipToolsStyle = Soft3DSectionStyle(NavIpToolsDark, NavIpToolsGradientStartDark, NavIpToolsGradientEndDark),
    remoteStyle = Soft3DSectionStyle(NavRemoteDark, NavRemoteGradientStartDark, NavRemoteGradientEndDark),
    vaultStyle = Soft3DSectionStyle(NavVaultDark, NavVaultGradientStartDark, NavVaultGradientEndDark),
    manageStyle = Soft3DSectionStyle(NavManageDark, NavManageGradientStartDark, NavManageGradientEndDark),
    notePinBg = NotesPinBgDark,
    notePinText = NotesPinDark
)

val LocalCloudTokens = staticCompositionLocalOf { LightCloudTokens }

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
    val cloudTokens = if (darkTheme) DarkCloudTokens else LightCloudTokens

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
