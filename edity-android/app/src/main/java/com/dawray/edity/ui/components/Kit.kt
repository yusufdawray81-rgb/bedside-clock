package com.dawray.edity.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dawray.edity.ui.theme.EdityColors
import com.dawray.edity.ui.theme.EditySpace
import com.dawray.edity.ui.theme.Motion
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- touch

/** The soft light under a finger: there on touch-down, fading once it lifts. */
object TouchGlow : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Glow(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 7

    private class Glow(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val alpha = Animatable(0f)
        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> launch { alpha.animateTo(0.09f, tween(60)) }
                        is PressInteraction.Release, is PressInteraction.Cancel -> launch { alpha.animateTo(0f, tween(260)) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (alpha.value > 0f) drawRect(Color.White, alpha = alpha.value)
        }
    }
}

/** Something that gives a little under the finger, straight away, and springs back. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.press(enabled: Boolean = true, scale: Float = 0.96f, onLongClick: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) scale else 1f, if (down) tween(100) else Motion.lively(), label = "press")
    graphicsLayer { scaleX = s; scaleY = s }
        .combinedClickable(source, indication = null, enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
}

/** A light tick, for a choice that changed. */
@Composable
fun rememberTick(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
}

// ---------------------------------------------------------------- glass

/** What's on screen under a glass bar, so the bar can blur it. */
class Backdrop internal constructor(internal val layer: GraphicsLayer)

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** Marks the content that passes under the glass. */
fun Modifier.backdrop(b: Backdrop): Modifier = drawWithContent {
    b.layer.record { this@drawWithContent.drawContent() }
    drawLayer(b.layer)
}

/** Dark glass: the screen behind it, blurred, with a thin bright edge. Older phones get a near-solid dark bar. */
fun Modifier.glass(b: Backdrop, shape: Shape): Modifier = composed {
    val blurred = rememberGraphicsLayer()
    val at = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    val clear = Build.VERSION.SDK_INT >= 31
    onGloballyPositioned { at.value = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (clear) {
                val r = 28.dp.toPx()
                blurred.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                blurred.record { translate(-at.value.x, -at.value.y) { drawLayer(b.layer) } }
                drawLayer(blurred)
            }
            drawRect(EdityColors.Surface.copy(alpha = if (clear) 0.72f else 0.97f))
        }
        .border(0.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f))), shape)
}

// ---------------------------------------------------------------- page furniture

/** The big title at the top of a tab, with its buttons on the right. */
@Composable
fun LargeTitle(text: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(start = EditySpace.edge, end = EditySpace.m, top = 16.dp, bottom = 12.dp).heightIn(min = EditySpace.touch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

/** A round button with one icon: 44 dp, so it's easy to hit. */
@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, filled: Boolean = true, tint: Color = EdityColors.Cream) {
    Box(
        modifier
            .size(EditySpace.touch)
            .press(enabled = enabled, scale = 0.9f, onClick = onClick)
            .clip(CircleShape)
            .background(if (filled) EdityColors.SurfaceHigh.copy(alpha = 0.85f) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = if (enabled) tint else EdityColors.SurfaceTop, modifier = Modifier.size(22.dp)) }
}

/** A small heading over a group. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() })
}

/** Quiet words under a group. */
@Composable
fun GroupNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted, modifier = modifier.padding(horizontal = 4.dp, vertical = 8.dp))
}

/** Rows that belong together, on one card. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(EditySpace.radius)).background(EdityColors.Surface), content = content)
}

/** The hairline between two rows, starting where the words do. */
@Composable
fun RowLine(start: Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(0.75.dp).background(EdityColors.Line))
}

/** What sits at the end of a row. */
enum class RowEnd { None, Chevron, Check, Empty }

/** One row of a group: an icon if it helps, a title, a line under it, and what a tap does. */
@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    value: String? = null,
    icon: ImageVector? = null,
    end: RowEnd = RowEnd.None,
    titleColor: Color = EdityColors.Cream,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val base = if (onClick == null) modifier else when (end) {
        RowEnd.Check, RowEnd.Empty -> modifier.selectable(selected = end == RowEnd.Check, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        else -> modifier.press(enabled = enabled, scale = 0.985f, onClick = onClick)
    }
    Row(
        base.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(EdityColors.SurfaceHigh), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = EdityColors.Golden, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = EdityColors.Muted, modifier = Modifier.padding(top = 2.dp))
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
        }
        when (end) {
            RowEnd.Chevron -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = EdityColors.Muted, modifier = Modifier.padding(start = 4.dp).size(22.dp))
            RowEnd.Check -> Icon(Icons.Rounded.Check, contentDescription = "Picked", tint = EdityColors.Golden, modifier = Modifier.padding(start = 12.dp).size(22.dp))
            RowEnd.Empty -> Spacer(Modifier.padding(start = 12.dp).size(22.dp))
            RowEnd.None -> {}
        }
    }
}

