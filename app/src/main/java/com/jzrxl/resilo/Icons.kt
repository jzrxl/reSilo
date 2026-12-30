package com.jzrxl.resilo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class Ic {
    Back, ChevronLeft, ChevronRight, Search, List, Grid,
    Bookmark, BookmarkFilled, Pen, Plus, Close, Check, Copy, Share, Trash,
    Settings, Battery, Bolt, Play, Pause
}

@Composable
fun AppIcon(kind: Ic, tint: Color, modifier: Modifier = Modifier, iconSize: Dp = 22.dp) {
    Canvas(modifier.size(iconSize)) {
        val s = this.size.width / 24f
        val w = 1.9f * s
        val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(
                tint,
                Offset(x1 * s, y1 * s),
                Offset(x2 * s, y2 * s),
                strokeWidth = w,
                cap = StrokeCap.Round
            )
        }

        fun poly(vararg pts: Pair<Float, Float>, close: Boolean = false, fill: Boolean = false) {
            val path = Path()
            pts.forEachIndexed { i, pt ->
                if (i == 0) path.moveTo(pt.first * s, pt.second * s)
                else path.lineTo(pt.first * s, pt.second * s)
            }
            if (close) path.close()
            drawPath(path, tint, style = if (fill) Fill else stroke)
        }

        fun box(x: Float, y: Float, sz: Float, r: Float) {
            drawRoundRect(
                tint,
                Offset(x * s, y * s),
                Size(sz * s, sz * s),
                CornerRadius(r * s),
                style = stroke
            )
        }

        when (kind) {
            Ic.Back -> {
                line(19f, 12f, 5f, 12f)
                poly(11f to 6f, 5f to 12f, 11f to 18f)
            }
            Ic.ChevronLeft -> poly(15f to 5f, 8f to 12f, 15f to 19f)
            Ic.ChevronRight -> poly(9f to 5f, 16f to 12f, 9f to 19f)
            Ic.Search -> {
                drawCircle(tint, radius = 6.5f * s, center = Offset(10.5f * s, 10.5f * s), style = stroke)
                line(15.5f, 15.5f, 20f, 20f)
            }
            Ic.List -> {
                line(9f, 6f, 20f, 6f)
                line(9f, 12f, 20f, 12f)
                line(9f, 18f, 20f, 18f)
                drawCircle(tint, radius = 1.3f * s, center = Offset(4.5f * s, 6f * s))
                drawCircle(tint, radius = 1.3f * s, center = Offset(4.5f * s, 12f * s))
                drawCircle(tint, radius = 1.3f * s, center = Offset(4.5f * s, 18f * s))
            }
            Ic.Grid -> {
                box(4f, 4f, 6f, 1.5f)
                box(14f, 4f, 6f, 1.5f)
                box(4f, 14f, 6f, 1.5f)
                box(14f, 14f, 6f, 1.5f)
            }
            Ic.Bookmark -> poly(
                6f to 3.5f, 18f to 3.5f, 18f to 21f, 12f to 16.5f, 6f to 21f,
                close = true
            )
            Ic.BookmarkFilled -> poly(
                6f to 3.5f, 18f to 3.5f, 18f to 21f, 12f to 16.5f, 6f to 21f,
                close = true, fill = true
            )
            Ic.Pen -> {
                poly(4f to 20f, 5f to 15f, 16f to 4f, 20f to 8f, 9f to 19f, close = true)
                line(13f, 7f, 17f, 11f)
            }
            Ic.Plus -> {
                line(12f, 5f, 12f, 19f)
                line(5f, 12f, 19f, 12f)
            }
            Ic.Close -> {
                line(6f, 6f, 18f, 18f)
                line(18f, 6f, 6f, 18f)
            }
            Ic.Check -> poly(5f to 12.5f, 10f to 17.5f, 19f to 7f)
            Ic.Copy -> {
                box(9f, 9f, 10f, 2f)
                poly(15f to 9f, 15f to 5f, 5f to 5f, 5f to 15f, 9f to 15f)
            }
            Ic.Share -> {
                poly(12f to 15f, 12f to 4f)
                poly(8f to 8f, 12f to 4f, 16f to 8f)
                poly(5f to 12f, 5f to 20f, 19f to 20f, 19f to 12f)
            }
            Ic.Trash -> {
                line(4f, 7f, 20f, 7f)
                poly(9f to 7f, 9f to 4f, 15f to 4f, 15f to 7f)
                poly(6f to 7f, 7f to 21f, 17f to 21f, 18f to 7f)
                line(10f, 11f, 10f, 17f)
                line(14f, 11f, 14f, 17f)
            }
            Ic.Settings -> {
                for (i in 0 until 8) {
                    val a = i * (PI / 4)
                    val c = cos(a).toFloat()
                    val sn = sin(a).toFloat()
                    drawLine(
                        tint,
                        Offset((12f + c * 7.6f) * s, (12f + sn * 7.6f) * s),
                        Offset((12f + c * 10.4f) * s, (12f + sn * 10.4f) * s),
                        strokeWidth = 3.4f * s,
                        cap = StrokeCap.Butt
                    )
                }
                drawCircle(tint, radius = 7f * s, center = Offset(12f * s, 12f * s), style = stroke)
                drawCircle(tint, radius = 2.8f * s, center = Offset(12f * s, 12f * s), style = stroke)
            }
            Ic.Battery -> {
                drawRoundRect(
                    tint,
                    Offset(2f * s, 7f * s),
                    Size(17f * s, 10f * s),
                    CornerRadius(2f * s),
                    style = stroke
                )
                drawRect(tint, Offset(20.2f * s, 10.2f * s), Size(2f * s, 3.6f * s))
                drawRect(tint, Offset(4.6f * s, 9.6f * s), Size(5.2f * s, 4.8f * s))
            }
            Ic.Bolt -> poly(
                13f to 2f, 5f to 13.5f, 11f to 13.5f, 10f to 22f, 19f to 10f, 13f to 10f,
                close = true, fill = true
            )
            Ic.Play -> poly(8f to 5f, 19f to 12f, 8f to 19f, close = true, fill = true)
            Ic.Pause -> {
                line(9f, 5f, 9f, 19f)
                line(15f, 5f, 15f, 19f)
            }
        }
    }
}

