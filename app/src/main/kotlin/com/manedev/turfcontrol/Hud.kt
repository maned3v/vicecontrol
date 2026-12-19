package com.manedev.turfcontrol

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manedev.turfcontrol.render.GameRenderer
import kotlin.math.abs
import kotlin.math.max

// Elementi dell'HUD ripresi dalle illustrazioni della guida: contatori con icona, badge con la
// dimensione della folla sopra i capi, reputazione. Tutto vettoriale.

internal enum class CounterIcon { CLOCK, MEMBERS, CASH }

/**
 * Contatore senza sfondo: icona e valore accostati. L'orologio sta a sinistra del tempo, le altre
 * icone a destra del loro valore; [caption] è una seconda riga piccola sotto il valore.
 */
@Composable
internal fun HudCounter(
    icon: CounterIcon,
    value: String,
    description: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    caption: String? = null,
    captionColor: Color = Color.White,
) {
    val iconFirst = icon == CounterIcon.CLOCK
    Row(
        modifier.height(36.dp).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val picture = @Composable {
            Canvas(Modifier.size(32.dp)) {
                when (icon) {
                    CounterIcon.CLOCK -> drawStopwatch()
                    CounterIcon.MEMBERS -> drawMembers(tint)
                    CounterIcon.CASH -> drawCash()
                }
            }
        }
        if (iconFirst) picture()
        Column(horizontalAlignment = if (iconFirst) Alignment.Start else Alignment.End) {
            OutlinedText(value, fontSize = 19.sp, outlineWidth = 2.5.dp, maxLines = 1, tabular = true)
            if (caption != null) {
                OutlinedText(caption, color = captionColor, fontSize = 9.sp, outlineWidth = 1.5.dp, maxLines = 1)
            }
        }
        if (!iconFirst) picture()
    }
}

