package uz.pult.koprik.ui.look

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uz.pult.koprik.R

/** Joy tor (klaviatura ochiq yoki telefon yonboshlagan): sarlavha va qatorlar ixchamlashadi. */
val LocalTight = staticCompositionLocalOf { false }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun isTight(): Boolean = WindowInsets.isImeVisible || LocalConfiguration.current.screenHeightDp < 460

/** Sahifa: tepasida LCD sarlavha (nomi va bosh ekrandagi klavish raqami), pastida mazmuni. */
@Composable
fun Page(
    title: String,
    digit: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalLook.current
    val backLabel = stringResource(R.string.back)
    val tight = isTight()
    val words = if (tight) Words.lcd else Words.lcdTitle
    ClockOver(lcd = true)
    Column(modifier.fillMaxSize().background(look.body)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(Shapes.strip)
                .pixels()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(start = 4.dp, end = 14.dp, top = if (tight) 0.dp else 4.dp, bottom = if (tight) 2.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides look.onLcd) {
                val tick = touch()
                Box(
                    Modifier.size(48.dp, if (tight) 40.dp else 48.dp).clip(Shapes.small).clickable(role = Role.Button) { tick(); onBack() }
                        .semantics { contentDescription = backLabel },
                    contentAlignment = Alignment.Center,
                ) { Sign(R.drawable.ic_back, size = 26.dp) }
                Text(
                    title, Modifier.weight(1f).padding(start = 6.dp).semantics { heading() },
                    style = words, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                actions()
                if (digit.isNotEmpty()) Text(digit, Modifier.padding(start = 12.dp).clearAndSetSemantics {}, style = words)
            }
        }
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            contentAlignment = Alignment.TopCenter,
        ) {
            CompositionLocalProvider(LocalTight provides tight) {
                Column(
                    Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxSize()
                        .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        .padding(start = 14.dp, end = 14.dp, top = if (tight) 8.dp else 14.dp, bottom = if (tight) 8.dp else 18.dp),
                    verticalArrangement = Arrangement.spacedBy(if (tight) 7.dp else 10.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(start = 2.dp, top = 8.dp, bottom = 2.dp).semantics { heading() }, color = LocalLook.current.ink, style = Words.name)

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = LocalLook.current.muted) = Text(text, modifier, color = color, style = Words.small)

/** Ichiga narsalar qo'yiladigan karta. */
@Composable
fun Plate(modifier: Modifier = Modifier, padding: Dp = 14.dp, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(Shapes.plate).background(LocalLook.current.key).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) { CompositionLocalProvider(LocalOnPlate provides true) { content() } }
}

/** Ro'yxat qatori. */
@Composable
fun Line(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    note: String? = null,
    noteColor: Color = LocalLook.current.muted,
    lines: Int = 2,
    dim: Boolean = false,
    onClick: (() -> Unit)? = null,
    end: @Composable () -> Unit = {},
) {
    val look = LocalLook.current
    val tick = touch()
    Row(
        modifier
            .fillMaxWidth()
            .clip(Shapes.plate)
            .background(look.key)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button) { tick(); onClick() } else Modifier)
            .heightIn(min = if (LocalTight.current) 48.dp else 62.dp)
            .padding(start = 14.dp, end = 10.dp, top = if (LocalTight.current) 2.dp else 8.dp, bottom = if (LocalTight.current) 2.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Sign(icon, size = 26.dp, tint = if (dim) look.muted else look.ink)
            Spacer(Modifier.size(14.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (dim) look.muted else look.ink, style = Words.name, maxLines = lines, overflow = TextOverflow.Ellipsis)
            if (!note.isNullOrEmpty()) Text(note, color = noteColor, style = Words.small, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        CompositionLocalProvider(LocalOnPlate provides true) {
            Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { end() }
        }
    }
}

/** Kartaning boshi: belgisi, nomi va izohi. */
@Composable
fun Head(title: String, @DrawableRes icon: Int, note: String) {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Sign(icon, size = 28.dp, tint = look.ink)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = look.ink, style = Words.name)
            Note(note)
        }
    }
}

@Composable
fun Chevron() = Sign(R.drawable.ic_next, size = 20.dp, tint = LocalLook.current.muted)

