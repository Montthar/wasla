package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.firebase.WaslaThemeMode

data class WaslaThemeMeta(
  val mode: WaslaThemeMode,
  val labelRes: Int,
  val isDark: Boolean,
  val primaryColor: Color,
  val secondaryColor: Color,
  val backgroundColor: Color,
  val surfaceColor: Color,
)

private val DarkColorScheme =
  darkColorScheme(
    primary = CobaltPrimaryDark,
    onPrimary = OnCobaltPrimaryDark,
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = OnCobaltContainerDark,
    secondary = CyanSecondaryDark,
    onSecondary = OnCyanSecondaryDark,
    secondaryContainer = CyanContainerDark,
    onSecondaryContainer = OnCyanContainerDark,
    tertiary = IndigoTertiaryDark,
    background = BackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    error = SignalError,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = CobaltPrimaryLight,
    onPrimary = OnCobaltPrimaryLight,
    primaryContainer = CobaltContainerLight,
    onPrimaryContainer = OnCobaltContainerLight,
    secondary = CyanSecondaryLight,
    onSecondary = OnCyanSecondaryLight,
    secondaryContainer = CyanContainerLight,
    onSecondaryContainer = OnCyanContainerLight,
    tertiary = IndigoTertiaryLight,
    background = BackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    error = SignalError,
  )

private val GreenColorScheme =
  lightColorScheme(
    primary = EmeraldPrimaryGreen,
    onPrimary = OnEmeraldPrimaryGreen,
    primaryContainer = EmeraldContainerGreen,
    onPrimaryContainer = OnEmeraldContainerGreen,
    secondary = TealSecondaryGreen,
    onSecondary = OnTealSecondaryGreen,
    secondaryContainer = TealContainerGreen,
    onSecondaryContainer = OnTealContainerGreen,
    tertiary = SignalEmerald,
    background = BackgroundGreen,
    onBackground = OnSurfaceGreen,
    surface = SurfaceGreen,
    onSurface = OnSurfaceGreen,
    surfaceVariant = SurfaceVariantGreen,
    onSurfaceVariant = OnSurfaceVariantGreen,
    outline = OutlineGreen,
    error = SignalError,
  )

private val ForestDarkColorScheme =
  darkColorScheme(
    primary = ForestPrimaryDark,
    onPrimary = OnForestPrimaryDark,
    primaryContainer = ForestContainerDark,
    onPrimaryContainer = OnForestContainerDark,
    secondary = ForestSecondaryDark,
    onSecondary = OnForestPrimaryDark,
    secondaryContainer = ForestContainerSecDark,
    onSecondaryContainer = ForestOnSurfaceDark,
    tertiary = SignalEmerald,
    background = ForestBackgroundDark,
    onBackground = ForestOnSurfaceDark,
    surface = ForestSurfaceDark,
    onSurface = ForestOnSurfaceDark,
    surfaceVariant = ForestSurfaceVarDark,
    onSurfaceVariant = ForestOnVarDark,
    outline = ForestOutlineDark,
    error = SignalError,
  )

private val RoyalVioletColorScheme =
  lightColorScheme(
    primary = VioletPrimaryLight,
    onPrimary = OnVioletPrimaryLight,
    primaryContainer = VioletContainerLight,
    onPrimaryContainer = OnVioletContainerLight,
    secondary = VioletSecondaryLight,
    onSecondary = OnVioletPrimaryLight,
    secondaryContainer = VioletContainerSecLight,
    onSecondaryContainer = OnVioletContainerSecLight,
    tertiary = IndigoTertiaryLight,
    background = VioletBackgroundLight,
    onBackground = VioletOnSurfaceLight,
    surface = VioletSurfaceLight,
    onSurface = VioletOnSurfaceLight,
    surfaceVariant = VioletSurfaceVarLight,
    onSurfaceVariant = VioletOnVarLight,
    outline = VioletOutlineLight,
    error = SignalError,
  )

