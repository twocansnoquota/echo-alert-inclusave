package com.inclusave.echoalert

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Clean Minimalist Opening Splash Screen for Inclusave.
 * - Zero extra copy: ONLY the pulsing Inclusave emblem + exact Inclusave™ / News • Safety • Learn wordmark & byline.
 * - Honors `reduced_motion` accessibility preference and supports instant tap-to-enter.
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
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(if (reducedMotion) 700L else 2200L)
        visible = false
        delay(if (reducedMotion) 60L else 320L)
        onFinished()
    }

    val pulseTransition = rememberInfiniteTransition(label = "inclusaveLogoPulse")
    val logoScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (reducedMotion) 1.0f else 1.095f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoScale"
    )
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = if (reducedMotion) 0.28f else 0.56f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = if (reducedMotion) 60 else 300))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF010308), Color(0xFF050B16), Color(0xFF010308))
                    )
                )
                .clickable {
                    visible = false
                    onFinished()
                },
            contentAlignment = Alignment.Center
        ) {
            // Soft radial ambient glow pulsing behind the Inclusave emblem
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.43f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0EA5E9).copy(alpha = glowAlpha),
                            Color(0xFF22D3EE).copy(alpha = glowAlpha * 0.35f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = size.minDimension * 0.46f
                    ),
                    center = c,
                    radius = size.minDimension * 0.46f
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(horizontal = 36.dp)
            ) {
                // Pulsing Official Inclusave 3-Figure Emblem
                Image(
                    painter = painterResource(id = R.drawable.logo_inclusave_mark),
                    contentDescription = "Inclusave Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(136.dp)
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                        }
                )

                // Exact Inclusave™ Wordmark & News • Safety • Learn Byline
                Image(
                    painter = painterResource(id = R.drawable.wordmark_inclusave_byline),
                    contentDescription = "Inclusave News Safety Learn",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .heightIn(min = 72.dp, max = 112.dp)
                )
            }
        }
    }
}