/** LCD katakchasi: ichidagi blok o'ngda va ekran yoniq - yoqilgan. */
@Composable
fun Flip(on: Boolean, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val at by animateFloatAsState(if (on) 1f else 0f, tween(120), label = "flip")
    Box(
        modifier
            .size(60.dp, 34.dp)
            .clip(Shapes.small)
            .background(look.bezel)
            .padding(3.dp)
            .clip(Shapes.small)
            .background(if (on) look.lcd else look.plateKey)
            .drawBehind {
                val w = size.width * 0.46f
                val pad = 3.dp.toPx()
                drawRect(if (on) look.onLcd else look.muted, Offset(pad + (size.width - w - 2 * pad) * at, pad), Size(w, size.height - 2 * pad))
            },
    )
}

@Composable
fun Toggle(title: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, note: String? = null, @DrawableRes icon: Int? = null) {
    val look = LocalLook.current
    val tick = touch()
    Row(
        modifier
            .fillMaxWidth()
            .clip(Shapes.plate)
            .background(if (LocalOnPlate.current) Color.Transparent else look.key)
            .toggleable(on, role = Role.Switch) { tick(); onChange(it) }
            .heightIn(min = 60.dp)
            .padding(horizontal = if (LocalOnPlate.current) 0.dp else 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Sign(icon, size = 26.dp, tint = look.ink)
            Spacer(Modifier.size(14.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = look.ink, style = Words.label)
            if (note != null) Note(note)
        }
        Spacer(Modifier.size(12.dp))
        Flip(on)
    }
}

enum class Tone { GOOD, BAD, PLAIN }

/** Sahifada turadigan xabar: belgisi, yozuvi va kerak bo'lsa klavishi. */
@Composable
fun Notice(text: String, tone: Tone = Tone.PLAIN, content: @Composable ColumnScope.() -> Unit = {}) {
    val look = LocalLook.current
    val (ink, icon) = when (tone) {
        Tone.GOOD -> look.good to R.drawable.ic_check
        Tone.BAD -> look.bad to R.drawable.ic_warning
        Tone.PLAIN -> look.ink to R.drawable.ic_info
    }
    Plate {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sign(icon, size = 26.dp, tint = ink)
            Spacer(Modifier.size(12.dp))
            Text(text, Modifier.weight(1f), color = ink, style = if (tone == Tone.PLAIN) Words.body else Words.label)
        }
        content()
    }
}

/** Yozish maydoni. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    options: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    single: Boolean = true,
    wrong: Boolean = false,
    style: TextStyle = Words.body,
    transformation: VisualTransformation = VisualTransformation.None,
    end: @Composable () -> Unit = {},
) {
    val look = LocalLook.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val back = if (LocalOnPlate.current) look.plateKey else look.key
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = hint }, textStyle = style.copy(color = look.ink), singleLine = single, maxLines = if (single) 1 else 5,
        keyboardOptions = options, keyboardActions = actions, interactionSource = source, cursorBrush = SolidColor(look.ink), visualTransformation = transformation,
        decorationBox = { inner ->
            Row(
                Modifier
                    .clip(Shapes.plate)
                    .background(back)
                    .border(2.dp, if (wrong) look.bad else if (focused) look.ink else look.line, Shapes.plate)
                    .heightIn(min = 54.dp)
                    .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = look.muted, style = Words.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                CompositionLocalProvider(LocalOnPlate provides !LocalOnPlate.current) { end() }
            }
        },
    )
}

/** Tayyor variantlar: bosilsa maydonga tushadi. */
@Composable
fun Choices(items: List<String>, chosen: String, onPick: (String) -> Unit, modifier: Modifier = Modifier, columns: Int = 2) =
    Grid(items, columns, modifier) { x -> WordKey(x, { onPick(x) }, kind = if (x == chosen) KeyKind.MAIN else KeyKind.PLAIN) }

// ---------------- ustiga chiqadigan varaqlar ----------------

internal class Layer(val content: @Composable () -> Unit)

/** Varaqlar qaysi sahifada yozilgan bo'lsa ham, oynaning eng ustida chiziladi. */
@Stable
class Layers {
    internal val shown = mutableStateListOf<Layer>()
}