/** Unico comando dell'HUD: tre linee senza sfondo, con un'area di tocco di 48 dp. */
@Composable
internal fun HudMenuButton(description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = description,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Canvas(Modifier.padding(end = 3.dp).size(width = 26.dp, height = 22.dp)) {
            val t = 4.dp.toPx()
            for ((color, width) in listOf(Ui.Ink to t + 2.5.dp.toPx(), Color.White to t)) {
                for (k in 0..2) {
                    val y = t / 2 + (size.height - t) * k / 2
                    drawLine(color, Offset(t / 2, y), Offset(size.width - t / 2, y), width, StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.inked(path: Path, fill: Color, width: Float = size.minDimension * 0.05f) {
    drawPath(path, fill)
    drawPath(path, Ui.Ink, style = Stroke(width, join = StrokeJoin.Round, cap = StrokeCap.Round))
}

private fun DrawScope.inkedCircle(fill: Color, radius: Float, center: Offset, width: Float = size.minDimension * 0.05f) {
    drawCircle(fill, radius, center)
    drawCircle(Ui.Ink, radius, center, style = Stroke(width))
}

private fun DrawScope.drawStopwatch() {
    val s = size.minDimension
    val c = Offset(s * 0.5f, s * 0.57f)
    val metal = Color(0xFF8FB6DA)
    fun knob(angle: Float, w: Float, h: Float) = rotate(angle, c) {
        val tl = Offset(c.x - w / 2, c.y - s * 0.39f - h)
        drawRoundRect(metal, tl, Size(w, h + s * 0.05f), CornerRadius(s * 0.03f))
        drawRoundRect(Ui.Ink, tl, Size(w, h + s * 0.05f), CornerRadius(s * 0.03f), style = Stroke(s * 0.045f))
    }
    knob(42f, s * 0.13f, s * 0.07f)
    knob(0f, s * 0.2f, s * 0.12f)
    inkedCircle(metal, s * 0.39f, c)
    inkedCircle(Color(0xFFF2F8FF), s * 0.29f, c, s * 0.03f)
    for (k in 0 until 12) rotate(k * 30f, c) {
        drawLine(Ui.Ink, Offset(c.x, c.y - s * 0.26f), Offset(c.x, c.y - s * (if (k % 3 == 0) 0.19f else 0.225f)), s * 0.022f)
    }
    drawLine(Ui.Ink, c, Offset(c.x, c.y - s * 0.19f), s * 0.05f, StrokeCap.Round)
    drawLine(Ui.Ink, c, Offset(c.x + s * 0.11f, c.y + s * 0.1f), s * 0.05f, StrokeCap.Round)
    drawCircle(Ui.Ink, s * 0.045f, c)
}

private fun DrawScope.drawMembers(tint: Color) {
    val s = size.minDimension
    fun person(x: Float, y: Float, k: Float, color: Color) {
        val body = Path().apply {
            moveTo(x - s * 0.2f * k, y + s * 0.42f * k)
            cubicTo(x - s * 0.22f * k, y + s * 0.1f * k, x + s * 0.22f * k, y + s * 0.1f * k, x + s * 0.2f * k, y + s * 0.42f * k)
            close()
        }
        inked(body, color)
        inkedCircle(color, s * 0.15f * k, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.35f), s * 0.045f * k, Offset(x - s * 0.05f * k, y - s * 0.05f * k))
    }
    val back = lerp(tint, Color.Black, 0.15f)
    person(s * 0.24f, s * 0.33f, 0.95f, back)
    person(s * 0.76f, s * 0.33f, 0.95f, back)
    person(s * 0.5f, s * 0.44f, 1.15f, tint)
}

private fun DrawScope.drawCash() {
    val s = size.minDimension
    val side = Color(0xFF3F8F3A)
    val face = Color(0xFF7FD45F)
    rotate(-20f) {
        for (k in 2 downTo 0) {
            val tl = Offset(s * 0.08f, s * (0.26f + k * 0.1f))
            val box = Size(s * 0.84f, s * 0.42f)
            drawRoundRect(if (k == 0) face else side, tl, box, CornerRadius(s * 0.05f))
            drawRoundRect(Ui.Ink, tl, box, CornerRadius(s * 0.05f), style = Stroke(s * 0.045f))
        }
        drawOval(side, Offset(s * 0.16f, s * 0.36f), Size(s * 0.16f, s * 0.22f), style = Stroke(s * 0.035f))
        drawOval(side, Offset(s * 0.68f, s * 0.36f), Size(s * 0.16f, s * 0.22f), style = Stroke(s * 0.035f))
        drawRect(Color(0xFFF6E3B0), Offset(s * 0.41f, s * 0.26f), Size(s * 0.18f, s * 0.42f))
        drawRect(Ui.Ink, Offset(s * 0.41f, s * 0.26f), Size(s * 0.18f, s * 0.42f), style = Stroke(s * 0.03f))
    }
}

/**
 * Badge sopra i capi gang visibili: scudo del colore della gang con il numero di membri, corona
 * sulla gang più numerosa. Si ridisegna a ogni fotogramma leggendo le posizioni dal renderer.
 * I badge non si disegnano sotto i pannelli [covered], che sono semitrasparenti.
 */
@Composable
internal fun LeaderBadges(renderer: GameRenderer, covered: () -> Collection<Rect>, modifier: Modifier = Modifier) {
    val gangs = LocalGangs.current
    val measurer = rememberTextMeasurer(cacheSize = 48)
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { frame = it } }
    Canvas(modifier.fillMaxSize()) {
        // letto qui e non nella composizione: a ogni fotogramma si ripete solo il disegno
        if (frame == 0L) return@Canvas
        val b = renderer.leaderBadges
        val panels = covered()
        val reach = 25.dp.toPx()
        // prima le altre gang, per ultimo il giocatore: il suo badge resta davanti
        for (p in b.visible.indices.reversed()) {
            if (!b.visible[p]) continue
            val gang = gangs.getOrNull(p) ?: continue
            val tip = Offset(b.screen[p * 2] * size.width, b.screen[p * 2 + 1] * size.height)
            if (panels.any { it.contains(Offset(tip.x, tip.y - reach / 2)) }) continue
            drawBadge(measurer, tip, b.size[p], rgb(gang.body), crown = p == b.largest, big = p == 0)
        }
    }
}

private fun DrawScope.drawBadge(measurer: TextMeasurer, tip: Offset, members: Int, color: Color, crown: Boolean, big: Boolean) {
    val h = (if (big) 25.dp else 21.dp).toPx()
    val fontSize = if (big) 12.sp else 10.sp
    val text = measurer.measure(members.toString(), TabularNumbers.copy(fontSize = fontSize, shadow = null))
    val w = max(h * 0.96f, text.size.width + h * 0.46f)
    val left = tip.x - w / 2
    val top = tip.y - h
    val shoulder = top + h * 0.74f
    val r = h * 0.2f
    val shield = Path().apply {
        moveTo(left + r, top)
        lineTo(left + w - r, top)
        quadraticTo(left + w, top, left + w, top + r)
        lineTo(left + w, shoulder)
        lineTo(tip.x, tip.y)
        lineTo(left, shoulder)
        lineTo(left, top + r)
        quadraticTo(left, top, left + r, top)
        close()
    }
    drawPath(shield, color.copy(alpha = 0.88f))
    drawPath(shield, Color.White.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
    // centrato sull'altezza reale delle cifre (0,71 em), non sulla riga di testo
    val baseline = top + shoulder.minus(top) * 0.52f + fontSize.toPx() * 0.355f
    val ink = if (color.luminance() > 0.45f) Ui.Ink else Color.White
    drawText(text, ink, Offset(tip.x - text.size.width / 2f, baseline - text.firstBaseline))
    if (crown) drawCrown(Offset(tip.x, top - 1.5.dp.toPx()), h * 0.62f)
}

/** Corona d'oro piatta con la base appoggiata in [base]. */
private fun DrawScope.drawCrown(base: Offset, w: Float) {
    val h = w * 0.6f
    val path = Path().apply {
        moveTo(base.x - w * 0.4f, base.y)
        lineTo(base.x - w * 0.5f, base.y - h * 0.75f)
        lineTo(base.x - w * 0.22f, base.y - h * 0.42f)
        lineTo(base.x, base.y - h)
        lineTo(base.x + w * 0.22f, base.y - h * 0.42f)
        lineTo(base.x + w * 0.5f, base.y - h * 0.75f)
        lineTo(base.x + w * 0.4f, base.y)
        close()
    }
    drawPath(path, Ui.Gold)
    for ((dx, dy) in CROWN_TIPS) drawCircle(Ui.Gold, w * 0.08f, Offset(base.x + w * dx, base.y - h * dy))
}

private val CROWN_TIPS = listOf(-0.5f to 0.78f, 0f to 1.03f, 0.5f to 0.78f)

/** Reputazione a cui la barra copre metà del tratto oltre il centro: gli estremi non si raggiungono mai del tutto. */
private const val REPUTATION_HALF = 30f

/** Riempimento della barra, da 0 (pessima) a 1 (ottima); 0.5 = neutra. */
internal fun reputationFill(reputation: Float): Float =
    0.5f + reputation / (abs(reputation) + REPUTATION_HALF) / 2f

/**
 * Reputazione come barra a step, dal rosso al verde: più è piena, migliore è. Sotto la metà
 * (meno di tre step) la polizia dà la caccia alla gang.
 */
@Composable
internal fun ReputationBar(reputation: Float, description: String, modifier: Modifier = Modifier) {
    val fill by animateFloatAsState(reputationFill(reputation), tween(450), label = "reputazione")
    Canvas(modifier.size(width = 92.dp, height = 7.dp).clearAndSetSemantics { contentDescription = description }) {
        val gap = 2.dp.toPx()
        val step = (size.width - gap * (REPUTATION_STEPS.size - 1)) / REPUTATION_STEPS.size
        val corner = CornerRadius(2.dp.toPx())
        REPUTATION_STEPS.forEachIndexed { i, color ->
            val left = i * (step + gap)
            drawRoundRect(Ui.Ink.copy(alpha = 0.45f), Offset(left, 0f), Size(step, size.height), corner)
            val part = (fill * REPUTATION_STEPS.size - i).coerceIn(0f, 1f)
            if (part > 0f) clipRect(right = left + step * part) {
                drawRoundRect(color, Offset(left, 0f), Size(step, size.height), corner)
            }
        }
    }
}

private val REPUTATION_STEPS = listOf(
    Color(0xFFE5484D), Color(0xFFF2763F), Color(0xFFF7B23B), Color(0xFFE6D43F), Color(0xFF9BD046), Color(0xFF4CC15A),
)
