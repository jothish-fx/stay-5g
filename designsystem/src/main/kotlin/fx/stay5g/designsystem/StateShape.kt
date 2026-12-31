package fx.stay5g.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

enum class ShapeState {
    /** On standalone 5G. The only shape with five sides. */
    Pentagon,

    /** On 5G that leans on 4G. */
    With4g,

    /** Waiting for the phone. Turns until the answer comes. */
    Checking,

    /** Connected, but not to 5G, or not known. */
    Plain,

    /** No service. */
    Hollow,
}

/**
 * Shows the connection as a shape, with a [label] and a small [note] or an [icon] in it. Hidden from TalkBack, so say the
 * same thing in text next to it. For the same reason, the label grows with the shape and not with the text setting.
 */
@Composable
fun StateShape(state: ShapeState, label: String?, modifier: Modifier = Modifier, note: String? = null, @DrawableRes icon: Int? = null) {
    val motion = MaterialTheme.motionScheme
    val shape = remember { MorphingShape(state) }
    LaunchedEffect(state) { shape.show(state, motion.slowSpatialSpec()) }

    val colors = stateColors(state)
    val fill by animateColorAsState(colors.shape, motion.slowEffectsSpec(), label = "fill")
    val content by animateColorAsState(colors.label, motion.slowEffectsSpec(), label = "content")
    val outline by animateFloatAsState(if (state == ShapeState.Hollow) 1f else 0f, motion.slowEffectsSpec(), label = "outline")

    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clearAndSetSemantics {}
            .drawBehind {
                val stroke = 3.dp.toPx()
                rotate(shape.degrees) {
                    val path = shape.path(center, (size.minDimension - stroke) / 2)
                    drawPath(path, fill)
                    if (outline > 0f) drawPath(path, content, alpha = outline.coerceAtMost(1f), style = Stroke(stroke))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val width = maxWidth
        AnimatedContent(
            targetState = Triple(label, note, icon),
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = .8f))
                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
            },
            label = "label",
        ) { (label, note, icon) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(width * .34f), tint = content)
                if (label != null) Words(label, width * if (label.length > 2) .19f else .27f, content)
                if (note != null) Words(note, width * .12f, content)
            }
        }
    }
}

@Composable
private fun Words(text: String, height: Dp, color: Color) {
    val size = with(LocalDensity.current) { height.toSp() }
    Text(text, color = color, fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
}

/**
 * A shape described by its distance from the centre in every direction. Unlike Material's Morph, it can set off for a
 * new shape from halfway between two others, so an interrupted change never jumps.
 */
private class MorphingShape(private var state: ShapeState) {
    private var from = outlineOf(state)
    private var to = from
    private val progress = Animatable(1f)
    private val rotation = Animatable(0f)
    private val path = Path()

    val degrees get() = rotation.value

    suspend fun show(new: ShapeState, spec: FiniteAnimationSpec<Float>) = kotlinx.coroutines.coroutineScope {
        if (new != state) launch { morph(new, spec) }
        val animationsOff = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (new == ShapeState.Checking && !animationsOff) {
            while (true) rotation.animateTo(rotation.targetValue + 90f, spec)
        } else {
            // Settle on the nearest position that looks upright.
            val step = if (new == ShapeState.Pentagon) 360f / 5 else 360f / COOKIE_BUMPS
            rotation.animateTo((rotation.value / step).roundToInt() * step, spec)
        }
    }

    private suspend fun morph(new: ShapeState, spec: FiniteAnimationSpec<Float>) {
        progress.stop()
        from = FloatArray(POINTS, ::radius)
        to = outlineOf(new)
        state = new
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
    }

    private fun radius(i: Int) = from[i] + (to[i] - from[i]) * progress.value

    fun path(center: Offset, size: Float): Path = path.apply {
        rewind()
        for (i in 0 until POINTS) {
            val r = radius(i) * size
            val x = center.x + r * sin(angle(i))
            val y = center.y - r * cos(angle(i))
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

private const val POINTS = 360
private const val COOKIE_BUMPS = 9
private const val TURN = 2 * PI.toFloat()

/** Clockwise from the top. */
private fun angle(i: Int) = i * TURN / POINTS

private fun outlineOf(state: ShapeState) = FloatArray(POINTS) {
    when (state) {
        ShapeState.With4g, ShapeState.Plain, ShapeState.Hollow -> .95f + .05f * cos(COOKIE_BUMPS * angle(it))
        ShapeState.Checking -> roundedPolygon(4, angle(it), inner = .78f, corner = .42f)
        ShapeState.Pentagon -> roundedPolygon(5, angle(it), inner = .87f, corner = .26f)
    }
}

/** Distance to the edge of a polygon with one corner at the top. [inner] is from the centre to the middle of a side. */
private fun roundedPolygon(sides: Int, angle: Float, inner: Float, corner: Float): Float {
    val half = TURN / sides / 2
    val fromCorner = abs((angle + half) % (2 * half) - half)
    val cornerCentre = (inner - corner) / cos(half)
    val cornerEnds = atan2(corner * sin(half), cornerCentre + corner * cos(half))
    return if (fromCorner > cornerEnds) {
        inner / cos(half - fromCorner)
    } else {
        val across = cornerCentre * sin(fromCorner)
        cornerCentre * cos(fromCorner) + sqrt(corner * corner - across * across)
    }
}

@PreviewLightDark
@Composable
private fun PentagonPreview() = StayTheme { StateShape(ShapeState.Pentagon, "5G") }

@PreviewLightDark
@Composable
private fun With4gPreview() = StayTheme { StateShape(ShapeState.With4g, "5G", note = "+4G") }