/** A few choices in one bar; the highlight slides to the one you tap. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tick = rememberTick()
    BoxWithConstraints(
        modifier.fillMaxWidth().height(EditySpace.touch).clip(RoundedCornerShape(EditySpace.inner)).background(EdityColors.SurfaceHigh).padding(3.dp),
    ) {
        val each = maxWidth / options.size
        val x by animateDpAsState(each * selected, Motion.smooth(), label = "segment")
        Box(Modifier.offset(x = x).width(each).fillMaxHeight().clip(RoundedCornerShape(9.dp)).background(EdityColors.SurfaceTop))
        Row(Modifier.fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = i == selected, interactionSource = null, indication = null, role = Role.RadioButton) { if (i != selected) { tick(); onSelect(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i == selected) EdityColors.Cream else EdityColors.Muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
        }
    }
}

/** A small pill you can pick. */
@Composable
fun Pill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, fontFamily: androidx.compose.ui.text.font.FontFamily? = null) {
    Box(
        modifier
            .press(onClick = onClick)
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) EdityColors.Golden else EdityColors.SurfaceHigh)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall.let { if (fontFamily != null) it.copy(fontFamily = fontFamily) else it },
            color = if (selected) EdityColors.Navy else EdityColors.Cream,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------- sheets

/** Every panel that slides up: the same corners, grabber and colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditySheet(
    onDismissRequest: () -> Unit,
    /** While true a swipe or a tap outside doesn't close it (something is running). */
    locked: Boolean = false,
    /** False keeps the video behind it at full brightness, for tools that change how it looks. */
    dim: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stay by rememberUpdatedState(locked)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { !stay })
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = EdityColors.Sheet,
        scrimColor = if (dim) Color.Black.copy(alpha = 0.5f) else Color.Transparent,
        tonalElevation = 0.dp,
        dragHandle = { Box(Modifier.padding(top = 8.dp, bottom = 10.dp).size(36.dp, 5.dp).clip(CircleShape).background(EdityColors.SurfaceTop)) },
        content = content,
    )
}

/** A sheet's title, with Done on the right when there's something to finish. */
@Composable
fun SheetTitle(title: String, note: String? = null, onDone: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = if (note == null) 14.dp else 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        if (onDone != null) TextAction("Done", onDone)
    }
    if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = EdityColors.Muted, modifier = Modifier.padding(bottom = 14.dp))
}

/** Words you can tap. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = EdityColors.Golden, enabled: Boolean = true) {
    Box(modifier.press(enabled = enabled, onClick = onClick).heightIn(min = EditySpace.touch).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) color else EdityColors.Muted)
    }
}

/** A box to type in. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", singleLine: Boolean = true, minLines: Int = 1, keyboard: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default, actions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default, focus: androidx.compose.ui.focus.FocusRequester? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(EditySpace.inner)).background(EdityColors.SurfaceHigh).heightIn(min = 48.dp).padding(start = 14.dp, end = if (trailing == null) 14.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
            if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = EdityColors.Muted)
            androidx.compose.foundation.text.BasicTextField(
                value, onChange, singleLine = singleLine, minLines = if (singleLine) 1 else minLines,
                textStyle = MaterialTheme.typography.bodyLarge, cursorBrush = androidx.compose.ui.graphics.SolidColor(EdityColors.Golden),
                keyboardOptions = keyboard, keyboardActions = actions,
                modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
            )
        }
        trailing?.invoke()
    }
}

/** Tiles in even columns that fill the width; [tile] gets how wide each one is. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Tiles(columns: Int, modifier: Modifier = Modifier, gap: Dp = 8.dp, tile: @Composable (Dp) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val each = (maxWidth - gap * (columns - 1)) / columns - 0.1.dp
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) { tile(each) }
    }
}

/** A thin gold bar filling up. */
@Composable
fun GoldBar(progress: Float, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), Motion.smooth(), label = "bar")
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(EdityColors.SurfaceTop)) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(EdityColors.Golden))
    }
}

/** A slider with a thin track and a round white thumb. When the range has a middle, it fills from there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditySlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier) {
    androidx.compose.material3.Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        modifier = modifier,
        thumb = { Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(Color.White)) },
        track = {
            Box(
                Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(EdityColors.SurfaceTop).drawBehind {
                    val span = range.endInclusive - range.start
                    val zero = ((0f.coerceIn(range) - range.start) / span) * size.width
                    val at = ((value - range.start) / span) * size.width
                    drawRect(EdityColors.Golden, Offset(minOf(zero, at), 0f), androidx.compose.ui.geometry.Size(kotlin.math.abs(at - zero), size.height))
                },
            )
        },
    )
}

/** A slider with its name before it and its value after. */
@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
        EditySlider(value, onChange, range, Modifier.weight(1f))
        Text(
            "${(value * 100).toInt()}",
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = EdityColors.Muted,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
    }
}
