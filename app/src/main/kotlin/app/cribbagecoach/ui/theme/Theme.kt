package app.cribbagecoach.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cribbagecoach.R

@OptIn(ExperimentalTextApi::class)
private val Rounded = FontFamily(
    Font(
        R.font.fredoka,
        FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(FontWeight.SemiBold.weight)),
    ),
)

/** For headings and for the ranks on cards. */
val HeadingStyle = TextStyle(fontFamily = Rounded, fontWeight = FontWeight.SemiBold)

private val TextStyles = Typography().run {
    copy(
        displaySmall = HeadingStyle.copy(fontSize = 38.sp, lineHeight = 42.sp),
        headlineSmall = HeadingStyle.copy(fontSize = 24.sp, lineHeight = 30.sp),
        titleLarge = HeadingStyle.copy(fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = HeadingStyle.copy(fontSize = 17.sp, lineHeight = 23.sp),
        bodyLarge = bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
        labelLarge = labelLarge.copy(fontSize = 16.sp),
    )
}

private val Colors = with(Palette) {
    lightColorScheme(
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
}

@Composable
fun CribbageTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = TextStyles,
        shapes = Shapes(medium = RoundedCornerShape(20.dp)),
        content = content,
    )
}
