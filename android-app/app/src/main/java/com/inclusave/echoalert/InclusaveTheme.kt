package com.inclusave.echoalert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * INC-DEV-MASTER-001 — Inclusave Cinematic Color-Graded Design System (Jetpack Compose).
 * - 4-Layer Surface Construction: Base Canvas -> Ambient Depth -> Translucent Glass -> 1px Specular Bevel
 * - Mathematically verified WCAG 2.2 AA/AAA contrast ratios (>= 7:1 primary/secondary, >= 3:1 interactive borders)
 * - 48dp minimum touch targets (SC 2.5.8) & high-contrast DHH caption safe zones
 */
object InclusaveDesignTokens {
    // --- Layer 1–3: Cinematic Dark-Navy Surface Hierarchy ---
    val BgCanvas = Color(0xFF0B1220)
    val SurfaceBase = Color(0xFF111B2E)
    val SurfaceElevated = Color(0xFF18263D)
    val SurfaceGlass = Color(0xD9111B2E)        // 85% translucent navy
    val SurfaceCaptionScrim = Color(0xE6070B14) // 90% cinema caption scrim
    val SurfaceActiveNav = Color(0xFF113740)

    // --- Layer 4: Borders & Specular Catchlights ---
    val BorderSubtle = Color(0x2994A3B8)        // 16% slate hairline
    val BorderDefault = Color(0xFF344B63)
    val BorderInteractive = Color(0xFF4C6B8A)   // 3.10:1 on SurfaceBase (WCAG 1.4.11)
    val BorderSpecularTop = Color(0x26F8FAFC)   // 15% luminous white top bevel
    val BorderFocus = Color(0xFF38BDF8)         // Cyan-500 focus ring (SC 2.4.13)

    // --- WCAG 2.2 AAA Text Hierarchy ---
    val TextPrimary = Color(0xFFF5F8FC)         // 16.16:1 on SurfaceBase (AAA)
    val TextSecondary = Color(0xFFB8C7D9)       // 10.01:1 on SurfaceBase (AAA)
    val TextTertiary = Color(0xFF93A8C0)        //  7.05:1 on SurfaceBase (AAA)
    val TextInverse = Color(0xFF06131D)         //  9.59:1+ on bright pills (AAA)
    val CaptionSpoken = Color(0xFFFFFFFF)       // 19.68:1 on CaptionScrim (AAA)
    val CaptionGloss = Color(0xFFFDE047)        // 14.93:1 on CaptionScrim (AAA)

    // --- Semantic Accents ---
    val AccentTeal = Color(0xFF1AD1A8)
    val AccentTealSurface = Color(0xFF0D3834)
    val AccentTealText = Color(0xFF5EEAD4)

    val AccentCyan = Color(0xFF2CC8F2)
    val AccentCyanSurface = Color(0xFF0D324A)

    val AccentBlue = Color(0xFF0A6FC2)          // 5.17:1 with White (AA)
    val AccentBlueBright = Color(0xFF60A5FA)

    val AccentPurple = Color(0xFFB398FF)
    val AccentPurpleSurface = Color(0xFF2A1C52)

    val AccentAmber = Color(0xFFFFB020)
    val AccentAmberSurface = Color(0xFF3D2608)
    val AccentAmberText = Color(0xFFFCD34D)

    val AccentEmerald = Color(0xFF22DE8E)
    val AccentEmeraldSurface = Color(0xFF0A3829)
    val AccentEmeraldText = Color(0xFF6EE7B7)

    val AccentRed = Color(0xFFDC2626)           // 4.83:1 with White (AA)
    val AccentRedBright = Color(0xFFF87171)
    val AccentRedSurface = Color(0xFF3F151D)
    val AccentRedText = Color(0xFFFCA5A5)

    // --- Cinematic Color-Graded Brushes ---
    val CanvasAmbientBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0D1A2F), Color(0xFF0B1220), Color(0xFF080E1A))
    )
    val GlassCardBrush = Brush.linearGradient(
        colors = listOf(Color(0xE618263D), Color(0xF0101A2C))
    )
    val SpecularCardBorderBrush = Brush.verticalGradient(
        colors = listOf(Color(0x3D7DD3FC), Color(0x1F94A3B8))
    )
    val EmergencyHeroBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF5B0C14), Color(0xFF250B14))
    )
    val CyanGlowDividerBrush = Brush.horizontalGradient(
        colors = listOf(AccentTeal, AccentCyan, AccentBlueBright)
    )

    // --- Ergonomics & Geometry (Rigid 8dp Grid) ---
    val MinTouchTarget = 48.dp
    val SosTouchTarget = 56.dp
    val RadiusInput = 8.dp
    val RadiusCard = 14.dp
    val RadiusPanel = 16.dp
}

