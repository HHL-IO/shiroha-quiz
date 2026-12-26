package com.yiqiu.shirohaquiz.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

internal enum class NavIconKind {
    HOME,
    PRACTICE,
    INSIGHTS,
    IMPORT,
    ME
}

@Composable
internal fun AnimatedNavIcon(
    kind: NavIconKind,
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier = Modifier
) {
    when (kind) {
        NavIconKind.HOME -> HomeAnimatedIcon(tint, tapTrigger, modifier)
        NavIconKind.PRACTICE -> PracticeAnimatedIcon(tint, tapTrigger, modifier)
        NavIconKind.INSIGHTS -> InsightsAnimatedIcon(tint, tapTrigger, modifier)
        NavIconKind.IMPORT -> ImportAnimatedIcon(tint, tapTrigger, modifier)
        NavIconKind.ME -> MeGearAnimatedIcon(tint, tapTrigger, modifier)
    }
}

/**
 * 1. Home (4-tile bento dashboard): staggered clockwise pop wave like domino tiles.
 */
@Composable
private fun HomeAnimatedIcon(
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier
) {
    val tilePop0 = remember { Animatable(0f) } // Top-left
    val tilePop1 = remember { Animatable(0f) } // Top-right
    val tilePop2 = remember { Animatable(0f) } // Bottom-right
    val tilePop3 = remember { Animatable(0f) } // Bottom-left

    LaunchedEffect(tapTrigger) {
        if (tapTrigger == 0) return@LaunchedEffect
        val pops = listOf(tilePop0, tilePop1, tilePop2, tilePop3)
        pops.forEachIndexed { idx, anim ->
            launch {
                if (idx > 0) delay(idx * 55L)
                anim.snapTo(1f)
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = 380f
                    )
                )
            }
        }
    }

    Canvas(
        modifier = modifier
            .size(23.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val radius = CornerRadius(2.2f * u, 2.2f * u)

        data class Tile(val x: Float, val y: Float, val w: Float, val h: Float, val dx: Float, val dy: Float, val pop: Float)
        val tiles = listOf(
            Tile(3f, 3f, 7.6f, 9.4f, -0.8f, -0.8f, tilePop0.value),
            Tile(13.4f, 3f, 7.6f, 6.4f, 0.8f, -0.8f, tilePop1.value),
            Tile(13.4f, 11.6f, 7.6f, 9.4f, 0.8f, 0.8f, tilePop2.value),
            Tile(3f, 14.6f, 7.6f, 6.4f, -0.8f, 0.8f, tilePop3.value)
        )
        tiles.forEach { t ->
            val cx = (t.x + t.w / 2f) * u
            val cy = (t.y + t.h / 2f) * u
            val sc = 1f + 0.18f * t.pop
            translate(left = t.dx * t.pop * u, top = t.dy * t.pop * u) {
                scale(scaleX = sc, scaleY = sc, pivot = Offset(cx, cy)) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(t.x * u, t.y * u),
                        size = Size(t.w * u, t.h * u),
                        cornerRadius = radius
                    )
                }
            }
        }
    }
}

/**
 * 2. Practice (graduation cap): jaunty arc hop + tilt while the tassel swings like a pendulum.
 */
