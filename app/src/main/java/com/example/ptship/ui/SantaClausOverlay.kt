package com.example.ptship.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Non-interactive Christmas Eve Night overlay:
 * - Deep twilight vignette, glowing full moon, twinkling stars & drifting night clouds (on Home map)
 * - Gentle continuous snowfall across the screen with seamless looping
 * - 3 independent Santa Clauses riding reindeer sleighs flying randomly in no fixed order
 */
@Composable
fun SantaClausOverlay(
    modifier: Modifier = Modifier,
    showNightSky: Boolean = true
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }

        // Continuous ambient Christmas night sky: moon, stars, clouds, falling snow
        ChristmasNightBackdropLayer(
            showNightSky = showNightSky,
            modifier = Modifier.fillMaxSize()
        )

        if (maxW > 140f && maxH > 140f) {
            val sleighSpecs = remember {
                listOf(
                    SleighSpec(id = 0, widthDp = 122f, heightDp = 66f, startXFraction = 0.08f, startYFraction = 0.25f, seed = 17),
                    SleighSpec(id = 1, widthDp = 104f, heightDp = 58f, startXFraction = 0.60f, startYFraction = 0.46f, seed = 37),
                    SleighSpec(id = 2, widthDp = 134f, heightDp = 72f, startXFraction = 0.22f, startYFraction = 0.72f, seed = 73)
                )
            }
            sleighSpecs.forEach { spec ->
                FlyingSantaSleigh(
                    spec = spec,
                    containerWidthPx = maxW,
                    containerHeightPx = maxH
                )
            }
        }
    }
}

private data class StarData(val x: Float, val y: Float, val r: Float, val phase: Float)
private data class SnowflakeData(
    val xFrac: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedPerSec: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val alpha: Float
)
private data class CloudData(
    val startProgress: Float,
    val yFrac: Float,
    val widthFrac: Float,
    val heightDp: Float,
    val speedPerSec: Float,
    val alpha: Float
)

