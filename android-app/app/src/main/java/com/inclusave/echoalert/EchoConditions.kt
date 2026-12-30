package com.inclusave.echoalert

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A condition the newsroom (CMS) has switched on: weather (rain, wind, lightning, hot spell, Saharan dust),
 * traffic or utilities. Each one appears as its own animated icon in the header, between the logo and the
 * search icon, and is hidden until the CMS triggers it. Red is never used here: red is for emergency alerts.
 */
data class ConditionAlert(
    val key: String,
    val label: String,
    val detail: String = "",
    val updated: String = ""
)

object EchoConditions {
    fun defaultLabel(key: String): String = when (key) {
        "rain" -> "Heavy rain"
        "wind" -> "Strong winds"
        "lightning" -> "Lightning"
        "heat" -> "Hot spell"
        "dust" -> "Saharan dust"
        "traffic" -> "Traffic and roads"
        "utilities" -> "Utilities"
        else -> key
    }

    fun tint(key: String): Color = when (key) {
        "rain" -> Color(0xFF7DD3FC)
        "wind" -> Color(0xFFCBD5E1)
        "lightning" -> Color(0xFFFACC15)
        "heat" -> Color(0xFFFBBF24)
        "dust" -> Color(0xFFE9C46A)
        "traffic" -> Color(0xFFFB923C)
        else -> Color(0xFF38BDF8)
    }
}

/** Respects the phone's "remove animations" setting. */
@Composable
fun rememberMotionAllowed(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        try {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        } catch (_: Exception) {
            true
        }
    }
}

private fun DrawScope.drawCloud(color: Color, cx: Float, cy: Float, s: Float) {
    drawCircle(color, radius = s * 0.20f, center = Offset(cx - s * 0.22f, cy + s * 0.04f))
    drawCircle(color, radius = s * 0.27f, center = Offset(cx + s * 0.02f, cy - s * 0.06f))
    drawCircle(color, radius = s * 0.18f, center = Offset(cx + s * 0.28f, cy + s * 0.06f))
    drawRoundRect(
        color = color,
        topLeft = Offset(cx - s * 0.42f, cy + s * 0.04f),
        size = Size(s * 0.88f, s * 0.2f),
        cornerRadius = CornerRadius(s * 0.1f, s * 0.1f)
    )
}

