package dev.bluehouse.enablevolte.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.Festival
import dev.bluehouse.enablevolte.Season
import dev.bluehouse.enablevolte.ui.theme.IosType
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class Flake(val x: Float, val start: Float, val size: Float, val falls: Int, val phase: Float, val color: Int)

private val Bulbs = listOf(Color(0xFFFF5A5F), Color(0xFFFFD166), Color(0xFF4CD98A), Color(0xFF5BB8FF))
private val Confetti = listOf(Color(0xFFFFD166), Color(0xFFFF7AA8), Color(0xFF7FE0FF), Color(0xFFFFFFFF))

/** The season's greeting on Home, with falling snow or confetti. Only this card is redrawn. */
@Composable
fun FestiveCard(season: Season, modifier: Modifier = Modifier) {
    val christmas = season.festival == Festival.CHRISTMAS
    val time = rememberInfiniteTransition(label = "festive").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "fall",
    )
    val flakes = remember(christmas) {
        val random = Random(2027)
        List(26) {
            Flake(random.nextFloat(), random.nextFloat(), 1.4f + random.nextFloat() * 2.2f, 1 + random.nextInt(3), random.nextFloat(), random.nextInt(4))
        }
    }
    val ground = if (christmas) {
        listOf(Color(0xFF8E1B2E), Color(0xFF14573A))
    } else {
        listOf(Color(0xFF2B1B5E), Color(0xFF6E4A12))
    }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(ground))) {
        // Reads the time while drawing, so the page around it is not composed again.
        Canvas(Modifier.matchParentSize()) {
            val now = time.value
            flakes.forEach { flake ->
                val y = ((flake.start + now * flake.falls) % 1f) * (size.height + 16.dp.toPx()) - 8.dp.toPx()
                val sway = sin((now * flake.falls * 2 + flake.phase) * 2 * PI).toFloat() * 7.dp.toPx()
                val at = Offset(flake.x * size.width + sway, y)
                if (christmas) {
                    drawCircle(Color.White.copy(alpha = 0.28f), flake.size.dp.toPx(), at)
                } else {
                    confetti(flake, at, now)
                }
            }
            if (christmas) lights(now)
        }
        Column(
            Modifier.padding(start = 18.dp, end = 18.dp, top = if (christmas) 26.dp else 18.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(season.title, style = IosType.Title2, color = Color.White)
            Text(season.message, style = IosType.Subhead, color = Color.White.copy(alpha = 0.92f))
        }
    }
}

private fun DrawScope.confetti(flake: Flake, at: Offset, now: Float) {
    val side = flake.size.dp.toPx() * 1.6f
    rotate(degrees = (now * flake.falls + flake.phase) * 360f, pivot = at) {
        drawRect(
            Confetti[flake.color].copy(alpha = 0.5f),
            topLeft = Offset(at.x - side / 2, at.y - side / 4),
            size = androidx.compose.ui.geometry.Size(side, side / 2),
        )
    }
}

/** A string of lights along the top edge, each bulb slowly changing brightness. */
private fun DrawScope.lights(now: Float) {
    val count = 13
    repeat(count) { index ->
        val x = size.width * (index + 0.5f) / count
        val y = 7.dp.toPx() + (if (index % 2 == 0) 0f else 3.dp.toPx())
        val bright = 0.6f + 0.4f * sin((now * 8 + index / 4f) * 2 * PI).toFloat()
        val color = Bulbs[index % Bulbs.size]
        drawCircle(color.copy(alpha = 0.25f * bright), 7.dp.toPx(), Offset(x, y))
        drawCircle(color.copy(alpha = bright.coerceIn(0.2f, 1f)), 3.dp.toPx(), Offset(x, y))
    }
}
