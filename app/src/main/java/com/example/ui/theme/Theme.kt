package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DarkSurveyTeal,
    onPrimary = DarkOnSurveyTeal,
    primaryContainer = DarkSurveyTealContainer,
    onPrimaryContainer = DarkOnSurveyTealContainer,
    secondary = DarkSurveyAmber,
    onSecondary = DarkOnSurveyAmber,
    secondaryContainer = DarkSurveyAmberContainer,
    onSecondaryContainer = DarkOnSurveyAmberContainer,
    tertiary = DarkTopoSlate,
    onTertiary = DarkOnTopoSlate,
    tertiaryContainer = DarkTopoSlateContainer,
    onTertiaryContainer = DarkOnTopoSlateContainer,
    background = DarkTopoBackground,
    onBackground = DarkTopoOnBackground,
    surface = DarkTopoSurface,
    onSurface = DarkTopoOnSurface,
    surfaceVariant = DarkTopoSurfaceVariant,
    onSurfaceVariant = DarkTopoOnSurfaceVariant,
    surfaceContainer = DarkTopoSurfaceContainer,
    surfaceContainerHigh = DarkTopoSurfaceContainerHigh,
    outline = DarkTopoOutline,
    error = SurveyError,
    onError = OnSurveyError,
    errorContainer = SurveyErrorContainer,
    onErrorContainer = OnSurveyErrorContainer
)

private val LightColorScheme = lightColorScheme(
    primary = SurveyTeal,
    onPrimary = OnSurveyTeal,
    primaryContainer = SurveyTealContainer,
    onPrimaryContainer = OnSurveyTealContainer,
    secondary = SurveyAmber,
    onSecondary = OnSurveyAmber,
    secondaryContainer = SurveyAmberContainer,
    onSecondaryContainer = OnSurveyAmberContainer,
    tertiary = TopoSlate,
    onTertiary = OnTopoSlate,
    tertiaryContainer = TopoSlateContainer,
    onTertiaryContainer = OnTopoSlateContainer,
    background = TopoBackground,
    onBackground = TopoOnBackground,
    surface = TopoSurface,
    onSurface = TopoOnSurface,
    surfaceVariant = TopoSurfaceVariant,
    onSurfaceVariant = TopoOnSurfaceVariant,
    surfaceContainerLow = TopoSurfaceContainerLow,
    surfaceContainer = TopoSurfaceContainer,
    surfaceContainerHigh = TopoSurfaceContainerHigh,
    outline = TopoOutline,
    outlineVariant = TopoOutlineVariant,
    error = SurveyError,
    onError = OnSurveyError,
    errorContainer = SurveyErrorContainer,
    onErrorContainer = OnSurveyErrorContainer
)

val SurveyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BanDoKhaoSatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SurveyShapes,
        content = content
    )
}
