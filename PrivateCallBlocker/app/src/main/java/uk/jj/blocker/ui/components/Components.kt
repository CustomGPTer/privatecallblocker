// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.blocker.R
import uk.jj.blocker.ui.theme.Manrope
import uk.jj.blocker.ui.theme.P

val CardShape = RoundedCornerShape(24.dp)
val ButtonShape = RoundedCornerShape(18.dp)
private val FieldShape = RoundedCornerShape(16.dp)

/** Text columns never stretch wider than this, so tablets and open folds stay easy to read. */
val MaxWidth = 620.dp

@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 18.dp, tint: Color? = null, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = P
    val fill = if (tint != null) Brush.linearGradient(listOf(tint.copy(alpha = if (p.dark) 0.20f else 0.13f), if (p.dark) p.surface else p.solid)) else Brush.linearGradient(listOf(p.surface, p.surface))
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(if (p.dark) Color.Transparent else p.solid).background(fill).border(1.dp, tint?.copy(alpha = 0.38f) ?: p.border, CardShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(padding), content = content,
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, big: Boolean = false, onClick: () -> Unit) {
    val p = P; val source = remember { MutableInteractionSource() }; val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, tween(110), label = "press")
    val a by animateFloatAsState(if (enabled) 1f else 0.38f, tween(180), label = "on")
    Box(
        modifier.scale(scale).fillMaxWidth().heightIn(min = 56.dp).clip(ButtonShape).background(Brush.linearGradient(listOf(p.ice.copy(alpha = a), p.iceDeep.copy(alpha = a))))
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), contentAlignment = Alignment.Center,
    ) { ButtonLabel(text, icon, p.onIce, big) }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, tint: Color? = null, onClick: () -> Unit) {
    val p = P; val c = tint ?: p.ice
    Box(
        modifier.fillMaxWidth().heightIn(min = 54.dp).clip(ButtonShape).background(if (p.dark) p.surface else p.solid).border(1.dp, c.copy(alpha = 0.36f), ButtonShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp), contentAlignment = Alignment.Center,
    ) { ButtonLabel(text, icon, c) }
}

@Composable
private fun ButtonLabel(text: String, icon: ImageVector?, c: Color, big: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { Icon(icon, null, tint = c, modifier = Modifier.size(if (big) 26.dp else 20.dp)); Spacer(Modifier.width(if (big) 10.dp else 8.dp)) }
    Words(text, if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge, color = c, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

/** Two buttons next to each other, or one above the other when a word wouldn't fit in half the width. */
@Composable
fun ButtonPair(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { two, c ->
    val gap = 10.dp.roundToPx(); val half = (c.maxWidth - gap) / 2
    if (two.all { it.minIntrinsicWidth(c.maxHeight) <= half }) {
        val tall = two.maxOf { it.minIntrinsicHeight(half) }; val put = two.map { it.measure(Constraints(half, half, tall, Constraints.Infinity)) }
        layout(c.maxWidth, put.maxOf { it.height }) { put.forEachIndexed { i, x -> x.placeRelative(i * (half + gap), 0) } }
    } else {
        val put = two.map { it.measure(Constraints(c.maxWidth, c.maxWidth)) }
        layout(c.maxWidth, put.sumOf { it.height } + gap * (put.size - 1)) { var y = 0; put.forEach { it.placeRelative(0, y); y += it.height + gap } }
    }
}

/** A one-line label that gets slightly smaller if it wouldn't fit, rather than losing its end. */
@Composable
fun FitLabel(text: String, style: TextStyle, colour: Color) {
    var size by remember(text, style, LocalDensity.current) { mutableFloatStateOf(1f) }
    Text(text, style = style.copy(fontSize = style.fontSize * size), color = colour, maxLines = 1, softWrap = false, onTextLayout = { if (it.hasVisualOverflow && size > 0.62f) size -= 0.04f })
}

/** Text that gets slightly smaller when its longest word would otherwise be broken over two lines, which long German or Russian words can be. */
@Composable
fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, textAlign: androidx.compose.ui.text.style.TextAlign? = null) {
    var size by remember(text, style, LocalDensity.current) { mutableFloatStateOf(1f) }
    Text(text, style = if (size == 1f) style else style.copy(fontSize = style.fontSize * size, lineHeight = style.lineHeight * size), color = color, textAlign = textAlign, modifier = modifier, onTextLayout = { r ->
        if (size > 0.68f && (0 until r.lineCount - 1).any { i -> val e = r.getLineEnd(i); e in 1 until text.length && text[e - 1].isLetter() && text[e].isLetter() && text[e].code < 0x2E80 && text[e - 1].code < 0x2E80 }) size -= 0.05f })
}

@Composable
fun Pill(text: String, colour: Color = P.ice, icon: ImageVector? = null, modifier: Modifier = Modifier) = Row(
    modifier.clip(CircleShape).background(colour.copy(alpha = 0.13f)).border(1.dp, colour.copy(alpha = 0.26f), CircleShape).padding(horizontal = 11.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) { Icon(icon, null, tint = colour, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)) }
    Text(text, fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp, color = colour)
}

/** One choice out of a few. */
@Composable
fun ToggleChip(text: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val p = P; val c = if (on) p.ice else p.faint
    Row(
        Modifier.clip(CircleShape).background(if (on) p.ice.copy(alpha = 0.15f) else Color.Transparent).border(1.dp, c.copy(alpha = if (on) 0.45f else 0.3f), CircleShape)
            .toggleable(on, enabled = enabled, role = Role.Checkbox) { onClick() }.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) { Icon(Icons.Rounded.Check, null, tint = c, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) p.text else p.muted)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.titleSmall, color = P.muted, modifier = modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp).semantics { heading() })

