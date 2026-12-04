package com.scd.android

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val InterBase = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    Font(R.font.inter_black, FontWeight.Black),
)

val Mono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

val Inter: FontFamily get() = ThemeFonts.family ?: InterBase

val EaseApple = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Immutable
data class GlassPalette(
    val dark: Boolean,
    val bg: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val fillTop: Color,
    val fillMid: Color,
    val fillBottom: Color,
    val border: Color,
    val borderHi: Color,
    val sheen: Color,
    val scrim: Color,
    val accent: Color,
    val accentHover: Color,
    val glow: Color,
    val glowStrong: Color,
    val onAccent: Color,
    val accent2: Color = accent,
    val gradient: Boolean = false,
    val bgColors: List<Color>? = null,
)

fun GlassPalette.accentBrush(): Brush =
    if (gradient) Brush.horizontalGradient(listOf(accent, accent2)) else SolidColor(accent)

fun GlassPalette.accentFill(): Brush =
    if (gradient) Brush.linearGradient(listOf(accent, accent2)) else Brush.verticalGradient(listOf(accentHover, accent))

fun GlassPalette.bgBrush(): Brush {
    val c = bgColors
    return when {
        c == null -> SolidColor(bg)
        c.size > 1 -> Brush.linearGradient(c)
        else -> SolidColor(c[0])
    }
}

fun glassPalette(
    dark: Boolean,
    accent: Color,
    accent2: Color? = null,
    textColor: Color? = null,
    bgColors: List<Color>? = null,
): GlassPalette {
    val hover = lerp(accent, Color.White, 0.08f)
    val second = accent2 ?: accent
    val onAccent = if (lerp(accent, second, 0.5f).luminance() > 0.6f) Color.Black else Color.White
    val base = if (dark) {
        GlassPalette(
            dark = true,
            bg = Color(0xFF061B2B),
            bgColors = listOf(Color(0xFF08283D), Color(0xFF07516A), Color(0xFF073A48)),
            text = Color(0xFFF0FBFF).copy(alpha = 0.96f),
            text2 = Color(0xFFB8DCEB).copy(alpha = 0.72f),
            text3 = Color(0xFF9BC8DA).copy(alpha = 0.46f),
            fillTop = Color(0xFFB8F0FF).copy(alpha = 0.16f),
            fillMid = Color(0xFF75D9ED).copy(alpha = 0.055f),
            fillBottom = Color(0xFF58D9C5).copy(alpha = 0.10f),
            border = Color(0xFF8CE5F5).copy(alpha = 0.20f),
            borderHi = Color.White.copy(alpha = 0.30f),
            sheen = Color.White.copy(alpha = 0.62f),
            scrim = Color(0xE6092638),
            accent = accent,
            accentHover = hover,
            glow = accent.copy(alpha = 0.20f),
            glowStrong = accent.copy(alpha = 0.42f),
            onAccent = onAccent,
        )
    } else {
        GlassPalette(
            dark = false,
            bg = Color(0xFFDDF4FB),
            bgColors = listOf(Color(0xFFBDEBFA), Color(0xFFD9F6F5), Color(0xFFE7F8D9)),
            text = Color(0xFF092C43),
            text2 = Color(0xFF315D70).copy(alpha = 0.82f),
            text3 = Color(0xFF47788A).copy(alpha = 0.58f),
            fillTop = Color.White.copy(alpha = 0.82f),
            fillMid = Color(0xFFE8FCFF).copy(alpha = 0.56f),
            fillBottom = Color(0xFFB9F0E7).copy(alpha = 0.52f),
            border = Color(0xFF55AFCB).copy(alpha = 0.22f),
            borderHi = Color.White.copy(alpha = 0.92f),
            sheen = Color.White.copy(alpha = 0.98f),
            scrim = Color(0xF2EAFBFF),
            accent = accent,
            accentHover = hover,
            glow = accent.copy(alpha = 0.16f),
            glowStrong = accent.copy(alpha = 0.30f),
            onAccent = onAccent,
        )
    }
    var p = base.copy(accent2 = second, gradient = accent2 != null && accent2 != accent)
    if (textColor != null) {
        p = p.copy(text = textColor.copy(alpha = 0.94f), text2 = textColor.copy(alpha = 0.62f), text3 = textColor.copy(alpha = 0.32f))
    }
    if (bgColors != null && bgColors.isNotEmpty()) {
        p = p.copy(bg = bgColors.first(), bgColors = bgColors)
    }
    return p
}

enum class FxMode(val key: String) { Max("max"), Balance("balance"), Light("light"), Off("off") }

@Immutable
data class Fx(val mode: FxMode) {
    val blur: Boolean get() = mode != FxMode.Light && mode != FxMode.Off && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurScale: Float get() = if (mode == FxMode.Max) 1f else 0.5f
    val orbs: Int get() = when (mode) {
        FxMode.Max -> 3
        FxMode.Balance -> 2
        FxMode.Light -> 2
        FxMode.Off -> 0
    }
    val drift: Boolean get() = mode != FxMode.Light && mode != FxMode.Off
    val twinkle: Boolean get() = mode == FxMode.Max
    val pulse: Boolean get() = mode == FxMode.Max
    val reflection: Boolean get() = mode != FxMode.Off
    val idle: Boolean get() = mode != FxMode.Light && mode != FxMode.Off
    val stars: Boolean get() = mode != FxMode.Off
}

