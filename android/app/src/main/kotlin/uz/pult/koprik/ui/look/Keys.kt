package uz.pult.koprik.ui.look

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class KeyKind {
    /** Oddiy klavish. */
    PLAIN,

    /** Ekrandagi bitta asosiy ish. */
    MAIN,

    /** Yashil go'shak: yoqish. */
    CALL,

    /** Qizil go'shak: to'xtatish va o'chirish. */
    END,
}

/** Bosilganda telefon sal tebranadi. */
@Composable
fun touch(): () -> Unit {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { { feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
}

@Composable
private fun colors(kind: KeyKind): Pair<Color, Color> {
    val look = LocalLook.current
    return when (kind) {
        KeyKind.PLAIN -> (if (LocalOnPlate.current) look.plateKey else look.key) to look.ink
        KeyKind.MAIN -> look.main to look.onMain
        KeyKind.CALL -> look.call to look.onCall
        KeyKind.END -> look.end to look.onEnd
    }
}

/** Klavish asosi: bosilganda sal kichrayadi. */
@Composable
fun Key(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: KeyKind = KeyKind.PLAIN,
    enabled: Boolean = true,
    label: String? = null,
    shape: Shape = Shapes.key,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) 0.95f else 1f, if (down) snap() else spring(stiffness = 800f), label = "key")
    val (face, ink) = colors(kind)
    val tick = touch()
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(face)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { tick(); onClick() }
            .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label }),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides ink) { content() } }
}

@Composable
fun Sign(@DrawableRes icon: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current, label: String? = null) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

/** So'zli klavish. */
@Composable
fun WordKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: KeyKind = KeyKind.PLAIN,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    minHeight: Dp = 46.dp,
    style: TextStyle = Words.label,
) = Key(onClick, modifier, kind, enabled) {
    Row(
        Modifier.heightIn(min = minHeight).padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Sign(icon, size = 22.dp)
        Fit(text, style, Modifier.weight(1f, fill = false), lines = 2)
    }
}

/** Ekranning asosiy klavishi: keng va baland. */
@Composable
fun BigKey(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: KeyKind = KeyKind.MAIN, @DrawableRes icon: Int? = null, enabled: Boolean = true) =
    WordKey(text, onClick, modifier, kind, icon, enabled, minHeight = 56.dp, style = Words.name)

/** Faqat belgili dumaloq klavish; [label] - o'qib beruvchi dasturlar uchun nomi. */
@Composable
fun SignKey(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 46.dp, kind: KeyKind = KeyKind.PLAIN, enabled: Boolean = true) =
    Key(onClick, modifier.size(size), kind, enabled, label, CircleShape) { Sign(icon, size = size * 0.48f) }

/** Telefon klavishi: raqami, belgisi va nomi. [badge] - e'tibor kerak bo'lgan narsalar soni. */
@Composable
fun PadKey(digit: String, @DrawableRes icon: Int, name: String, onClick: () -> Unit, modifier: Modifier = Modifier, badge: Int = 0) {
    val look = LocalLook.current
    Key(onClick, modifier, label = name) {
        Column(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(digit, style = Words.lcd)
                Sign(icon, size = 23.dp)
                if (badge > 0) {
                    Box(Modifier.size(20.dp).background(look.end, CircleShape), contentAlignment = Alignment.Center) {
                        Text(badge.toString(), color = look.onEnd, style = Words.tiny)
                    }
                }
            }
            Fit(name, Words.tiny)
        }
    }
}
