package app.cribbagecoach.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cribbagecoach.R
import app.cribbagecoach.session.Look

val LocalLook = staticCompositionLocalOf { Look.CUTE }

/** The colors of the look in use. */
val palette: Palette
    @Composable @ReadOnlyComposable get() = LocalLook.current.palette

@OptIn(ExperimentalTextApi::class)
private val Rounded = FontFamily(
    Font(
        R.font.fredoka,
        FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.SemiBold.weight)),
    ),
)

/** For headings and for the ranks on cards. */
val Look.headingStyle: TextStyle
    get() = when (this) {
        Look.CUTE -> TextStyle(fontFamily = Rounded, fontWeight = FontWeight.SemiBold)
        Look.CLASSIC -> TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
    }

private fun typography(heading: TextStyle) = Typography().run {
    copy(
        displaySmall = heading.copy(fontSize = 38.sp, lineHeight = 42.sp),
        headlineSmall = heading.copy(fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = heading.copy(fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = heading.copy(fontSize = 17.sp, lineHeight = 23.sp),
        bodyLarge = bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
        labelLarge = labelLarge.copy(fontSize = 16.sp),
    )
}

private fun Palette.colorScheme() = (if (isLight) lightColorScheme() else darkColorScheme()).copy(
    primary = action,
    onPrimary = onAction,
    primaryContainer = raised,
    onPrimaryContainer = onTable,
    secondary = computer,
    onSecondary = onPeg,
    secondaryContainer = raised,
    onSecondaryContainer = onTable,
    background = table,
    onBackground = onTable,
    surface = table,
    onSurface = onTable,
    surfaceVariant = raised,
    onSurfaceVariant = onTableSoft,
    surfaceContainerHigh = raised,
    surfaceContainerHighest = raised,
    outline = outline,
    outlineVariant = outlineFaint,
)

@Composable
fun CribbageTheme(look: Look, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLook provides look) {
        MaterialTheme(
            colorScheme = look.palette.colorScheme(),
            typography = typography(look.headingStyle),
            shapes = Shapes(medium = RoundedCornerShape(if (look == Look.CUTE) 20.dp else 12.dp)),
            content = content,
        )
    }
}