@Composable
private fun PracticeAnimatedIcon(
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier
) {
    val capPhase = remember { Animatable(0f) }
    val tasselPhase = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger) {
        if (tapTrigger == 0) return@LaunchedEffect
        launch {
            capPhase.snapTo(0f)
            capPhase.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
            capPhase.snapTo(0f)
        }
        launch {
            tasselPhase.snapTo(0f)
            tasselPhase.animateTo(1f, tween(durationMillis = 640, easing = FastOutSlowInEasing))
            tasselPhase.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier
            .size(23.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val cp = capPhase.value
        val tp = tasselPhase.value

        val hopY = if (cp > 0f) (-2.6f * u * sin(PI * cp).toFloat()) else 0f
        val tiltDeg = if (cp > 0f) (-11f * sin(2.0 * PI * cp).toFloat() * (1f - cp)) else 0f
        val scaleBoost = if (cp > 0f) (1f + 0.10f * sin(PI * cp).toFloat()) else 1f
        val tasselDeg = if (tp > 0f) {
            (32f * sin(2.6 * PI * tp) * exp(-2.2 * tp)).toFloat()
        } else 0f

        translate(top = hopY) {
            scale(scaleBoost, pivot = Offset(12f * u, 12f * u)) {
                rotate(degrees = tiltDeg, pivot = Offset(12f * u, 11f * u)) {
                    // Mortarboard top diamond
                    val topPath = Path().apply {
                        moveTo(12f * u, 3.8f * u)
                        lineTo(22.2f * u, 9.2f * u)
                        lineTo(12f * u, 14.6f * u)
                        lineTo(1.8f * u, 9.2f * u)
                        close()
                    }
                    drawPath(topPath, color = tint)

                    // Lower curved cap body
                    val bodyPath = Path().apply {
                        moveTo(6.2f * u, 12.6f * u)
                        lineTo(6.2f * u, 16.4f * u)
                        quadraticBezierTo(12f * u, 20.4f * u, 17.8f * u, 16.4f * u)
                        lineTo(17.8f * u, 12.6f * u)
                        lineTo(12f * u, 15.8f * u)
                        close()
                    }
                    drawPath(bodyPath, color = tint)

                    // Hanging tassel swinging around its anchor on the right corner
                    val anchor = Offset(20.6f * u, 9.4f * u)
                    rotate(degrees = tasselDeg, pivot = anchor) {
                        drawLine(
                            color = tint,
                            start = anchor,
                            end = Offset(20.6f * u, 15.8f * u),
                            strokeWidth = 1.7f * u,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = tint,
                            radius = 1.45f * u,
                            center = Offset(20.6f * u, 16.8f * u)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3. Insights (trend line + twin sparkles): smooth polyline draw-in + twinkling rotating stars.
 */
@Composable
private fun InsightsAnimatedIcon(
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier
) {
    val lineProgress = remember { Animatable(1f) }
    val star1 = remember { Animatable(0f) }
    val star2 = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger) {
        if (tapTrigger == 0) return@LaunchedEffect
        launch {
            lineProgress.snapTo(0.12f)
            lineProgress.animateTo(1f, tween(durationMillis = 440, easing = FastOutSlowInEasing))
        }
        launch {
            star1.snapTo(0f)
            star1.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
            star1.snapTo(0f)
        }
        launch {
            delay(95L)
            star2.snapTo(0f)
            star2.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
            star2.snapTo(0f)
        }
    }

    Canvas(
        modifier = modifier
            .size(23.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val pts = listOf(
            Offset(3.2f * u, 17.8f * u),
            Offset(8.8f * u, 11.8f * u),
            Offset(13.4f * u, 15.2f * u),
            Offset(20.6f * u, 7.6f * u)
        )
        val totalSegs = pts.size - 1
        val scaledProgress = lineProgress.value.coerceIn(0f, 1f) * totalSegs
        val linePath = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until totalSegs) {
                val local = (scaledProgress - i).coerceIn(0f, 1f)
                if (local > 0f) {
                    val a = pts[i]
                    val b = pts[i + 1]
                    lineTo(a.x + (b.x - a.x) * local, a.y + (b.y - a.y) * local)
                }
            }
        }
        drawPath(
            path = linePath,
            color = tint,
            style = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Vertex nodes subtly pop when the trace reaches each corner
        pts.forEachIndexed { idx, pt ->
            val reached = (scaledProgress >= idx - 0.1f)
            if (reached) {
                val boost = if (lineProgress.value < 1f && scaledProgress in (idx - 0.1f)..(idx + 0.5f)) 1.35f else 1f
                drawCircle(color = tint, radius = 1.35f * u * boost, center = pt)
            }
        }

        // Two four-point sparkle stars
        drawTwinkleStar(
            center = Offset(6.2f * u, 6.2f * u),
            baseRadius = 2.8f * u,
            phase = star1.value,
            tint = tint
        )
        drawTwinkleStar(
            center = Offset(18.6f * u, 16.4f * u),
            baseRadius = 2.3f * u,
            phase = star2.value,
            tint = tint
        )
    }
}

private fun DrawScope.drawTwinkleStar(
    center: Offset,
    baseRadius: Float,
    phase: Float,
    tint: Color
) {
    val sc = if (phase > 0f) {
        when {
            phase < 0.35f -> 0.4f + (phase / 0.35f) * 1.0f // 0.4 -> 1.4
            else -> 1.4f - ((phase - 0.35f) / 0.65f) * 0.4f // 1.4 -> 1.0
        }
    } else 1f
    val rot = phase * 90f
    val r = baseRadius * sc
    val inner = r * 0.32f
    rotate(degrees = rot, pivot = center) {
        val star = Path().apply {
            moveTo(center.x, center.y - r)
            quadraticBezierTo(center.x + inner * 0.3f, center.y - inner * 0.3f, center.x + r, center.y)
            quadraticBezierTo(center.x + inner * 0.3f, center.y + inner * 0.3f, center.x, center.y + r)
            quadraticBezierTo(center.x - inner * 0.3f, center.y + inner * 0.3f, center.x - r, center.y)
            quadraticBezierTo(center.x - inner * 0.3f, center.y - inner * 0.3f, center.x, center.y - r)
            close()
        }
        drawPath(star, color = tint)
    }
}

/**
 * 4. Import (dual vertical opposite arrows): left ↑ and right ↓ slide independently with anticipation & bounce.
 */
@Composable
private fun ImportAnimatedIcon(
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier
) {
    val upY = remember { Animatable(0f) }
    val downY = remember { Animatable(0f) }

    LaunchedEffect(tapTrigger) {
        if (tapTrigger == 0) return@LaunchedEffect
        launch {
            // Anticipate slightly down, shoot up, then bounce smoothly home
            upY.animateTo(1.25f, tween(durationMillis = 70, easing = FastOutSlowInEasing))
            upY.animateTo(-4.3f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
            upY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 320f))
        }
        launch {
            delay(75L)
            // Anticipate slightly up, dive down, then bounce smoothly home
            downY.animateTo(-1.25f, tween(durationMillis = 70, easing = FastOutSlowInEasing))
            downY.animateTo(4.3f, tween(durationMillis = 160, easing = FastOutSlowInEasing))
            downY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 320f))
        }
    }

    Canvas(
        modifier = modifier
            .size(23.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val stroke = 2.2f * u

        // Left upward arrow (↑)
        val upStretch = 1f + (kotlin.math.abs(upY.value) / 4.3f).coerceIn(0f, 1f) * 0.12f
        translate(top = upY.value * u) {
            scale(scaleX = 1f, scaleY = upStretch, pivot = Offset(8f * u, 12.2f * u)) {
                drawLine(
                    color = tint,
                    start = Offset(8f * u, 18.8f * u),
                    end = Offset(8f * u, 5.6f * u),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                val upHead = Path().apply {
                    moveTo(4.2f * u, 9.4f * u)
                    lineTo(8f * u, 5.2f * u)
                    lineTo(11.8f * u, 9.4f * u)
                }
                drawPath(
                    path = upHead,
                    color = tint,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        // Right downward arrow (↓)
        val downStretch = 1f + (kotlin.math.abs(downY.value) / 4.3f).coerceIn(0f, 1f) * 0.12f
        translate(top = downY.value * u) {
            scale(scaleX = 1f, scaleY = downStretch, pivot = Offset(16f * u, 11.8f * u)) {
                drawLine(
                    color = tint,
                    start = Offset(16f * u, 5.2f * u),
                    end = Offset(16f * u, 18.4f * u),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                val downHead = Path().apply {
                    moveTo(12.2f * u, 14.6f * u)
                    lineTo(16f * u, 18.8f * u)
                    lineTo(19.8f * u, 14.6f * u)
                }
                drawPath(
                    path = downHead,
                    color = tint,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * 5. Me (8-tooth settings gear): cumulative forward spring rotation (multiple of 45° so teeth always re-align).
 */
@Composable
private fun MeGearAnimatedIcon(
    tint: Color,
    tapTrigger: Int,
    modifier: Modifier
) {
    val rotation = remember { Animatable(0f) }
    val scalePulse = remember { Animatable(1f) }
    var targetAngle by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(tapTrigger) {
        if (tapTrigger == 0) return@LaunchedEffect
        targetAngle += 135f
        launch {
            rotation.animateTo(
                targetValue = targetAngle,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = 230f
                )
            )
        }
        launch {
            scalePulse.snapTo(1.14f)
            scalePulse.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 340f
                )
            )
        }
    }

    Canvas(
        modifier = modifier
            .size(23.dp)
            .graphicsLayer { clip = false }
    ) {
        val u = size.minDimension / 24f
        val center = Offset(12f * u, 12f * u)
        val bodyRadius = 6.5f * u
        val ringRadius = 5.0f * u
        val toothCenterRadius = 7.9f * u

        scale(scalePulse.value, pivot = center) {
            rotate(degrees = rotation.value, pivot = center) {
                // 8 evenly spaced rounded teeth
                for (i in 0 until 8) {
                    val angleDeg = i * 45.0
                    val rad = Math.toRadians(angleDeg)
                    val tx = center.x + (toothCenterRadius * cos(rad)).toFloat()
                    val ty = center.y + (toothCenterRadius * sin(rad)).toFloat()
                    rotate(degrees = angleDeg.toFloat(), pivot = Offset(tx, ty)) {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(tx - 2.1f * u, ty - 1.95f * u),
                            size = Size(4.2f * u, 3.9f * u),
                            cornerRadius = CornerRadius(1.25f * u, 1.25f * u)
                        )
                    }
                }
                // Thick hollow gear body ring (keeps center truly transparent on any card/bar tint)
                drawCircle(
                    color = tint,
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = (bodyRadius - 3.0f * u) * 1.12f)
                )
            }
        }
    }
}