fun defaultFxMode(context: Context): FxMode {
    val lowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || lowRam) FxMode.Light else FxMode.Max
}

fun resolveFxMode(context: Context): FxMode =
    FxMode.entries.firstOrNull { it.key == Prefs.effects } ?: defaultFxMode(context)

val LocalGlass = staticCompositionLocalOf { glassPalette(true, Color(0xFF00BFA5), Color(0xFF38D9C8)) }
val LocalFx = staticCompositionLocalOf { Fx(FxMode.Light) }

@Composable
fun glassIsDark(): Boolean = when (Prefs.theme) {
    "dark", "burgundy" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

private fun Typography.inter(): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = Inter),
    displayMedium = displayMedium.copy(fontFamily = Inter),
    displaySmall = displaySmall.copy(fontFamily = Inter),
    headlineLarge = headlineLarge.copy(fontFamily = Inter, fontWeight = FontWeight.Black),
    headlineMedium = headlineMedium.copy(fontFamily = Inter, fontWeight = FontWeight.Black),
    headlineSmall = headlineSmall.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold),
    titleLarge = titleLarge.copy(fontFamily = Inter, fontWeight = FontWeight.ExtraBold),
    titleMedium = titleMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    titleSmall = titleSmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    bodyLarge = bodyLarge.copy(fontFamily = Inter),
    bodyMedium = bodyMedium.copy(fontFamily = Inter),
    bodySmall = bodySmall.copy(fontFamily = Inter),
    labelLarge = labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    labelMedium = labelMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
    labelSmall = labelSmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
)

object GlassType {
    val hero: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 34.sp, letterSpacing = (-0.045).em)
    val title: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Black, fontSize = 27.sp, lineHeight = 30.sp, letterSpacing = (-0.035).em)
    val section: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em)
    val rowTitle: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp, letterSpacing = (-0.01).em)
    val body: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val small: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp)
    val eyebrow: TextStyle get() = TextStyle(fontFamily = Inter, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp, letterSpacing = 0.22.em)
    val mono: TextStyle get() = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, letterSpacing = 0.02.em)
}

@Composable
fun GlassTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val burgundy = Prefs.theme == "burgundy"
    val dark = glassIsDark()
    val accent = if (burgundy) Color(0xFFC45B7A) else Color(Prefs.accent)
    val accent2: Color? = if (burgundy) Color(0xFFF3A6B8) else Color(0xFF00BFA5)
    val textColor = Prefs.textColor.takeIf { it != 0 }?.let { Color(it) }
    val bgKey = Prefs.bgColor1 to Prefs.bgColor2
    val palette = remember(dark, burgundy, accent, accent2, textColor, bgKey) {
        val custom = customBackground(dark)
        val background = custom ?: if (burgundy) listOf(Color(0xFF24111D), Color(0xFF4B2034), Color(0xFF301525)) else null
        val base = glassPalette(dark, accent, accent2, textColor, background)
        if (burgundy) base.copy(
            fillTop = Color(0xFFFFD8E4).copy(alpha = 0.15f),
            fillMid = Color(0xFFB65A78).copy(alpha = 0.075f),
            fillBottom = Color(0xFF5B1D36).copy(alpha = 0.20f),
            border = Color(0xFFFFB7C8).copy(alpha = 0.24f),
            borderHi = Color(0xFFFFE6EC).copy(alpha = 0.38f),
            sheen = Color(0xFFFFE6EC).copy(alpha = 0.72f),
            scrim = Color(0xF02B101C),
        ) else base
    }
    val fx = remember(Prefs.effects) { Fx(resolveFxMode(context)) }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = accent,
        secondary = accent,
        onPrimary = palette.onAccent,
        background = palette.bg,
        primaryContainer = palette.glowStrong,
        onPrimaryContainer = palette.text,
        surface = when { burgundy -> Color(0xFF321827); dark -> Color(0xFF123044); else -> Color(0xFFF4FCFF) },
        surfaceVariant = when { burgundy -> Color(0xFF4A2537); dark -> Color(0xFF1A4052); else -> Color(0xFFDDF2F7) },
        onBackground = palette.text,
        onSurface = palette.text,
        onSurfaceVariant = palette.text2,
        outline = palette.borderHi,
        outlineVariant = palette.border,
        error = Color(0xFFFF5A5F),
        onError = Color.White,
        errorContainer = Color(0xFFFF5A5F).copy(alpha = 0.18f),
        onErrorContainer = palette.text,
    )
    MaterialTheme(colorScheme = scheme, typography = remember(ThemeFonts.family) { Typography().inter() }) {
        CompositionLocalProvider(
            LocalGlass provides palette,
            LocalFx provides fx,
            LocalDialogSkin provides GlassDialogSkin,
            androidx.compose.material3.LocalContentColor provides palette.text,
            content = content,
        )
    }
}