private val CyberNeonColorScheme =
  darkColorScheme(
    primary = CyberPrimaryDark,
    onPrimary = OnCyberPrimaryDark,
    primaryContainer = CyberContainerDark,
    onPrimaryContainer = OnCyberContainerDark,
    secondary = CyberSecondaryDark,
    onSecondary = OnCyberSecondaryDark,
    secondaryContainer = CyberContainerSecDark,
    onSecondaryContainer = OnCyberContainerSecDark,
    tertiary = IndigoTertiaryDark,
    background = CyberBackgroundDark,
    onBackground = CyberOnSurfaceDark,
    surface = CyberSurfaceDark,
    onSurface = CyberOnSurfaceDark,
    surfaceVariant = CyberSurfaceVarDark,
    onSurfaceVariant = CyberOnVarDark,
    outline = CyberOutlineDark,
    error = SignalError,
  )

private val SunsetCoralColorScheme =
  lightColorScheme(
    primary = CoralPrimaryLight,
    onPrimary = OnCoralPrimaryLight,
    primaryContainer = CoralContainerLight,
    onPrimaryContainer = OnCoralContainerLight,
    secondary = CoralSecondaryLight,
    onSecondary = OnCoralPrimaryLight,
    secondaryContainer = CoralContainerSecLight,
    onSecondaryContainer = OnCoralContainerSecLight,
    tertiary = SignalAmber,
    background = CoralBackgroundLight,
    onBackground = CoralOnSurfaceLight,
    surface = CoralSurfaceLight,
    onSurface = CoralOnSurfaceLight,
    surfaceVariant = CoralSurfaceVarLight,
    onSurfaceVariant = CoralOnVarLight,
    outline = CoralOutlineLight,
    error = SignalError,
  )

private val GoldSandColorScheme =
  lightColorScheme(
    primary = GoldPrimaryLight,
    onPrimary = OnGoldPrimaryLight,
    primaryContainer = GoldContainerLight,
    onPrimaryContainer = OnGoldContainerLight,
    secondary = GoldSecondaryLight,
    onSecondary = OnGoldPrimaryLight,
    secondaryContainer = GoldContainerSecLight,
    onSecondaryContainer = OnGoldContainerSecLight,
    tertiary = SignalAmber,
    background = GoldBackgroundLight,
    onBackground = GoldOnSurfaceLight,
    surface = GoldSurfaceLight,
    onSurface = GoldOnSurfaceLight,
    surfaceVariant = GoldSurfaceVarLight,
    onSurfaceVariant = GoldOnVarLight,
    outline = GoldOutlineLight,
    error = SignalError,
  )

private val CrimsonNightColorScheme =
  darkColorScheme(
    primary = CrimsonPrimaryDark,
    onPrimary = OnCrimsonPrimaryDark,
    primaryContainer = CrimsonContainerDark,
    onPrimaryContainer = OnCrimsonContainerDark,
    secondary = CrimsonSecondaryDark,
    onSecondary = OnCrimsonPrimaryDark,
    secondaryContainer = CrimsonContainerSecDark,
    onSecondaryContainer = OnCrimsonContainerSecDark,
    tertiary = CyberSecondaryDark,
    background = CrimsonBackgroundDark,
    onBackground = CrimsonOnSurfaceDark,
    surface = CrimsonSurfaceDark,
    onSurface = CrimsonOnSurfaceDark,
    surfaceVariant = CrimsonSurfaceVarDark,
    onSurfaceVariant = CrimsonOnVarDark,
    outline = CrimsonOutlineDark,
    error = SignalError,
  )

private val OceanBreezeColorScheme =
  lightColorScheme(
    primary = OceanPrimaryLight,
    onPrimary = OnOceanPrimaryLight,
    primaryContainer = OceanContainerLight,
    onPrimaryContainer = OnOceanContainerLight,
    secondary = OceanSecondaryLight,
    onSecondary = OnOceanPrimaryLight,
    secondaryContainer = OceanContainerSecLight,
    onSecondaryContainer = OnOceanContainerSecLight,
    tertiary = CyanSecondaryLight,
    background = OceanBackgroundLight,
    onBackground = OceanOnSurfaceLight,
    surface = OceanSurfaceLight,
    onSurface = OceanOnSurfaceLight,
    surfaceVariant = OceanSurfaceVarLight,
    onSurfaceVariant = OceanOnVarLight,
    outline = OceanOutlineLight,
    error = SignalError,
  )

