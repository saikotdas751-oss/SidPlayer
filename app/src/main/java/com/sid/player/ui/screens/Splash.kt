package com.sid.player.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sid.player.ui.theme.DisplayFont
import com.sid.player.ui.theme.SidColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Cinematic opening: black -> thin red line -> line opens into a waveform -> logo reveals with glow
 * -> tagline -> subtle loader -> hand over to Home.
 *
 * [ready] is true once the app really has what Home needs (settings loaded). The sequence is short (~2.3s)
 * and never holds the user on a fake loader: if the app is not ready yet the loader reflects real waiting,
 * and with reduced motion the splash is a brief static brand card.
 */
@Composable
fun SplashScreen(reducedMotion: Boolean, ready: Boolean, onFinished: () -> Unit) {
    val line = remember { Animatable(0f) }      // thin line grows from the centre
    val wave = remember { Animatable(0f) }      // line expands into a waveform
    val logo = remember { Animatable(0f) }      // wordmark reveal
    val tag = remember { Animatable(0f) }       // tagline
    val out = remember { Animatable(1f) }       // fade-out to Home
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    var sequenceDone by remember { mutableStateOf(false) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            line.snapTo(1f); wave.snapTo(0f); logo.snapTo(1f); tag.snapTo(1f)
            kotlinx.coroutines.delay(500)
        } else {
            coroutineScope {
                launch { line.animateTo(1f, tween(450, easing = ease)) }
                kotlinx.coroutines.delay(350)
                launch { wave.animateTo(1f, tween(900, easing = ease)) }
                kotlinx.coroutines.delay(450)
                launch { logo.animateTo(1f, tween(650, easing = ease)) }
                kotlinx.coroutines.delay(350)
                launch { tag.animateTo(1f, tween(500, easing = ease)) }
            }
            kotlinx.coroutines.delay(300)
        }
        sequenceDone = true
    }

    LaunchedEffect(sequenceDone, ready) {
        if (sequenceDone && ready) {
            out.animateTo(0f, tween(if (reducedMotion) 1 else 350))
            onFinished()
        }
    }

    val infinite = rememberInfiniteTransition(label = "splashLoop")
    val phase by infinite.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val loader by infinite.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "loader",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(SidColors.Background)
            .alpha(out.value),
        contentAlignment = Alignment.Center,
    ) {
        // Light line -> waveform
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            val cy = size.height / 2
            val halfW = size.width / 2 * line.value
            // thin line
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, SidColors.Red, Color.Transparent),
                    startX = size.width / 2 - halfW, endX = size.width / 2 + halfW,
                ),
                topLeft = Offset(size.width / 2 - halfW, cy - 1.dp.toPx()),
                size = Size(halfW * 2, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
            // waveform bars rising out of the line
            val n = 41
            val gap = 4.dp.toPx()
            val bw = ((size.width * 0.9f) - gap * (n - 1)) / n
            val left = (size.width - (bw * n + gap * (n - 1))) / 2
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val envelope = 1f - abs(t - 0.5f) * 2f            // taller in the middle
                val motion = 0.55f + 0.45f * sin(phase + i * 0.55f)
                val h = (size.height * 0.46f) * envelope * motion * wave.value * (1f - logo.value * 0.55f)
                if (h > 1f) {
                    drawRoundRect(
                        color = SidColors.Red.copy(alpha = 0.35f + 0.65f * envelope),
                        topLeft = Offset(left + i * (bw + gap), cy - h / 2),
                        size = Size(bw, h),
                        cornerRadius = CornerRadius(bw / 2),
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "SID PLAYER",
                modifier = Modifier.alpha(logo.value),
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Black,
                fontSize = 38.sp,
                letterSpacing = 7.sp,
                color = Color.White,
                style = MaterialTheme.typography.displayLarge.copy(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = SidColors.Glow.copy(alpha = 0.9f * logo.value),
                        blurRadius = 28f,
                    ),
                ),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "FEEL THE SOUND. OWN THE MOMENT.",
                modifier = Modifier.alpha(tag.value),
                style = MaterialTheme.typography.labelSmall,
                color = SidColors.RedSoft,
                textAlign = TextAlign.Center,
            )
        }

        // Subtle loader
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 72.dp)
                .alpha(tag.value)
                .width(96.dp)
                .height(2.dp)
                .background(SidColors.Divider),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val seg = size.width * 0.35f
                val x = (size.width + seg) * loader - seg
                drawRect(
                    SidColors.Red,
                    topLeft = Offset(x.coerceAtLeast(0f), 0f),
                    size = Size((x + seg).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height),
                )
            }
        }
    }
}