/** Small animated pictogram. Motion is slow and smooth: nothing flashes or strobes. */
@Composable
fun ConditionIcon(key: String, modifier: Modifier = Modifier.size(24.dp)) {
    val motionOk = rememberMotionAllowed()
    val transition = rememberInfiniteTransition(label = "condition")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (key == "heat") 8000 else 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "condition-phase"
    )
    val p = if (motionOk) t else 0.35f
    val wave = (sin((p * 2f * PI).toFloat()) + 1f) / 2f
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (key) {
            "rain" -> {
                drawCloud(Color(0xFFBAE6FD), w * 0.5f, h * 0.34f, w * 0.9f)
                for (i in 0 until 3) {
                    val f = (p + i * 0.33f) % 1f
                    val x = w * (0.30f + 0.2f * i)
                    val y = h * (0.62f + 0.3f * f)
                    drawLine(Color(0xFF38BDF8), Offset(x, y), Offset(x - w * 0.04f, y + h * 0.12f), strokeWidth = w * 0.08f, cap = StrokeCap.Round, alpha = 1f - f * 0.6f)
                }
            }
            "wind" -> {
                for (i in 0 until 3) {
                    val y = h * (0.28f + 0.22f * i)
                    val off = sin(((p + i * 0.3f) * 2f * PI).toFloat()) * w * 0.06f
                    val endX = w * (0.62f - i * 0.04f) + off
                    drawLine(Color(0xFFE2E8F0), Offset(w * 0.12f + off, y), Offset(endX, y), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
                    drawArc(
                        color = Color(0xFFE2E8F0),
                        startAngle = -90f,
                        sweepAngle = 200f,
                        useCenter = false,
                        topLeft = Offset(endX - w * 0.04f, y - w * 0.1f),
                        size = Size(w * 0.2f, w * 0.2f),
                        style = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
                    )
                }
            }
            "lightning" -> {
                drawCloud(Color(0xFF94A3B8), w * 0.5f, h * 0.34f, w * 0.9f)
                val bolt = Path().apply {
                    moveTo(w * 0.56f, h * 0.46f)
                    lineTo(w * 0.36f, h * 0.74f)
                    lineTo(w * 0.50f, h * 0.74f)
                    lineTo(w * 0.42f, h * 0.98f)
                    lineTo(w * 0.70f, h * 0.62f)
                    lineTo(w * 0.55f, h * 0.62f)
                    close()
                }
                drawPath(bolt, Color(0xFFFACC15), alpha = 0.45f + 0.55f * wave)
            }
            "heat" -> {
                drawCircle(Color(0xFFFBBF24), radius = w * 0.2f, center = Offset(w / 2f, h / 2f))
                rotate(degrees = p * 360f, pivot = Offset(w / 2f, h / 2f)) {
                    for (i in 0 until 8) {
                        val ang = (i * 45f) * (PI.toFloat() / 180f)
                        val r1 = w * 0.3f
                        val r2 = w * (0.40f + 0.05f * wave)
                        drawLine(
                            Color(0xFFFBBF24),
                            Offset(w / 2f + cos(ang) * r1, h / 2f + sin(ang) * r1),
                            Offset(w / 2f + cos(ang) * r2, h / 2f + sin(ang) * r2),
                            strokeWidth = w * 0.08f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            "dust" -> {
                for (i in 0 until 9) {
                    val x = w * ((i * 0.137f + p * 0.6f) % 1f)
                    val y = h * (0.18f + ((i * 0.23f) % 0.64f)) + sin(((p + i * 0.17f) * 2f * PI).toFloat()) * h * 0.03f
                    drawCircle(Color(0xFFE9C46A), radius = w * (0.04f + 0.02f * (i % 3)), center = Offset(x, y), alpha = 0.55f + 0.05f * (i % 4))
                }
                drawLine(Color(0x80E9C46A), Offset(w * 0.08f, h * 0.84f), Offset(w * 0.92f, h * 0.84f), strokeWidth = w * 0.07f, cap = StrokeCap.Round)
            }
            "traffic" -> {
                val cone = Path().apply {
                    moveTo(w * 0.5f, h * 0.1f)
                    lineTo(w * 0.8f, h * 0.82f)
                    lineTo(w * 0.2f, h * 0.82f)
                    close()
                }
                drawPath(cone, Color(0xFFFB923C), alpha = 0.7f + 0.3f * wave)
                drawLine(Color.White, Offset(w * 0.37f, h * 0.5f), Offset(w * 0.63f, h * 0.5f), strokeWidth = w * 0.08f)
                drawLine(Color.White, Offset(w * 0.31f, h * 0.66f), Offset(w * 0.69f, h * 0.66f), strokeWidth = w * 0.08f)
                drawRoundRect(
                    color = Color(0xFFFB923C),
                    topLeft = Offset(w * 0.12f, h * 0.84f),
                    size = Size(w * 0.76f, h * 0.1f),
                    cornerRadius = CornerRadius(h * 0.05f, h * 0.05f)
                )
            }
            else -> {
                // Utilities: a plug
                val c = Color(0xFF38BDF8)
                val a = 0.75f + 0.25f * wave
                drawLine(c, Offset(w * 0.36f, h * 0.06f), Offset(w * 0.36f, h * 0.32f), strokeWidth = w * 0.11f, cap = StrokeCap.Round, alpha = a)
                drawLine(c, Offset(w * 0.64f, h * 0.06f), Offset(w * 0.64f, h * 0.32f), strokeWidth = w * 0.11f, cap = StrokeCap.Round, alpha = a)
                drawRoundRect(
                    color = c,
                    topLeft = Offset(w * 0.2f, h * 0.3f),
                    size = Size(w * 0.6f, h * 0.34f),
                    cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
                    alpha = a
                )
                drawLine(c, Offset(w * 0.5f, h * 0.62f), Offset(w * 0.5f, h * 0.95f), strokeWidth = w * 0.11f, cap = StrokeCap.Round, alpha = a)
            }
        }
    }
}

/** Header icons for the conditions the CMS has switched on. Draws nothing when none are active. */
@Composable
fun ConditionIconRow(conditions: List<ConditionAlert>, onTap: (ConditionAlert) -> Unit) {
    if (conditions.isEmpty()) return
    Row(
        modifier = Modifier.padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        conditions.take(3).forEach { c ->
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0D2238))
                    .border(1.5.dp, EchoConditions.tint(c.key), CircleShape)
                    .clickable { onTap(c) }
                    .semantics { contentDescription = c.label + " alert. Tap for details." },
                contentAlignment = Alignment.Center
            ) {
                ConditionIcon(c.key, Modifier.size(24.dp))
            }
        }
        if (conditions.size > 3) {
            Text("+" + (conditions.size - 3), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * The Network Clear section: a slim collapsed strip on the border just under the header.
 * It only exists while the CMS has an emergency asserted. Tap to expand or collapse.
 */
@Composable
fun NetworkClearStrip(label: String, expanded: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF0B1A2C))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 24.dp)
                .clickable(onClick = onToggle)
                .semantics { contentDescription = label + (if (expanded) ". Tap to collapse." else ". Tap to expand.") }
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Color(0xFF60A5FA)))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.width(6.dp))
            Text(if (expanded) "▴" else "▾", color = Color(0xFF7DD3FC), fontSize = 12.sp)
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) { content() }
        }
    }
}