val WaslaThemesCatalog: List<WaslaThemeMeta> =
  listOf(
    WaslaThemeMeta(
      mode = WaslaThemeMode.LIGHT,
      labelRes = R.string.theme_light,
      isDark = false,
      primaryColor = CobaltPrimaryLight,
      secondaryColor = CyanSecondaryLight,
      backgroundColor = BackgroundLight,
      surfaceColor = SurfaceLight,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.DARK,
      labelRes = R.string.theme_dark,
      isDark = true,
      primaryColor = CobaltPrimaryDark,
      secondaryColor = CyanSecondaryDark,
      backgroundColor = BackgroundDark,
      surfaceColor = SurfaceDark,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.GREEN,
      labelRes = R.string.theme_green,
      isDark = false,
      primaryColor = EmeraldPrimaryGreen,
      secondaryColor = TealSecondaryGreen,
      backgroundColor = BackgroundGreen,
      surfaceColor = SurfaceGreen,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.FOREST_DARK,
      labelRes = R.string.theme_forest_dark,
      isDark = true,
      primaryColor = ForestPrimaryDark,
      secondaryColor = ForestSecondaryDark,
      backgroundColor = ForestBackgroundDark,
      surfaceColor = ForestSurfaceDark,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.ROYAL_VIOLET,
      labelRes = R.string.theme_royal_violet,
      isDark = false,
      primaryColor = VioletPrimaryLight,
      secondaryColor = VioletSecondaryLight,
      backgroundColor = VioletBackgroundLight,
      surfaceColor = VioletSurfaceLight,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.CYBER_NEON,
      labelRes = R.string.theme_cyber_neon,
      isDark = true,
      primaryColor = CyberPrimaryDark,
      secondaryColor = CyberSecondaryDark,
      backgroundColor = CyberBackgroundDark,
      surfaceColor = CyberSurfaceDark,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.SUNSET_CORAL,
      labelRes = R.string.theme_sunset_coral,
      isDark = false,
      primaryColor = CoralPrimaryLight,
      secondaryColor = CoralSecondaryLight,
      backgroundColor = CoralBackgroundLight,
      surfaceColor = CoralSurfaceLight,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.GOLD_SAND,
      labelRes = R.string.theme_gold_sand,
      isDark = false,
      primaryColor = GoldPrimaryLight,
      secondaryColor = GoldSecondaryLight,
      backgroundColor = GoldBackgroundLight,
      surfaceColor = GoldSurfaceLight,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.CRIMSON_NIGHT,
      labelRes = R.string.theme_crimson_night,
      isDark = true,
      primaryColor = CrimsonPrimaryDark,
      secondaryColor = CrimsonSecondaryDark,
      backgroundColor = CrimsonBackgroundDark,
      surfaceColor = CrimsonSurfaceDark,
    ),
    WaslaThemeMeta(
      mode = WaslaThemeMode.OCEAN_BREEZE,
      labelRes = R.string.theme_ocean_breeze,
      isDark = false,
      primaryColor = OceanPrimaryLight,
      secondaryColor = OceanSecondaryLight,
      backgroundColor = OceanBackgroundLight,
      surfaceColor = OceanSurfaceLight,
    ),
  )

fun colorSchemeForTheme(themeMode: WaslaThemeMode): ColorScheme =
  when (themeMode) {
    WaslaThemeMode.LIGHT -> LightColorScheme
    WaslaThemeMode.DARK -> DarkColorScheme
    WaslaThemeMode.GREEN -> GreenColorScheme
    WaslaThemeMode.FOREST_DARK -> ForestDarkColorScheme
    WaslaThemeMode.ROYAL_VIOLET -> RoyalVioletColorScheme
    WaslaThemeMode.CYBER_NEON -> CyberNeonColorScheme
    WaslaThemeMode.SUNSET_CORAL -> SunsetCoralColorScheme
    WaslaThemeMode.GOLD_SAND -> GoldSandColorScheme
    WaslaThemeMode.CRIMSON_NIGHT -> CrimsonNightColorScheme
    WaslaThemeMode.OCEAN_BREEZE -> OceanBreezeColorScheme
  }

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun BlueChatTheme(
  themeMode: WaslaThemeMode = WaslaThemeMode.LIGHT,
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = colorSchemeForTheme(themeMode),
    typography = AppTypography,
    shapes = AppShapes,
    content = content,
  )
}
