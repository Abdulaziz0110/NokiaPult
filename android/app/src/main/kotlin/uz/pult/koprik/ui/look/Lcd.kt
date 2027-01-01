package uz.pult.koprik.ui.look

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** LCD ning mayda katakchalari: fon ustida zo'rg'a ko'rinadigan to'r. */
@Composable
fun Modifier.pixels(): Modifier {
    val look = LocalLook.current
    val cell = with(LocalDensity.current) { 2.5.dp.roundToPx() }.coerceAtLeast(3)
    val brush = remember(cell, look) {
        val tile = ImageBitmap(cell, cell)
        val canvas = Canvas(tile)
        val paint = Paint().apply { color = look.onLcd.copy(alpha = 0.07f) }
        canvas.drawRect(0f, 0f, cell.toFloat(), 1f, paint)
        canvas.drawRect(0f, 1f, 1f, cell.toFloat(), paint)
        ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    }
    return background(look.lcd).background(brush)
}

/** Ramkali LCD ekran. [full] - ichi berilgan balandlikni to'liq egallaydi. */
@Composable
fun Lcd(modifier: Modifier = Modifier, padding: Dp = 12.dp, full: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    Box(modifier.clip(Shapes.lcd).background(look.bezel).padding(7.dp)) {
        CompositionLocalProvider(LocalContentColor provides look.onLcd) {
            Column(
                (if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).clip(Shapes.lcd).pixels().padding(padding),
                content = content,
            )
        }
    }
}

/** LCD dagi matnli nuqtali chiziq. */
@Composable
fun Dots(modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Spacer(
        modifier.fillMaxWidth().height(2.dp).drawBehind {
            val s = 2.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawRect(ink.copy(alpha = 0.55f), Offset(x, 0f), Size(s, s))
                x += s * 2.5f
            }
        }
    )
}

/** LCD dagi bitta qator: chapda yozuv, o'ngda vaqt yoki qiymat. */
@Composable
fun LcdRow(text: String, end: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Sign(icon, Modifier.padding(end = 7.dp), size = 20.dp)
        Text(text, Modifier.weight(1f), style = Words.lcdSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end.isNotEmpty()) Text(end, Modifier.padding(start = 10.dp), style = Words.lcdSmall, maxLines = 1)
    }
}

/** Ulanish kuchi kabi ustunchalar: [lit] tasi yoniq. */
@Composable
fun Bars(lit: Int, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Spacer(
        modifier.size(24.dp, 18.dp).drawBehind {
            val w = size.width / 4
            repeat(4) { i ->
                val h = size.height * (0.34f + 0.22f * i)
                drawRect(ink.copy(alpha = if (i < lit) 1f else 0.2f), Offset(i * w, size.height - h), Size(w * 0.68f, h))
            }
        }
    )
}

/** Eski telefonlardagidek to'rtburchaklardan iborat foiz chizig'i. */
@Composable
fun LcdProgress(share: Float, text: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val shown by animateFloatAsState(share.coerceIn(0f, 1f), tween(200), label = "foiz")
    Lcd(modifier.fillMaxWidth()) {
        LcdRow(text, "${(share.coerceIn(0f, 1f) * 100).roundToInt()}%")
        Spacer(Modifier.height(6.dp))
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f) }
                .drawBehind {
                    val n = 20
                    val gap = 2.dp.toPx()
                    val w = (size.width - gap * (n - 1)) / n
                    repeat(n) { i -> drawRect(look.onLcd.copy(alpha = if (i < (shown * n).roundToInt()) 1f else 0.16f), Offset(i * (w + gap), 0f), Size(w, size.height)) }
                }
        )
    }
}

/** Natija oynasi: matn LCD da, xuddi Nokia ga boradigandek. */
@Composable
fun LcdText(title: String, text: String, modifier: Modifier = Modifier, color: Color = LocalLook.current.onLcd) {
    Lcd(modifier.fillMaxWidth()) {
        Text(title, color = color, style = Words.lcd)
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Dots()
            Spacer(Modifier.height(6.dp))
            androidx.compose.foundation.text.selection.SelectionContainer { Text(text, color = color, style = Words.body) }
        }
    }
}

/** Ustma-ust LCD qatorlar. */
@Composable
fun LcdRows(modifier: Modifier = Modifier, rows: @Composable ColumnScope.() -> Unit) = Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp), content = rows)
