package uz.pult.koprik.ui.look

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import uz.pult.koprik.R

/**
 * Ko'rinish eski tugmali telefondan olingan: zaytun rang ekran (LCD) va uning ostida raqamli klavishlar.
 * Hamma sarlavha shu ekranning bir bo'lagi, hamma karta pikselli burchakka ega.
 */
@Immutable
class Look(
    val dark: Boolean,
    /** LCD: fon, qora piksel va atrofidagi ramka. */
    val lcd: Color,
    val onLcd: Color,
    val bezel: Color,
    /** Telefon korpusi va undagi yozuv. */
    val body: Color,
    val ink: Color,
    val muted: Color,
    /** Klavish va kartalar. */
    val key: Color,
    val line: Color,
    /** Asosiy klavish. */
    val main: Color,
    val onMain: Color,
    /** Yashil go'shak va qizil go'shak. */
    val call: Color,
    val onCall: Color,
    val end: Color,
    val onEnd: Color,
    /** Karta ustidagi yaxshi / yomon yozuvlar. */
    val good: Color,
    val bad: Color,
) {
    /** Karta ustidagi klavish: kartadan sal to'qroq. */
    val plateKey: Color get() = if (dark) Color(0xFF34435F) else Color(0xFFDDE4ED)
}

val LightLook = Look(
    dark = false,
    lcd = Color(0xFFA8B97A), onLcd = Color(0xFF1B2510), bezel = Color(0xFF1C2940),
    body = Color(0xFFCBD3DE), ink = Color(0xFF15202F), muted = Color(0xFF414E61),
    key = Color(0xFFF4F7FA), line = Color(0xFFB2BDCB),
    main = Color(0xFF20365C), onMain = Color.White,
    call = Color(0xFF17703C), onCall = Color.White, end = Color(0xFFAF2F26), onEnd = Color.White,
    good = Color(0xFF17703C), bad = Color(0xFFA32A22),
)

val DarkLook = Look(
    dark = true,
    lcd = Color(0xFFA0B262), onLcd = Color(0xFF151D0B), bezel = Color(0xFF04070D),
    body = Color(0xFF121A28), ink = Color(0xFFE7ECF3), muted = Color(0xFFA9B5C6),
    key = Color(0xFF233048), line = Color(0xFF3A4962),
    main = Color(0xFFBFD4F5), onMain = Color(0xFF14233D),
    call = Color(0xFF62C98F), onCall = Color(0xFF06220F), end = Color(0xFFFF958A), onEnd = Color(0xFF3B0703),
    good = Color(0xFF7BD9A3), bad = Color(0xFFFFA79E),
)

val LocalLook = staticCompositionLocalOf { LightLook }

/** Karta ichida true. */
val LocalOnPlate = staticCompositionLocalOf { false }

private val Ubuntu = FontFamily(Font(R.font.ubuntu_400, FontWeight.Normal), Font(R.font.ubuntu_700, FontWeight.Bold))
private val Pixel = FontFamily(Font(R.font.handjet))
private val Tight = PlatformTextStyle(includeFontPadding = false)

/** Ubuntu Sans - oddiy matn; Handjet (piksel) - LCD dagi yozuvlar, raqamlar va vaqtlar. */
object Words {
    val title = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp)
    val name = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 23.sp)
    val label = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
    val body = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp)
    val small = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val tiny = TextStyle(fontFamily = Ubuntu, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp)

    val lcdHuge = TextStyle(fontFamily = Pixel, fontSize = 48.sp, lineHeight = 48.sp, platformStyle = Tight)
    val lcdTitle = TextStyle(fontFamily = Pixel, fontSize = 32.sp, lineHeight = 34.sp, platformStyle = Tight)
    val lcd = TextStyle(fontFamily = Pixel, fontSize = 23.sp, lineHeight = 26.sp, platformStyle = Tight)
    val lcdSmall = TextStyle(fontFamily = Pixel, fontSize = 20.sp, lineHeight = 23.sp, platformStyle = Tight)
}

/** Ikki zinali pikselli burchak. [top]/[bottom] - qaysi burchaklar kesiladi. */
class PixelShape(private val step: Dp, private val top: Boolean = true, private val bottom: Boolean = true) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { step.toPx() }.coerceAtMost(minOf(size.width, size.height) / 4)
        val t = if (top) s else 0f
        val b = if (bottom) s else 0f
        val w = size.width
        val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(0f, 2 * t)
            lineTo(t, 2 * t); lineTo(t, t); lineTo(2 * t, t); lineTo(2 * t, 0f)
            lineTo(w - 2 * t, 0f); lineTo(w - 2 * t, t); lineTo(w - t, t); lineTo(w - t, 2 * t); lineTo(w, 2 * t)
            lineTo(w, h - 2 * b)
            lineTo(w - b, h - 2 * b); lineTo(w - b, h - b); lineTo(w - 2 * b, h - b); lineTo(w - 2 * b, h)
            lineTo(2 * b, h); lineTo(2 * b, h - b); lineTo(b, h - b); lineTo(b, h - 2 * b); lineTo(0f, h - 2 * b)
            close()
        })
    }
}

object Shapes {
    /** Karta, maydon va ro'yxat qatori. */
    val plate = PixelShape(3.dp)
    val small = PixelShape(2.dp)
    val lcd = PixelShape(4.dp)
    val strip = PixelShape(4.dp, top = false)
    val sheet = PixelShape(4.dp, bottom = false)

    /** Klavish: telefon tugmasidek kapsula. */
    val key = RoundedCornerShape(percent = 50)
}

@Composable
fun KoprikLook(content: @Composable () -> Unit) {
    val look = if (isSystemInDarkTheme()) DarkLook else LightLook
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !look.dark || onLcdStrip
                isAppearanceLightNavigationBars = !look.dark
            }
        }
    }
    // Material faqat xatti-harakat uchun (matn tanlash, bosish to'lqini): rangi shu yerdagidek.
    val scheme = if (look.dark) {
        darkColorScheme(primary = look.main, onPrimary = look.onMain, background = look.body, onBackground = look.ink, surface = look.key, onSurface = look.ink, error = look.bad)
    } else {
        lightColorScheme(primary = look.main, onPrimary = look.onMain, background = look.body, onBackground = look.ink, surface = look.key, onSurface = look.ink, error = look.bad)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalLook provides look, LocalContentColor provides look.ink, LocalTextStyle provides Words.body, content = content)
    }
}

/** Soat va batareya ostida hozir LCD sarlavha turibdimi (bosh ekranda - yo'q, qorong'i mavzuda belgilar oq bo'lishi kerak). */
private var onLcdStrip = false

/** Soat va batareya belgilarining rangi: LCD sarlavha ustida har doim to'q. */
@Composable
fun ClockOver(lcd: Boolean) {
    val view = LocalView.current
    val look = LocalLook.current
    if (view.isInEditMode) return
    SideEffect {
        onLcdStrip = lcd
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !look.dark || lcd
    }
}
