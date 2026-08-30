package com.wiredin.theftprotection.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wiredin.theftprotection.ui.theme.WiredMutedText
import com.wiredin.theftprotection.ui.theme.WiredWhite

// Hand-authored 5-wide x 7-tall bitmap glyphs for a genuine blocky/pixel look (no bundled
// font file needed, works fully offline). Only the letters actually used in "WIRED IN" are
// defined. '1' = filled pixel, '0' = empty.
private val GLYPH_W = listOf(
    "10001",
    "10001",
    "10001",
    "10101",
    "10101",
    "11011",
    "10001"
)
private val GLYPH_I = listOf(
    "11111",
    "00100",
    "00100",
    "00100",
    "00100",
    "00100",
    "11111"
)
private val GLYPH_R = listOf(
    "11110",
    "10001",
    "10001",
    "11110",
    "10100",
    "10010",
    "10001"
)
private val GLYPH_E = listOf(
    "11111",
    "10000",
    "10000",
    "11110",
    "10000",
    "10000",
    "11111"
)
private val GLYPH_D = listOf(
    "11110",
    "10001",
    "10001",
    "10001",
    "10001",
    "10001",
    "11110"
)
private val GLYPH_N = listOf(
    "10001",
    "11001",
    "10101",
    "10101",
    "10011",
    "10001",
    "10001"
)
private val GLYPH_BLANK = List(7) { "00000" }

private fun glyphFor(c: Char): List<String> = when (c) {
    'W' -> GLYPH_W
    'I' -> GLYPH_I
    'R' -> GLYPH_R
    'E' -> GLYPH_E
    'D' -> GLYPH_D
    'N' -> GLYPH_N
    else -> GLYPH_BLANK
}

@Composable
fun PixelTitle(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        PixelText(text = "WIRED IN")
        Text(
            text = "Theft Protection",
            color = WiredMutedText,
            fontFamily = FontFamily.SansSerif,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun PixelText(text: String, pixelSize: androidx.compose.ui.unit.Dp = 5.dp) {
    val cols = 5
    val rows = 7
    val glyphGap = pixelSize
    val glyphs = text.map { glyphFor(it) }
    val totalWidth = pixelSize * (cols * glyphs.size + (glyphs.size - 1))
    val totalHeight = pixelSize * rows

    Canvas(
        modifier = Modifier
            .width(totalWidth)
            .height(totalHeight)
    ) {
        val px = pixelSize.toPx()
        glyphs.forEachIndexed { glyphIndex, glyph ->
            val glyphOffsetX = glyphIndex * (cols + 1) * px
            glyph.forEachIndexed { row, bits ->
                bits.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        drawRect(
                            color = WiredWhite,
                            topLeft = Offset(glyphOffsetX + col * px, row * px),
                            size = Size(px * 0.88f, px * 0.88f)
                        )
                    }
                }
            }
        }
    }
}