private val LocalLayers = staticCompositionLocalOf<Layers?> { null }

@Composable
fun Layered(content: @Composable () -> Unit) {
    val layers = remember { Layers() }
    CompositionLocalProvider(LocalLayers provides layers) {
        Box(Modifier.fillMaxSize()) {
            // Varaq ochiq paytda o'qib beruvchi dastur uning orqasiga o'tib ketmasin.
            Box(if (layers.shown.isEmpty()) Modifier else Modifier.clearAndSetSemantics {}) { content() }
            for (layer in layers.shown) key(layer) { layer.content() }
        }
    }
}

/** Pastdan chiqadigan varaq. */
@Composable
fun Sheet(open: Boolean, onClose: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (!state.currentState && !state.targetState) return
    val layers = LocalLayers.current ?: return
    val close by rememberUpdatedState(onClose)
    val name by rememberUpdatedState(title)
    val body by rememberUpdatedState(content)
    DisposableEffect(layers) {
        val layer = Layer { Panel(state, { close() }, name) { body() } }
        layers.shown.add(layer)
        onDispose { layers.shown.remove(layer) }
    }
}

@Composable
private fun Panel(state: MutableTransitionState<Boolean>, onClose: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    val closeLabel = stringResource(R.string.close)
    BackHandler(enabled = state.targetState, onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(state, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            // O'qib beruvchi dastur uchun sarlavhadagi "Yopish" yetadi
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) { detectTapGestures { onClose() } })
        }
        AnimatedVisibility(
            state, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(220)) { it }, exit = slideOutVertically(tween(180)) { it },
        ) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 24.dp)
                    .widthIn(max = 620.dp)
                    .fillMaxWidth()
                    .clip(Shapes.sheet)
                    .background(look.body)
                    // Varaqqa tegish uning orqasidagi qorong'i fonga o'tmasin.
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } },
            ) {
                CompositionLocalProvider(LocalContentColor provides look.onLcd) {
                    Row(
                        Modifier.fillMaxWidth().pixels().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Fit(title, Words.lcdTitle, Modifier.weight(1f).semantics { heading() }, lines = 2, align = androidx.compose.ui.text.style.TextAlign.Start)
                        Box(
                            Modifier.size(48.dp).clip(Shapes.small).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = closeLabel },
                            contentAlignment = Alignment.Center,
                        ) { Sign(R.drawable.ic_close, size = 24.dp) }
                    }
                }
                Column(
                    Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
            }
        }
    }
}

/** Qaytarib bo'lmaydigan ishdan oldingi savol. */
@Composable
fun Question(open: Boolean, title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = Sheet(open, onNo, title) {
    Text(text, color = LocalLook.current.ink, style = Words.body)
    BigKey(yes, onYes, Modifier.fillMaxWidth(), KeyKind.END)
    WordKey(stringResource(R.string.cancel), onNo, Modifier.fillMaxWidth(), minHeight = 50.dp)
}

/** Pastda o'zi yo'qoladigan xabar; [action] - ko'pincha "Qaytarish", [stamp] - bir xil matn yana aytilsa ham vaqti yangidan boshlanadi. */
@Composable
fun Flash(text: String?, stamp: Any?, onGone: () -> Unit, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val look = LocalLook.current
    var shown by remember { mutableStateOf("") }
    if (text != null && text != shown) shown = text
    LaunchedEffect(stamp) {
        if (text != null) {
            delay(if (action != null) 5_000 else 2_600)
            onGone()
        }
    }
    AnimatedVisibility(text != null, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Row(
            Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(Shapes.plate)
                .background(if (look.dark) look.ink else look.bezel)
                .heightIn(min = 54.dp)
                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shown, Modifier.weight(1f).padding(vertical = 8.dp), color = if (look.dark) look.body else Color.White, style = Words.body)
            if (action != null) {
                Box(
                    Modifier.clip(Shapes.key).background(look.lcd).clickable(role = Role.Button, onClick = onAction).heightIn(min = 44.dp).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(action, color = look.onLcd, style = Words.label) }
            }
        }
    }
}
