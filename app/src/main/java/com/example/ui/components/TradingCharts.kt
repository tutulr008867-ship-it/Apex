package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CandleBar
import com.example.model.TechnicalSnapshot
import com.example.ui.theme.BearRed
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenBright
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DividerNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.PurpleAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
fun MiniSparklineChart(
    points: List<Double>,
    isBullish: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (isBullish) BullGreenBright else BearRed
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = points.minOrNull() ?: 0.0
        val maxVal = points.maxOrNull() ?: 1.0
        val range = (maxVal - minVal).coerceAtLeast(1e-9)
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = size.height - ((v - minVal) / range).toFloat() * (size.height * 0.84f) - size.height * 0.08f
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun GoldBarHistogramChart(
    modifier: Modifier = Modifier
) {
    val barRatios = listOf(0.24f, 0.36f, 0.31f, 0.52f, 0.44f, 0.68f, 0.59f, 0.85f, 0.96f)
    Canvas(modifier = modifier) {
        val count = barRatios.size
        val slotW = size.width / count
        val barW = slotW * 0.62f
        barRatios.forEachIndexed { i, ratio ->
            val h = size.height * ratio
            val x = i * slotW + (slotW - barW) / 2f
            val y = size.height - h
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(GoldBright, GoldPrimary)),
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
    }
}

@Composable
fun CandlestickProChart(
    bars: List<CandleBar>,
    technical: TechnicalSnapshot,
    showEma: Boolean = true,
    showEma26: Boolean = false,
    showBollinger: Boolean = false,
    showVwap: Boolean = false,
    showFib: Boolean = false,
    showSupertrend: Boolean = false,
    decimals: Int = 2,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(220.dp)
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier) {
        val visibleCount = min(56, bars.size)
        if (visibleCount < 4) return@Canvas

        val startIdx = bars.size - visibleCount
        val slice = bars.subList(startIdx, bars.size)
        val ema9Slice = technical.ema9Series.takeLast(visibleCount)
        val ema21Slice = technical.ema21Series.takeLast(visibleCount)
        val ema26Slice = technical.ema26Series.takeLast(visibleCount)

        val axisWidth = 62.dp.toPx()
        val chartW = (size.width - axisWidth).coerceAtLeast(40f)
        val chartH = size.height

        var minP = slice.minOf { it.low }
        var maxP = slice.maxOf { it.high }
        if (showBollinger) {
            minP = min(minP, technical.bbLower)
            maxP = max(maxP, technical.bbUpper)
        }
        val pad = (maxP - minP).coerceAtLeast(1e-6) * 0.08
        minP -= pad
        maxP += pad
        val priceRange = (maxP - minP).coerceAtLeast(1e-6)

        fun yFor(price: Double): Float {
            return (chartH - ((price - minP) / priceRange) * chartH).toFloat()
        }

        // Horizontal grid lines + price labels
        val gridRows = 4
        for (g in 0..gridRows) {
            val frac = g.toFloat() / gridRows
            val y = chartH * (0.1f + frac * 0.8f)
            drawLine(
                color = DividerNavy,
                start = Offset(0f, y),
                end = Offset(chartW, y),
                strokeWidth = 1.dp.toPx()
            )
            val priceAtLine = maxP - ((y / chartH) * priceRange)
            val label = when (decimals) {
                5 -> "%.5f".format(priceAtLine)
                4 -> "%.4f".format(priceAtLine)
                3 -> "%.3f".format(priceAtLine)
                else -> "%,.2f".format(priceAtLine)
            }
            val measured = textMeasurer.measure(
                label,
                style = TextStyle(color = TextMuted, fontSize = 9.sp)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(chartW + 4.dp.toPx(), (y - measured.size.height / 2f).coerceIn(0f, chartH - measured.size.height))
            )
        }

        // Optional Bollinger / VWAP / Fib levels
        if (showBollinger) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            drawLine(CyanAccent.copy(alpha = 0.65f), Offset(0f, yFor(technical.bbUpper)), Offset(chartW, yFor(technical.bbUpper)), 1.2.dp.toPx(), pathEffect = dash)
            drawLine(CyanAccent.copy(alpha = 0.65f), Offset(0f, yFor(technical.bbLower)), Offset(chartW, yFor(technical.bbLower)), 1.2.dp.toPx(), pathEffect = dash)
        }
        if (showVwap) {
            drawLine(PurpleAccent.copy(alpha = 0.8f), Offset(0f, yFor(technical.vwap)), Offset(chartW, yFor(technical.vwap)), 1.4.dp.toPx())
        }
        if (showSupertrend && technical.supertrendLevel > 0.0) {
            val stColor = if (technical.supertrendBullish) BullGreenBright else BearRed
            val stY = yFor(technical.supertrendLevel)
            if (stY in 0f..chartH) {
                val dashSt = PathEffect.dashPathEffect(floatArrayOf(10f, 5f), 0f)
                drawLine(stColor.copy(alpha = 0.85f), Offset(0f, stY), Offset(chartW, stY), 1.5.dp.toPx(), pathEffect = dashSt)
            }
        }
        if (showFib) {
            technical.fibLevels.forEach { (_, lvl) ->
                val fy = yFor(lvl)
                if (fy in 0f..chartH) {
                    drawLine(GoldPrimary.copy(alpha = 0.35f), Offset(0f, fy), Offset(chartW, fy), 0.9.dp.toPx())
                }
            }
        }

        // Candles
        val stepW = chartW / visibleCount
        val bodyW = (stepW * 0.62f).coerceIn(2.5.dp.toPx(), 10.dp.toPx())
        slice.forEachIndexed { idx, bar ->
            val cx = idx * stepW + stepW / 2f
            val isBull = bar.close >= bar.open
            val color = if (isBull) BullGreenBright else BearRed

            drawLine(
                color = color,
                start = Offset(cx, yFor(bar.high)),
                end = Offset(cx, yFor(bar.low)),
                strokeWidth = 1.2.dp.toPx()
            )
            val topY = yFor(max(bar.open, bar.close))
            val botY = yFor(min(bar.open, bar.close))
            val bodyH = max(botY - topY, 1.8.dp.toPx())
            drawRect(
                color = color,
                topLeft = Offset(cx - bodyW / 2f, topY),
                size = Size(bodyW, bodyH)
            )
        }

        // EMA 9 (ElectricBlue) & EMA 21 (GoldPrimary) overlays
        if (showEma && ema9Slice.size == visibleCount && ema21Slice.size == visibleCount) {
            val p9 = Path()
            val p21 = Path()
            for (i in 0 until visibleCount) {
                val cx = i * stepW + stepW / 2f
                val y9 = yFor(ema9Slice[i])
                val y21 = yFor(ema21Slice[i])
                if (i == 0) {
                    p9.moveTo(cx, y9)
                    p21.moveTo(cx, y21)
                } else {
                    p9.lineTo(cx, y9)
                    p21.lineTo(cx, y21)
                }
            }
            drawPath(p9, color = ElectricBlue, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
            drawPath(p21, color = GoldPrimary, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
        }
        if (showEma26 && ema26Slice.size == visibleCount) {
            val p26 = Path()
            for (i in 0 until visibleCount) {
                val cx = i * stepW + stepW / 2f
                val y26 = yFor(ema26Slice[i])
                if (i == 0) p26.moveTo(cx, y26) else p26.lineTo(cx, y26)
            }
            drawPath(p26, color = CyanAccent, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
        }

        // Live Current Price Tag Pill on right axis
        val lastPrice = slice.last().close
        val liveY = yFor(lastPrice).coerceIn(10.dp.toPx(), chartH - 10.dp.toPx())
        val dashLive = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        drawLine(
            color = BullGreenBright.copy(alpha = 0.7f),
            start = Offset(0f, liveY),
            end = Offset(chartW, liveY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dashLive
        )
        drawRoundRect(
            color = BullGreen,
            topLeft = Offset(chartW + 2.dp.toPx(), liveY - 9.dp.toPx()),
            size = Size(axisWidth - 4.dp.toPx(), 18.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        val liveLabel = when (decimals) {
            5 -> "%.5f".format(lastPrice)
            4 -> "%.4f".format(lastPrice)
            3 -> "%.3f".format(lastPrice)
            else -> "%,.2f".format(lastPrice)
        }
        val liveMeasured = textMeasurer.measure(
            liveLabel,
            style = TextStyle(color = TextPrimary, fontSize = 9.sp)
        )
        drawText(
            textLayoutResult = liveMeasured,
            topLeft = Offset(chartW + 5.dp.toPx(), liveY - liveMeasured.size.height / 2f)
        )
    }
}

@Composable
fun RsiSubChart(
    rsiSeries: List<Double>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(58.dp)
) {
    Canvas(modifier = modifier) {
        val slice = rsiSeries.takeLast(56)
        if (slice.size < 2) return@Canvas
        val w = size.width - 28.dp.toPx()
        val h = size.height

        fun yFor(v: Double) = (h - (v.coerceIn(0.0, 100.0) / 100.0) * h).toFloat()
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        drawLine(DividerNavy, Offset(0f, yFor(70.0)), Offset(w, yFor(70.0)), 1.dp.toPx(), pathEffect = dash)
        drawLine(DividerNavy, Offset(0f, yFor(30.0)), Offset(w, yFor(30.0)), 1.dp.toPx(), pathEffect = dash)

        val stepX = w / (slice.size - 1)
        val path = Path()
        slice.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = yFor(v)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = PurpleAccent, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun MacdSubChart(
    macdLine: List<Double>,
    signalLine: List<Double>,
    hist: List<Double>,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(64.dp)
) {
    Canvas(modifier = modifier) {
        val count = min(56, min(macdLine.size, min(signalLine.size, hist.size)))
        if (count < 2) return@Canvas
        val mSlice = macdLine.takeLast(count)
        val sSlice = signalLine.takeLast(count)
        val hSlice = hist.takeLast(count)

        val maxAbs = max(
            max(mSlice.maxOf { abs(it) }, sSlice.maxOf { abs(it) }),
            hSlice.maxOf { abs(it) }
        ).coerceAtLeast(1e-6)

        val w = size.width - 28.dp.toPx()
        val h = size.height
        val midY = h / 2f
        drawLine(DividerNavy, Offset(0f, midY), Offset(w, midY), 1.dp.toPx())

        fun yFor(v: Double) = (midY - (v / maxAbs) * (h * 0.42)).toFloat()

        val slotW = w / count
        val barW = (slotW * 0.55f).coerceAtLeast(1.5.dp.toPx())
        hSlice.forEachIndexed { idx, v ->
            val cx = idx * slotW + slotW / 2f
            val y = yFor(v)
            val color = if (v >= 0) BullGreen else BearRed
            drawRect(
                color = color.copy(alpha = 0.78f),
                topLeft = Offset(cx - barW / 2f, min(midY, y)),
                size = Size(barW, max(abs(y - midY), 1.dp.toPx()))
            )
        }

        val mPath = Path()
        val sPath = Path()
        for (i in 0 until count) {
            val cx = i * slotW + slotW / 2f
            if (i == 0) {
                mPath.moveTo(cx, yFor(mSlice[i]))
                sPath.moveTo(cx, yFor(sSlice[i]))
            } else {
                mPath.lineTo(cx, yFor(mSlice[i]))
                sPath.lineTo(cx, yFor(sSlice[i]))
            }
        }
        drawPath(mPath, color = ElectricBlue, style = Stroke(width = 1.4.dp.toPx()))
        drawPath(sPath, color = GoldPrimary, style = Stroke(width = 1.4.dp.toPx()))
    }
}

@Composable
fun SplashGlobeBackdrop(
    modifier: Modifier = Modifier.fillMaxSize()
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val radius = size.width * 0.62f
        val cy = size.height + radius * 0.34f

        // Glowing blue radial atmosphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ElectricBlue.copy(alpha = 0.42f),
                    CyanAccent.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = Offset(cx, cy - radius * 0.35f),
                radius = radius * 1.1f
            ),
            radius = radius * 1.1f,
            center = Offset(cx, cy - radius * 0.35f)
        )

        // Meridian & latitude wire arcs
        drawCircle(
            color = ElectricBlue.copy(alpha = 0.45f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 1.8.dp.toPx())
        )
        for (ring in listOf(0.82f, 0.64f, 0.46f)) {
            drawOval(
                color = CyanAccent.copy(alpha = 0.22f),
                topLeft = Offset(cx - radius * ring, cy - radius),
                size = Size(radius * 2f * ring, radius * 2f),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        // Network nodes along top visible arc
        val angles = listOf(225.0, 242.0, 258.0, 274.0, 290.0, 308.0)
        val pts = angles.map { deg ->
            val rad = Math.toRadians(deg)
            Offset(
                cx + (radius * 0.86f * cos(rad)).toFloat(),
                cy + (radius * 0.86f * sin(rad)).toFloat()
            )
        }
        for (i in 0 until pts.size - 1) {
            drawLine(
                color = CyanAccent.copy(alpha = 0.35f),
                start = pts[i],
                end = pts[i + 1],
                strokeWidth = 1.dp.toPx()
            )
        }
        pts.forEach { p ->
            drawCircle(color = CyanAccent, radius = 3.dp.toPx(), center = p)
        }
    }
}