@Composable
fun IconTile(icon: ImageVector, tint: Color = P.ice, size: Dp = 42.dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f)) }

/** Words inside a ring, circle or tile of a fixed size stop growing at 1.3 times, or the largest text sizes would push them out of it. */
@Composable
fun InShape(content: @Composable () -> Unit) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density, minOf(d.fontScale, 1.3f)), content = content) }


@Composable
fun RowItem(icon: ImageVector, title: String, sub: String? = null, tint: Color = P.ice, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 6.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint, 40.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Words(title, MaterialTheme.typography.titleMedium, color = if (tint == P.danger) tint else P.text); if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() } else if (onClick != null) Chevron()
    }
}
@Composable fun Chevron() = Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = P.faint)

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.Words, hint: String? = null, error: String? = null, lines: Int = 1, last: Boolean = false) {
    val p = P
    val source = remember { MutableInteractionSource() }; val focused by source.collectIsFocusedAsState()
    val edge = if (error != null) p.danger else if (focused) p.ice else p.border
    Column(modifier.fillMaxWidth()) {
        TextField(
            value, { onChange(it.take(200)) }, Modifier.fillMaxWidth().border(if (focused) 1.5.dp else 1.dp, edge, FieldShape), label = { Text(label, fontFamily = Manrope) }, singleLine = lines == 1, minLines = lines, maxLines = maxOf(lines, 1), isError = error != null,
            textStyle = MaterialTheme.typography.bodyLarge, shape = FieldShape, interactionSource = source,
            keyboardOptions = KeyboardOptions(capitalization = caps, autoCorrectEnabled = false, keyboardType = type, imeAction = if (lines > 1) ImeAction.Default else if (last) ImeAction.Done else ImeAction.Next),
            colors = TextFieldDefaults.colors(focusedContainerColor = p.surface, unfocusedContainerColor = p.surface, errorContainerColor = p.surface, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                focusedLabelColor = p.ice, unfocusedLabelColor = p.muted, errorLabelColor = p.danger, cursorColor = p.ice, errorCursorColor = p.danger, focusedTextColor = p.text, unfocusedTextColor = p.text, errorTextColor = p.text),
        )
        (error ?: hint)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (error != null) p.danger else p.muted, modifier = Modifier.padding(start = 16.dp, top = 5.dp)) }
    }
}

@Composable
fun Confirm(title: String, text: String, yes: String, onNo: () -> Unit, colour: Color = P.ice, onYes: () -> Unit) = AlertDialog(onNo, { TextButton(onYes) { Text(yes, color = colour, style = MaterialTheme.typography.labelLarge) } }, dismissButton = { TextButton(onNo) { Text(stringResource(R.string.cancel), color = P.text, style = MaterialTheme.typography.labelLarge) } },
    title = { Text(title, style = MaterialTheme.typography.headlineSmall) }, text = { Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.verticalScroll(rememberScrollState())) }, containerColor = P.solid)

/** A switch. [label] is what a screen reader calls it. */
@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) { val p = P
    Switch(on, onChange, Modifier.semantics { contentDescription = label }, colors = SwitchDefaults.colors(checkedThumbColor = p.onIce, checkedTrackColor = p.ice, checkedBorderColor = p.ice, uncheckedThumbColor = p.muted, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = p.faint)) }