/** 4-Layer Cinematic Glassmorphic Surface Modifier (Canvas -> Depth -> Translucent Fill -> 1px Specular Bevel). */
fun Modifier.inclusaveGlassCard(radius: Dp = InclusaveDesignTokens.RadiusCard): Modifier =
    this
        .clip(RoundedCornerShape(radius))
        .background(InclusaveDesignTokens.GlassCardBrush)
        .border(1.dp, InclusaveDesignTokens.SpecularCardBorderBrush, RoundedCornerShape(radius))

object InclusaveTypeStyles {
    val Display = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    )
    val H1 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.35).sp
    )
    val H2 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    )
    val H3 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.15).sp
    )
    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.5.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "cv05, cv11, ss01"
    )
    val DenseMenu = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    )
    val CaptionS = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    )
    val CaptionM = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    )
    val CaptionL = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    )
    val MicroBadge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
    val TabularTimecode = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum, zero"
    )
}

val InclusaveTypography = Typography(
    displaySmall = InclusaveTypeStyles.Display,
    headlineLarge = InclusaveTypeStyles.H1,
    headlineMedium = InclusaveTypeStyles.H2,
    headlineSmall = InclusaveTypeStyles.H3,
    titleMedium = InclusaveTypeStyles.CardTitle,
    bodyLarge = InclusaveTypeStyles.Body,
    bodyMedium = InclusaveTypeStyles.DenseMenu,
    labelLarge = InclusaveTypeStyles.CardTitle,
    labelMedium = InclusaveTypeStyles.TabularTimecode,
    labelSmall = InclusaveTypeStyles.MicroBadge
)

val InclusaveDarkColorScheme = darkColorScheme(
    primary = InclusaveDesignTokens.AccentBlue,
    onPrimary = Color.White,
    primaryContainer = InclusaveDesignTokens.SurfaceElevated,
    onPrimaryContainer = InclusaveDesignTokens.TextPrimary,
    secondary = InclusaveDesignTokens.AccentTeal,
    onSecondary = InclusaveDesignTokens.TextInverse,
    tertiary = InclusaveDesignTokens.AccentCyan,
    onTertiary = InclusaveDesignTokens.TextInverse,
    background = InclusaveDesignTokens.BgCanvas,
    onBackground = InclusaveDesignTokens.TextPrimary,
    surface = InclusaveDesignTokens.SurfaceBase,
    onSurface = InclusaveDesignTokens.TextPrimary,
    surfaceVariant = InclusaveDesignTokens.SurfaceElevated,
    onSurfaceVariant = InclusaveDesignTokens.TextSecondary,
    outline = InclusaveDesignTokens.BorderInteractive,
    outlineVariant = InclusaveDesignTokens.BorderSubtle,
    error = InclusaveDesignTokens.AccentRed,
    onError = Color.White,
    errorContainer = InclusaveDesignTokens.AccentRedSurface,
    onErrorContainer = InclusaveDesignTokens.AccentRedText
)

/**
 * Codified Inclusave Campaign Theme — Luminous Purple-Glass Specification
 * Reusable across Build TTSL Campaigns (Steps 1–12) and community participation surfaces.
 */
object InclusaveCampaignTheme {
    val Stop0 = Color(0xFF8420CF)
    val Stop35 = Color(0xFF6413AB)
    val Stop70 = Color(0xFF3D096E)
    val Stop100 = Color(0xFF220747)

    val OuterRimLavender = Color(0xFFD7A5FF)
    val InnerHighlight = Color(0x40FFFFFF)
    val RecessedEdge = Color(0x731E0041)

    val CapsuleBg = Color(0xFFD6A4F5)
    val CapsuleText = Color(0xFF301052)

    val HeadlineColor = Color(0xFFF8F5FF)
    val BodyColor = Color(0xFFF5EEFF)

    val PurpleGlassBrush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Stop0.copy(alpha = 0.88f),
            0.35f to Stop35.copy(alpha = 0.88f),
            0.70f to Stop70.copy(alpha = 0.90f),
            1.00f to Stop100.copy(alpha = 0.92f)
        )
    )

    val BeveledRimBrush = Brush.linearGradient(
        colors = listOf(OuterRimLavender, Color(0x99A855F7), Color(0xCC6B21A8))
    )

    val HeadlineStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.45).sp,
        color = HeadlineColor
    )

    val ButtonTitleStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.5.sp,
        lineHeight = 17.sp,
        letterSpacing = (-0.25).sp,
        color = HeadlineColor
    )

    val BodyStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.5.sp,
        color = BodyColor
    )
}

fun Modifier.inclusavePurpleGlassSurface(radius: Dp = 20.dp): Modifier =
    this
        .clip(RoundedCornerShape(radius))
        .background(InclusaveCampaignTheme.PurpleGlassBrush)
        .border(1.8.dp, InclusaveCampaignTheme.BeveledRimBrush, RoundedCornerShape(radius))