@Composable
private fun ChristmasNightBackdropLayer(
    showNightSky: Boolean,
    modifier: Modifier = Modifier
) {
    val stars = remember {
        val rng = Random(20261224)
        List(28) {
            StarData(
                x = rng.nextFloat(),
                y = 0.21f + rng.nextFloat() * 0.24f,
                r = 1.0f + rng.nextFloat() * 2.0f,
                phase = rng.nextFloat() * (2f * PI.toFloat())
            )
        }
    }
    val snowflakes = remember {
        val rng = Random(122500)
        List(50) {
            SnowflakeData(
                xFrac = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusDp = 1.3f + rng.nextFloat() * 2.9f,
                speedPerSec = 0.055f + rng.nextFloat() * 0.095f,
                swayAmpDp = 5f + rng.nextFloat() * 12f,
                swayFreq = 0.8f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.36f + rng.nextFloat() * 0.50f
            )
        }
    }
    val clouds = remember {
        listOf(
            CloudData(startProgress = 0.12f, yFrac = 0.245f, widthFrac = 0.38f, heightDp = 30f, speedPerSec = 0.018f, alpha = 0.20f),
            CloudData(startProgress = 0.56f, yFrac = 0.295f, widthFrac = 0.44f, heightDp = 34f, speedPerSec = 0.013f, alpha = 0.17f),
            CloudData(startProgress = 0.82f, yFrac = 0.355f, widthFrac = 0.34f, heightDp = 26f, speedPerSec = 0.021f, alpha = 0.14f),
            CloudData(startProgress = 0.30f, yFrac = 0.405f, widthFrac = 0.32f, heightDp = 24f, speedPerSec = 0.015f, alpha = 0.12f)
        )
    }

    // Monotonic elapsed-time clock prevents wrap-around jumps on snow & clouds
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var startNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                elapsedSec = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
            }
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val t = elapsedSec

        if (showNightSky) {
            // 1. Subtle Christmas Eve midnight vignette over edges (keeps center crisp & legible)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0x3602081A),
                        Color(0x10061430),
                        Color(0x0A061430),
                        Color(0x2E02081A)
                    )
                )
            )

            // 2. Twinkling night stars across open upper map sky
            stars.forEach { st ->
                val twinkle = 0.30f + 0.70f * abs(sin((t * 1.6f + st.phase).toDouble())).toFloat()
                val starColor = if (st.r > 2.2f) Color(0xFFFEF3C7) else Color.White
                drawCircle(
                    color = starColor.copy(alpha = twinkle * 0.80f),
                    radius = st.r.dp.toPx(),
                    center = Offset(st.x * w, st.y * h)
                )
            }

            // 3. Glowing Full Moon (Mặt trăng tròn đêm Noel) placed cleanly below the KPI card
            val moonCenter = Offset(w * 0.84f, h * 0.295f)
            val moonRadius = 21.dp.toPx()
            // Outer cool silver-gold halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x55FEF9C3),
                        Color(0x22E0F2FE),
                        Color.Transparent
                    ),
                    center = moonCenter,
                    radius = moonRadius * 3.2f
                ),
                radius = moonRadius * 3.2f,
                center = moonCenter
            )
            // Moon disk
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFDF0),
                        Color(0xFFFEF3C7),
                        Color(0xFFFDE68A)
                    ),
                    center = Offset(moonCenter.x - moonRadius * 0.25f, moonCenter.y - moonRadius * 0.25f),
                    radius = moonRadius * 1.4f
                ),
                radius = moonRadius,
                center = moonCenter
            )
            // Gentle lunar crater shading
            drawCircle(
                color = Color(0x24D97706),
                radius = moonRadius * 0.22f,
                center = Offset(moonCenter.x + moonRadius * 0.28f, moonCenter.y - moonRadius * 0.18f)
            )
            drawCircle(
                color = Color(0x1CD97706),
                radius = moonRadius * 0.15f,
                center = Offset(moonCenter.x - moonRadius * 0.30f, moonCenter.y + moonRadius * 0.26f)
            )
            drawCircle(
                color = Color(0x16B45309),
                radius = moonRadius * 0.12f,
                center = Offset(moonCenter.x + moonRadius * 0.18f, moonCenter.y + moonRadius * 0.34f)
            )

            // 4. Drifting fluffy night clouds smoothly gliding across moon & upper sky
            clouds.forEach { cl ->
                val progress = (cl.startProgress + t * cl.speedPerSec) % 1.0f
                val cw = cl.widthFrac * w
                val ch = cl.heightDp.dp.toPx()
                val cx = (progress * 1.65f - 0.35f) * w
                val cy = cl.yFrac * h
                drawNightCloud(Offset(cx, cy), cw, ch, cl.alpha)
            }
        }

        // 5. Continuous gentle snowfall drifting smoothly downward with wind sway
        val snowAlphaScale = if (showNightSky) 1.0f else 0.50f
        snowflakes.forEach { f ->
            val progress = (f.yOffset + t * f.speedPerSec) % 1.0f
            val swayPx = sin((t * f.swayFreq + f.phase).toDouble()).toFloat() * f.swayAmpDp.dp.toPx()
            val sx = ((f.xFrac * w) + swayPx + w) % w
            val sy = progress * h
            val sr = f.radiusDp.dp.toPx()
            val a = f.alpha * snowAlphaScale

            drawCircle(
                color = Color(0xFFE0F2FE).copy(alpha = a * 0.32f),
                radius = sr * 1.85f,
                center = Offset(sx, sy)
            )
            drawCircle(
                color = Color.White.copy(alpha = a),
                radius = sr,
                center = Offset(sx, sy)
            )
        }
    }
}

private fun DrawScope.drawNightCloud(origin: Offset, cw: Float, ch: Float, alpha: Float) {
    val cloudColor = Color(0xFF94A3B8).copy(alpha = alpha)
    val rimColor = Color(0xFFE2E8F0).copy(alpha = alpha * 0.55f)

    // Soft puffed silhouettes
    drawOval(cloudColor, topLeft = Offset(origin.x, origin.y + ch * 0.25f), size = Size(cw, ch * 0.65f))
    drawCircle(cloudColor, radius = ch * 0.48f, center = Offset(origin.x + cw * 0.28f, origin.y + ch * 0.42f))
    drawCircle(cloudColor, radius = ch * 0.62f, center = Offset(origin.x + cw * 0.52f, origin.y + ch * 0.30f))
    drawCircle(cloudColor, radius = ch * 0.44f, center = Offset(origin.x + cw * 0.76f, origin.y + ch * 0.44f))

    // Moonlit top edge shimmer
    drawCircle(rimColor, radius = ch * 0.36f, center = Offset(origin.x + cw * 0.52f, origin.y + ch * 0.16f))
}

