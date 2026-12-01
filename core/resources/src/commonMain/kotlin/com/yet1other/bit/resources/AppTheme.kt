package com.yet1other.bit.resources

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The brand palette: change these and every screen follows. */
object AppColors {
    val Primary = Color(0xFF3D5AFE)
    val PrimaryDark = Color(0xFF8C9EFF)
}

private val LightColors = lightColorScheme(primary = AppColors.Primary)
private val DarkColors = darkColorScheme(primary = AppColors.PrimaryDark)

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}

/** True inside a dark [AppTheme]. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** A container colour and its content colour. */
data class IdentityColor(val container: Color, val onContainer: Color)

/**
 * The identity palette of the design (`theme/identity.css`, approved app tokens): 8 hues 45° apart, tone 80/10
 * in light, 30/90 in dark. Index = first fingerprint byte mod 8, so a person has the same colour on every phone.
 */
object IdentityColors {
    private val light = listOf(
        IdentityColor(Color(0xFFFFB2BC), Color(0xFF3B0714)),
        IdentityColor(Color(0xFFFFB783), Color(0xFF301400)),
        IdentityColor(Color(0xFFD9C76F), Color(0xFF211B00)),
        IdentityColor(Color(0xFFA2D399), Color(0xFF002203)),
        IdentityColor(Color(0xFF81D5CD), Color(0xFF00201E)),
        IdentityColor(Color(0xFF90CEF4), Color(0xFF001E2C)),
        IdentityColor(Color(0xFFBCC3FF), Color(0xFF0D154B)),
        IdentityColor(Color(0xFFE9B5EF), Color(0xFF300A39)),
    )
    private val dark = listOf(
        IdentityColor(Color(0xFF72333E), Color(0xFFFFD9DD)),
        IdentityColor(Color(0xFF6D390B), Color(0xFFFFDCC5)),
        IdentityColor(Color(0xFF524700), Color(0xFFF6E388)),
        IdentityColor(Color(0xFF255023), Color(0xFFBDF0B3)),
        IdentityColor(Color(0xFF00504B), Color(0xFF9DF2E9)),
        IdentityColor(Color(0xFF004C69), Color(0xFFC4E7FF)),
        IdentityColor(Color(0xFF3B4279), Color(0xFFDFE0FF)),
        IdentityColor(Color(0xFF603768), Color(0xFFFDD6FF)),
    )

    fun of(index: Int, dark: Boolean): IdentityColor = (if (dark) this.dark else light)[index.mod(8)]
}
