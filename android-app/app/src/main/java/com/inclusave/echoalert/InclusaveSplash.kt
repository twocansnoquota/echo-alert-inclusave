package com.inclusave.echoalert

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Sleek Cinematic Opening Splash Sequence for Inclusave (v2.0.0-cinematic).
 * - Deep twilight navy canvas with luminous cyan/teal concentric radar pulse rings
 * - Active territory flag + native Sign Language badge + WCAG 2.2 AAA indicator
 * - Honors `reduced_motion` accessibility preference and allows instant tap-to-enter
 */
@Composable
fun InclusaveSplashOverlay(
    onFinished: () -> Unit
) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { LanguagePackManager.init(ctx) }
    val reducedMotion = remember {
        ctx.getSharedPreferences("inclusave_a11y_prefs", Context.MODE_PRIVATE)
            .getBoolean("reduced_motion", false)
    }
    val territory = LanguagePackManager.activeTerritory()
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(if (reducedMotion) 550L else 1550L)
        visible = false
        delay(if (reducedMotion) 50L else 280L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = if (reducedMotion) 40 else 260))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InclusaveDesignTokens.CanvasAmbientBrush)
                .clickable {
                    visible = false
                    onFinished()
                },
            contentAlignment = Alignment.Center
        ) {
            // Subtle concentric radar & twilight ambient rings
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.44f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x331AD1A8), Color(0x142CC8F2), Color.Transparent),
                        center = c,
                        radius = size.minDimension * 0.72f
                    ),
                    center = c,
                    radius = size.minDimension * 0.72f
                )
                listOf(0.20f, 0.34f, 0.48f, 0.62f).forEach { frac ->
                    drawCircle(
                        color = Color(0x1E2CC8F2),
                        radius = size.minDimension * frac,
                        center = c,
                        style = Stroke(width = 1.4f)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                // 4-Layer Glassmorphic Brand Emblem
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(InclusaveDesignTokens.AccentTeal, InclusaveDesignTokens.AccentCyan, InclusaveDesignTokens.AccentBlue)
                            )
                        )
                        .border(1.5.dp, Color(0x66FFFFFF), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "In",
                        color = InclusaveDesignTokens.TextInverse,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1.5).sp
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Inclusave",
                        color = InclusaveDesignTokens.TextPrimary,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp
                    )
                    Text(
                        text = "Precision Civic Media & Life-Safety",
                        color = InclusaveDesignTokens.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                // Active Territory & Sign Language Glass Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(InclusaveDesignTokens.SurfaceGlass)
                        .border(1.dp, InclusaveDesignTokens.SpecularCardBorderBrush, RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(InclusaveDesignTokens.AccentEmerald))
                    Text(
                        text = "${territory.flag} ${territory.signLangCode} · Echo Alert Ready · WCAG AAA",
                        color = InclusaveDesignTokens.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "v2.0.0-cinematic · Tap anywhere to enter",
                    color = InclusaveDesignTokens.TextTertiary,
                    fontSize = 10.5.sp
                )
            }
        }
    }
}
