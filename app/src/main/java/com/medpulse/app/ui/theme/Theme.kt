package com.medpulse.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val TealPrimary = Color(0xFF0D7377)
val TealSecondary = Color(0xFF14919B)
val TealContainerLight = Color(0xFFD6F2F3)
val TealOnContainerLight = Color(0xFF063B3D)

val CoralAlert = Color(0xFFD64545)
val CoralContainerLight = Color(0xFFFDE8E8)
val AmberCaution = Color(0xFFC97A16)
val AmberContainerLight = Color(0xFFFFF4E0)
val EmeraldTaken = Color(0xFF1B8A5A)
val EmeraldContainerLight = Color(0xFFE0F5EB)

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F4F4),
    onSecondaryContainer = Color(0xFF0A3D40),
    tertiary = Color(0xFF3E6B89),
    onTertiary = Color.White,
    background = Color(0xFFF6FAFA),
    onBackground = Color(0xFF102022),
    surface = Color.White,
    onSurface = Color(0xFF102022),
    surfaceVariant = Color(0xFFE8F0F1),
    onSurfaceVariant = Color(0xFF475A5C),
    outline = Color(0xFFBFD0D2),
    error = CoralAlert,
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF691212)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4FD1D5),
    onPrimary = Color(0xFF003739),
    primaryContainer = Color(0xFF094E52),
    onPrimaryContainer = Color(0xFFBDF4F6),
    secondary = Color(0xFF7AD8DC),
    onSecondary = Color(0xFF033638),
    secondaryContainer = Color(0xFF174548),
    onSecondaryContainer = Color(0xFFC7F2F4),
    tertiary = Color(0xFF9AC5E4),
    background = Color(0xFF0E1718),
    onBackground = Color(0xFFE3EEEE),
    surface = Color(0xFF152122),
    onSurface = Color(0xFFE3EEEE),
    surfaceVariant = Color(0xFF223234),
    onSurfaceVariant = Color(0xFFB3C7C9),
    outline = Color(0xFF3A4E50),
    error = Color(0xFFFF8989),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFDADA)
)

@Composable
fun MedPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