private data class SleighSpec(
    val id: Int,
    val widthDp: Float,
    val heightDp: Float,
    val startXFraction: Float,
    val startYFraction: Float,
    val seed: Int
)

@Composable
private fun FlyingSantaSleigh(
    spec: SleighSpec,
    containerWidthPx: Float,
    containerHeightPx: Float
) {
    val density = LocalDensity.current
    val sleighW = with(density) { spec.widthDp.dp.toPx() }
    val sleighH = with(density) { spec.heightDp.dp.toPx() }
    val safeMinX = 4f
    val safeMinY = with(density) { 44.dp.toPx() }
    val safeMaxX = (containerWidthPx - sleighW - 4f).coerceAtLeast(safeMinX + 1f)
    val safeMaxY = (containerHeightPx - sleighH - with(density) { 64.dp.toPx() }).coerceAtLeast(safeMinY + 1f)

    val initX = (containerWidthPx * spec.startXFraction).coerceIn(safeMinX, safeMaxX)
    val initY = (containerHeightPx * spec.startYFraction).coerceIn(safeMinY, safeMaxY)

    val animX = remember(spec.id) { Animatable(initX) }
    val animY = remember(spec.id) { Animatable(initY) }
    var facingRight by remember(spec.id) { mutableStateOf(spec.id != 1) }
    var pitchDeg by remember(spec.id) { mutableFloatStateOf(0f) }

    val infinite = rememberInfiniteTransition(label = "sleigh_fly_${spec.id}")
    val gallopPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420 + spec.id * 60, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gallop_${spec.id}"
    )

    LaunchedEffect(spec.id, safeMaxX, safeMaxY) {
        val rng = Random(System.currentTimeMillis() + spec.seed * 1009L)
        delay((spec.id * 260L) + rng.nextLong(60L, 420L))
        while (true) {
            val targetX = safeMinX + rng.nextFloat() * (safeMaxX - safeMinX)
            val targetY = safeMinY + rng.nextFloat() * (safeMaxY - safeMinY)
            val dx = targetX - animX.value
            val dy = targetY - animY.value
            val distance = hypot(dx.toDouble(), dy.toDouble()).toFloat()

            if (abs(dx) > 6f) facingRight = dx > 0f
            // Slight climb or dive angle matching flying direction
            val slope = (dy / (abs(dx).coerceAtLeast(60f))).coerceIn(-0.45f, 0.45f)
            pitchDeg = slope * 22f

            val speedPxPerSec = 140f + rng.nextFloat() * 175f
            val durationMs = ((distance / speedPxPerSec) * 1000f).roundToInt().coerceIn(1150, 3400)
            val tweenSpec = tween<Float>(durationMillis = durationMs, easing = FastOutSlowInEasing)

            val jx = launch { animX.animateTo(targetX, tweenSpec) }
            val jy = launch { animY.animateTo(targetY, tweenSpec) }
            jx.join()
            jy.join()

            pitchDeg = 0f
            delay(rng.nextLong(120L, 650L))
        }
    }

    val bobPx = sin(gallopPhase.toDouble()).toFloat() * with(density) { 4.dp.toPx() }
    val legSwing = sin(gallopPhase.toDouble()).toFloat() * 24f

    Canvas(
        modifier = Modifier
            .offset {
                IntOffset(
                    animX.value.roundToInt(),
                    (animY.value + bobPx).roundToInt()
                )
            }
            .size(width = spec.widthDp.dp, height = spec.heightDp.dp)
            .graphicsLayer {
                scaleX = if (facingRight) 1f else -1f
                rotationZ = if (facingRight) pitchDeg else -pitchDeg
            }
    ) {
        val w = size.width
        val h = size.height

        // 1. Magical golden stardust trail behind the sleigh
        val sparkPulse = 0.45f + 0.45f * abs(sin(gallopPhase))
        drawCircle(Color(0xFFFDE68A).copy(alpha = sparkPulse), radius = h * 0.055f, center = Offset(w * 0.05f, h * 0.62f))
        drawCircle(Color(0xFFFBBF24).copy(alpha = sparkPulse * 0.85f), radius = h * 0.042f, center = Offset(w * 0.11f, h * 0.74f))
        drawCircle(Color.White.copy(alpha = sparkPulse * 0.9f), radius = h * 0.032f, center = Offset(w * 0.02f, h * 0.48f))
        drawCircle(Color(0xFFBAE6FD).copy(alpha = sparkPulse * 0.75f), radius = h * 0.030f, center = Offset(w * 0.14f, h * 0.42f))

        // 2. Golden curved sleigh runners
        val runnerPath = Path().apply {
            moveTo(w * 0.10f, h * 0.83f)
            lineTo(w * 0.46f, h * 0.83f)
            quadraticTo(w * 0.54f, h * 0.83f, w * 0.52f, h * 0.71f)
        }
        drawPath(runnerPath, color = Color(0xFFFACC15), style = Stroke(width = h * 0.048f, cap = StrokeCap.Round))
        // Runner struts
        drawLine(Color(0xFFEAB308), Offset(w * 0.18f, h * 0.72f), Offset(w * 0.18f, h * 0.83f), strokeWidth = h * 0.038f)
        drawLine(Color(0xFFEAB308), Offset(w * 0.40f, h * 0.72f), Offset(w * 0.40f, h * 0.83f), strokeWidth = h * 0.038f)

        // 3. Overflowing gift boxes at back of sleigh
        drawRoundRect(
            color = Color(0xFF22C55E),
            topLeft = Offset(w * 0.12f, h * 0.38f),
            size = Size(w * 0.11f, h * 0.20f),
            cornerRadius = CornerRadius(h * 0.02f, h * 0.02f)
        )
        drawRect(Color(0xFFFACC15), topLeft = Offset(w * 0.165f, h * 0.38f), size = Size(w * 0.02f, h * 0.20f))
        drawRoundRect(
            color = Color(0xFF3B82F6),
            topLeft = Offset(w * 0.17f, h * 0.44f),
            size = Size(w * 0.09f, h * 0.16f),
            cornerRadius = CornerRadius(h * 0.02f, h * 0.02f)
        )

        // 4. Santa Claus sitting inside the sleigh
        // Red coat body
        drawRoundRect(
            color = Color(0xFFDC2626),
            topLeft = Offset(w * 0.24f, h * 0.36f),
            size = Size(w * 0.17f, h * 0.26f),
            cornerRadius = CornerRadius(h * 0.09f, h * 0.09f)
        )
        // Santa head
        drawCircle(color = Color(0xFFFED7AA), radius = h * 0.105f, center = Offset(w * 0.34f, h * 0.28f))
        // White beard
        val beardPath = Path().apply {
            moveTo(w * 0.28f, h * 0.29f)
            quadraticTo(w * 0.35f, h * 0.48f, w * 0.42f, h * 0.32f)
            close()
        }
        drawPath(beardPath, color = Color.White)
        // Pointed red hat + white brim + pom-pom
        val hatPath = Path().apply {
            moveTo(w * 0.27f, h * 0.22f)
            quadraticTo(w * 0.31f, h * 0.06f, w * 0.40f, h * 0.19f)
            lineTo(w * 0.22f, h * 0.15f)
            close()
        }
        drawPath(hatPath, color = Color(0xFFDC2626))
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(w * 0.27f, h * 0.19f),
            size = Size(w * 0.14f, h * 0.045f),
            cornerRadius = CornerRadius(h * 0.02f, h * 0.02f)
        )
        drawCircle(color = Color.White, radius = h * 0.038f, center = Offset(w * 0.21f, h * 0.15f + sin(gallopPhase) * h * 0.02f))

        // 5. Curved red-and-gold sleigh body
        val sleighPath = Path().apply {
            moveTo(w * 0.08f, h * 0.48f)
            quadraticTo(w * 0.06f, h * 0.74f, w * 0.22f, h * 0.74f)
            lineTo(w * 0.44f, h * 0.74f)
            quadraticTo(w * 0.51f, h * 0.74f, w * 0.50f, h * 0.54f)
            lineTo(w * 0.36f, h * 0.56f)
            quadraticTo(w * 0.20f, h * 0.57f, w * 0.14f, h * 0.46f)
            close()
        }
        drawPath(sleighPath, color = Color(0xFFB91C1C))
        drawPath(sleighPath, color = Color(0xFFFACC15), style = Stroke(width = h * 0.030f))

        // 6. Golden reins connecting Santa to reindeer
        drawLine(
            color = Color(0xFFFDE047),
            start = Offset(w * 0.41f, h * 0.44f),
            end = Offset(w * 0.78f, h * 0.43f),
            strokeWidth = h * 0.024f,
            cap = StrokeCap.Round
        )

        // 7. Prancing Reindeer (Rudolph) leading the sleigh
        val deerBodyColor = Color(0xFF92400E)
        val deerLightColor = Color(0xFFB45309)

        // Reindeer back legs
        rotate(degrees = -legSwing, pivot = Offset(w * 0.64f, h * 0.63f)) {
            drawLine(deerBodyColor, Offset(w * 0.64f, h * 0.62f), Offset(w * 0.58f, h * 0.84f), strokeWidth = h * 0.055f, cap = StrokeCap.Round)
        }
        // Reindeer front legs
        rotate(degrees = legSwing, pivot = Offset(w * 0.78f, h * 0.61f)) {
            drawLine(deerLightColor, Offset(w * 0.78f, h * 0.60f), Offset(w * 0.87f, h * 0.79f), strokeWidth = h * 0.055f, cap = StrokeCap.Round)
        }
        // Reindeer torso
        drawOval(
            color = deerLightColor,
            topLeft = Offset(w * 0.58f, h * 0.46f),
            size = Size(w * 0.25f, h * 0.22f)
        )
        // Fluffy little white tail
        drawCircle(color = Color(0xFFFEF3C7), radius = h * 0.045f, center = Offset(w * 0.58f, h * 0.50f))
        // Neck & Head
        drawLine(deerLightColor, Offset(w * 0.77f, h * 0.50f), Offset(w * 0.82f, h * 0.34f), strokeWidth = h * 0.11f, cap = StrokeCap.Round)
        drawOval(
            color = deerLightColor,
            topLeft = Offset(w * 0.77f, h * 0.25f),
            size = Size(w * 0.16f, h * 0.15f)
        )
        // Festive collar + gold jingle bell
        drawLine(Color(0xFFDC2626), Offset(w * 0.74f, h * 0.44f), Offset(w * 0.83f, h * 0.41f), strokeWidth = h * 0.045f, cap = StrokeCap.Round)
        drawCircle(color = Color(0xFFFACC15), radius = h * 0.036f, center = Offset(w * 0.82f, h * 0.44f))

        // Branching antlers
        drawLine(Color(0xFF451A03), Offset(w * 0.81f, h * 0.26f), Offset(w * 0.77f, h * 0.08f), strokeWidth = h * 0.032f, cap = StrokeCap.Round)
        drawLine(Color(0xFF451A03), Offset(w * 0.79f, h * 0.16f), Offset(w * 0.84f, h * 0.11f), strokeWidth = h * 0.025f, cap = StrokeCap.Round)
        drawLine(Color(0xFF451A03), Offset(w * 0.83f, h * 0.25f), Offset(w * 0.86f, h * 0.09f), strokeWidth = h * 0.028f, cap = StrokeCap.Round)
        drawLine(Color(0xFF451A03), Offset(w * 0.85f, h * 0.17f), Offset(w * 0.90f, h * 0.13f), strokeWidth = h * 0.022f, cap = StrokeCap.Round)

        // Eye
        drawCircle(color = Color(0xFF0F172A), radius = h * 0.020f, center = Offset(w * 0.86f, h * 0.305f))

        // Glowing red Rudolph nose!
        val noseCenter = Offset(w * 0.935f, h * 0.33f)
        drawCircle(
            color = Color(0x66EF4444),
            radius = h * 0.095f,
            center = noseCenter
        )
        drawCircle(
            color = Color(0xFFEF4444),
            radius = h * 0.042f,
            center = noseCenter
        )
        drawCircle(
            color = Color(0xFFFCA5A5),
            radius = h * 0.016f,
            center = Offset(noseCenter.x - h * 0.012f, noseCenter.y - h * 0.012f)
        )
    }
}
