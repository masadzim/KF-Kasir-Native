package id.thekebabfactory.kasir.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.thekebabfactory.kasir.R

val InterFamily = FontFamily(
    Font(R.font.inter, weight = FontWeight.Light),
    Font(R.font.inter, weight = FontWeight.Normal),
    Font(R.font.inter, weight = FontWeight.Medium),
    Font(R.font.inter, weight = FontWeight.SemiBold),
    Font(R.font.inter, weight = FontWeight.Bold),
    Font(R.font.inter, weight = FontWeight.ExtraBold),
    Font(R.font.inter, weight = FontWeight.Black)
)

val KfOrange = Color(0xFFFF6B00)
val KfOrangeLight = Color(0xFFFF7A1A)
val KfOrangeBase = Color(0xFFD35400)
val KfOrangeSoft = Color(0xFFFFF4ED)
val KfGreen = Color(0xFF10B981)
val KfGreenDark = Color(0xFF00AA5B)
val KfGreenBase = Color(0xFF006B3A)
val KfRed = Color(0xFFEF4444)
val KfRedLight = Color(0xFFF04438)
val KfRedBase = Color(0xFFB42318)
val KfBg = Color(0xFFF8F9FA)
val KfSurface = Color(0xFFFFFFFF)
val KfSurfaceMuted = Color(0xFFF8FAFC)
val KfInputBg = Color(0xFFF1F5F9)
val KfBorder = Color(0xFFE2E8F0)
val KfBorderDark = Color(0xFFCBD5E1)
val KfText = Color(0xFF1F2937)
val KfMuted = Color(0xFF64748B)
val KfMutedLight = Color(0xFF94A3B8)

private val LightColors = lightColorScheme(
    primary = KfOrange,
    onPrimary = Color.White,
    primaryContainer = KfOrangeSoft,
    onPrimaryContainer = Color(0xFF8A3A00),
    secondary = KfGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECFDF5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = Color(0xFF1F2937),
    onTertiary = Color.White,
    background = KfBg,
    onBackground = KfText,
    surface = KfSurface,
    onSurface = KfText,
    surfaceVariant = KfInputBg,
    onSurfaceVariant = KfMuted,
    outline = KfBorder,
    outlineVariant = KfBorder,
    error = KfRed,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFFB42318)
)

private val KfTypography = Typography(
    displayLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, color = KfText),
    displayMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = KfText),
    displaySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = KfText),
    headlineLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = KfText),
    headlineMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = KfText),
    headlineSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = KfText),
    titleLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = KfText),
    titleMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = KfText),
    titleSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = KfText),
    bodyLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = KfText),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = KfText),
    bodySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, color = KfMuted),
    labelLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

private val KfShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun KFKasirTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = KfTypography,
        shapes = KfShapes,
        content = content
    )
}
