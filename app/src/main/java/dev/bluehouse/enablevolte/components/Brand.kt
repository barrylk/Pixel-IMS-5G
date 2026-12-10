package dev.bluehouse.enablevolte.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.ui.theme.IosType

/** The blue of the Nadeeja Nirmala NN mark. */
val BrandBlue = Color(0xFF1554FF)

private const val NN_A = "M14.1 293.4C8.5 290.6 4.0 285.4 1.8 279.2C0.8 276.2 0.5 250.0 0.5 146.9L0.5 18.4L3.5 12.5C5.8 7.9 7.7 5.9 11.4 3.5C15.8 0.9 17.2 0.5 23.9 0.5C33.9 0.5 36.1 1.7 51.2 15.3C63.8 26.7 149.3 102.9 163.0 114.9C167.1 118.5 172.4 123.3 174.7 125.6L179.0 129.7L178.6 162.4C178.3 180.5 177.9 195.4 177.6 195.7C177.3 196.0 171.8 191.6 165.4 185.9C159.0 180.2 147.1 169.7 139.0 162.5C131.0 155.3 108.3 135.1 88.5 117.5C68.8 99.9 51.0 84.0 48.8 82.2L45.0 78.8L45.0 187.4L45.0 296.0L32.2 296.0C20.4 296.0 19.0 295.8 14.1 293.4ZM164.5 283.3C137.8 259.2 93.3 219.4 79.2 207.0L65.0 194.5L65.0 159.2C65.0 139.9 65.2 124.0 65.5 124.0C65.8 124.0 83.3 139.4 104.3 158.2C125.4 177.1 152.8 201.5 165.2 212.5L187.9 232.5L187.9 264.2L188.0 296.0L183.2 296.0C178.6 296.0 178.3 295.7 164.5 283.3Z"
private const val NN_B = "M206.0 196.5C206.0 142.3 206.3 98.0 206.7 98.0C207.4 98.0 233.6 121.0 246.8 133.1L252.0 137.9L252.0 216.5L252.0 295.0L229.0 295.0L206.1 295.0L206.0 196.5ZM332.9 264.2C313.9 247.3 292.5 228.2 285.2 221.7L272.0 209.9L272.0 182.9L272.0 155.8L275.8 159.2C278.0 161.0 297.6 178.5 319.6 198.0C341.5 217.5 360.3 234.1 361.2 234.9C362.9 236.2 363.0 235.4 362.9 222.4L362.8 208.5L337.4 186.0C323.4 173.6 306.4 158.6 299.6 152.5C269.1 125.3 223.6 84.8 215.2 77.5L206.1 69.5L206.3 35.0L206.5 0.5L213.0 0.3L219.5 0.0L237.0 15.6C246.6 24.2 268.7 43.9 285.9 59.4C348.4 115.2 366.9 131.7 382.8 145.8C391.7 153.7 400.5 162.0 402.4 164.2C409.6 172.6 409.4 170.8 409.8 236.2L410.1 295.0L388.8 295.0L367.5 295.0L332.9 264.2Z"

/**
 * Nadeeja Nirmala's NN mark, drawn from its vector outline so it stays sharp at any size.
 * The first N is always brand blue; the second follows the text colour, so the mark reads on
 * light and dark backgrounds (the original artwork's navy N disappears on dark).
 */
@Composable
fun NnMark(
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    secondColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val a = remember { PathParser().parsePathString(NN_A).toPath() }
    val b = remember { PathParser().parsePathString(NN_B).toPath() }
    // Artwork bounds: viewBox -10 -10 430 316.
    Canvas(modifier.size(width, width * 316f / 430f)) {
        val s = size.width / 430f
        scale(s, s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            translate(10f, 10f) {
                drawPath(a, BrandBlue)
                drawPath(b, secondColor)
            }
        }
    }
}

/** "Built by [NN] Nadeeja Nirmala", the signature line under the Pixel IMS 5G name. */
@Composable
fun BuiltBy(modifier: Modifier = Modifier, markWidth: Dp = 20.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Built by", style = IosType.Footnote, color = IosColors.secondaryLabel)
        NnMark(width = markWidth)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("Nadeeja Nirmala") }
            },
            style = IosType.Footnote,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The app header shown above each main tab's title: the product name and its signature. */
@Composable
fun BrandHeader(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            buildAnnotatedString {
                append("Pixel IMS ")
                withStyle(SpanStyle(color = BrandBlue)) { append("5G") }
            },
            style = IosType.Headline,
            color = MaterialTheme.colorScheme.onSurface,
        )
        BuiltBy()
    }
}