/** Whether the screen is too short for large pictures, as a phone on its side is. */
@Composable fun shortScreen() = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
/** A measurement for upright screens, or a smaller one on a short screen. */
@Composable fun Dp.orShort(small: Dp) = if (shortScreen()) small else this

/** A scrolling page with an optional back arrow and a button area that stays put at the bottom, or beside the words when the screen is short and wide. */
@Composable
fun Page(title: String?, onBack: (() -> Unit)? = null, bottom: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
    val beside = bottom != null && onBack == null && shortScreen() && maxWidth >= 600.dp
    @Composable fun words(m: Modifier) = Column(m.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        // Without a button area below, the page itself has to end above the phone's own buttons.
        Column(Modifier.widthIn(max = MaxWidth).fillMaxWidth().padding(horizontal = 20.dp).then(if (bottom == null || beside) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier)) {
            if (onBack == null && title != null) Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp).semantics { heading() })
            content(); Spacer(Modifier.height(24.dp))
        }
    }
    @Composable fun buttons(m: Modifier) = Column(m.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { bottom?.invoke(this) }
    if (beside) Row(Modifier.align(Alignment.Center).widthIn(max = 860.dp).fillMaxSize(), verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f)); buttons(Modifier.width(300.dp)) }
    else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (onBack != null) Row(Modifier.widthIn(max = MaxWidth).fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = P.text) }
            if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        }
        words(Modifier.weight(1f).fillMaxWidth())
        if (bottom != null) buttons(Modifier.widthIn(max = MaxWidth).fillMaxWidth())
    }
}

/** Two or three choices side by side, sharing one frame. */
@Composable
fun Segments(labels: List<String>, picked: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) { val p = P
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(ButtonShape).background(if (p.dark) p.surface else p.solid).border(1.dp, p.border, ButtonShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, t -> val on = i == picked; val a by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "seg")
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(p.ice.copy(alpha = 0.18f * a)).border(1.dp, p.ice.copy(alpha = 0.42f * a), RoundedCornerShape(14.dp)).selectable(on, role = Role.RadioButton) { onPick(i) }.padding(horizontal = 6.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                Words(t, MaterialTheme.typography.titleSmall, color = if (on) p.text else p.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
    }
}

/** A line with a switch at its end. The whole line can be tapped. */
@Composable
fun SwitchRow(title: String, sub: String?, on: Boolean, icon: ImageVector? = null, tint: Color = P.ice, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 6.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { IconTile(icon, tint, 40.dp); Spacer(Modifier.width(14.dp)) }
    Column(Modifier.weight(1f)) { Words(title, MaterialTheme.typography.titleMedium); if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
    Spacer(Modifier.width(12.dp)); val p = P
    Switch(on, null, colors = SwitchDefaults.colors(checkedThumbColor = p.onIce, checkedTrackColor = p.ice, checkedBorderColor = p.ice, uncheckedThumbColor = p.muted, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = p.faint))
}

/** A short tip on a page the first time it's opened, gone for good once it's dismissed. */
@Composable
fun Tip(id: String, title: String, text: String, modifier: Modifier = Modifier) { if (id in uk.jj.blocker.data.Repo.state.tips) return; val p = P
    GlassCard(modifier.padding(bottom = 14.dp), padding = 16.dp, tint = p.peri) { Row(verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Lightbulb, null, tint = p.peri, modifier = Modifier.padding(top = 1.dp).size(20.dp)); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 3.dp))
            Text(stringResource(R.string.got_it), style = MaterialTheme.typography.labelLarge, color = p.peri, modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { uk.jj.blocker.data.Repo.tipSeen(id) }.padding(vertical = 8.dp, horizontal = 2.dp)) }
    } } }

/** A page whose list can be any length. */
@Composable
fun ListPage(title: String?, onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) =
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), horizontalAlignment = Alignment.CenterHorizontally) {
        if (onBack != null) Row(Modifier.widthIn(max = MaxWidth).fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = P.text) }
            if (title != null) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.widthIn(max = MaxWidth).weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding())) {
            if (onBack == null && title != null) item("title") { Row(Modifier.padding(top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() }); trailing?.invoke() } }
            content()
        }
    }

/** What a page says while there's nothing on it yet. */
@Composable
fun Empty(icon: ImageVector, title: String, text: String) = Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    IconTile(icon, P.ice, 68.dp); Text(title, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 18.dp)); Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp)) }