@Composable
fun IconBtn(kind: Ic, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(kind, tint)
    }
}

// The reSilo mark: a small isometric book, same art as the launcher icon.
@Composable
fun LogoMark(width: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width, width * (39f / 53.7f))) {
        val s = size.width / 53.7f
        fun poly(color: Color, vararg p: Pair<Float, Float>) {
            val path = Path()
            p.forEachIndexed { i, pt ->
                val x = (pt.first - 27.15f) * s
                val y = (pt.second - 34.5f) * s
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
        }
        poly(Color(0xFF2A786F), 27.15f to 47.5f, 58.35f to 65.5f, 58.35f to 73.5f, 27.15f to 55.5f)
        poly(Color(0xFFF3EBD8), 58.35f to 65.5f, 80.85f to 52.5f, 80.85f to 60.5f, 58.35f to 73.5f)
        poly(Color(0xFF3E9C92), 58.35f to 65.5f, 80.85f to 52.5f, 80.85f to 54.3f, 58.35f to 67.3f)
        poly(Color(0xFF3E9C92), 58.35f to 71.7f, 80.85f to 58.7f, 80.85f to 60.5f, 58.35f to 73.5f)
        poly(Color(0xFFE8795F), 70.5f to 66.48f, 73.5f to 64.75f, 73.5f to 70.6f, 72f to 69f, 70.5f to 70.9f)
        poly(Color(0xFF4FB3A8), 49.65f to 34.5f, 80.85f to 52.5f, 58.35f to 65.5f, 27.15f to 47.5f)
        poly(Color(0xFF86D0C6), 50.77f to 40.34f, 70.73f to 51.86f, 57.23f to 59.66f, 37.27f to 48.14f)
        val lineColor = Color(0xFF1F5A54)
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(
                lineColor,
                Offset((x1 - 27.15f) * s, (y1 - 34.5f) * s),
                Offset((x2 - 27.15f) * s, (y2 - 34.5f) * s),
                strokeWidth = 1.6f * s,
                cap = StrokeCap.Round
            )
        }
        seg(50.46f, 44.84f, 62.94f, 52.04f)
        seg(46.64f, 47.05f, 55.37f, 52.09f)
    }
}