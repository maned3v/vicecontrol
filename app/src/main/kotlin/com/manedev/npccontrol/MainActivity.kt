package com.manedev.npccontrol

import android.os.Bundle
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.manedev.npccontrol.core.EndReason
import com.manedev.npccontrol.core.MatchResult
import com.manedev.npccontrol.render.FrameStats
import com.manedev.npccontrol.render.GameRenderer
import com.manedev.npccontrol.render.PlayerScore
import com.manedev.npccontrol.render.playerColorRgb
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                GameScreen()
            }
        }
    }
}

private val ENTITY_OPTIONS = intArrayOf(250, 500, 1000, 2000, 4000)
private val DURATION_OPTIONS = intArrayOf(60, 180, 300, 600)
private val PANEL = Color(0xAA1B1030)

@Composable
private fun playerName(p: Int): String {
    if (p == 0) return stringResource(R.string.player_you)
    val names = stringArrayResource(R.array.rival_names)
    return names.getOrElse(p - 1) { "#$p" }
}
private fun playerColor(p: Int) = Color(0xFF000000.toInt() or playerColorRgb(p))

@Composable
private fun GameScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var stats by remember { mutableStateOf(FrameStats()) }
    var entityCount by remember { mutableIntStateOf(1000) }
    var duration by remember { mutableFloatStateOf(300f) }
    var shadows by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    val renderer = remember { GameRenderer(context.applicationContext) { stats = it } }

    fun restart() {
        renderer.newMatch(entityCount, duration)
        stats = stats.copy(result = null)
    }

    DisposableEffect(lifecycleOwner, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> renderer.resume()
                Lifecycle.Event.ON_PAUSE -> renderer.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            renderer.destroy()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also(renderer::attach) },
            modifier = Modifier.fillMaxSize(),
        )

        Joystick(onInput = renderer::setInput)

        Column(
            Modifier.safeDrawingPadding().padding(12.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Leaderboard(stats.scores)
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatClock(stats.remainingSeconds),
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(PANEL, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
                    )
                    TextButton(onClick = { showSettings = !showSettings }) {
                        Text(if (showSettings) "Chiudi" else "Opzioni", color = Color.White)
                    }
                }
            }

            if (showSettings) {
                SettingsPanel(
                    stats = stats,
                    entityCount = entityCount,
                    duration = duration,
                    shadows = shadows,
                    onEntityCount = { entityCount = it },
                    onDuration = { duration = it },
                    onShadows = { shadows = it; renderer.setShadowsEnabled(it) },
                    onRestart = { restart(); showSettings = false },
                )
            }
        }

        stats.result?.let { result ->
            ResultOverlay(result, stats.scores, onRestart = ::restart)
        }
    }
}

@Composable
private fun Leaderboard(scores: List<PlayerScore>) {
    Column(
        Modifier.background(PANEL, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        scores.forEachIndexed { rank, s -> ScoreRow(rank + 1, s) }
    }
}

@Composable
private fun ScoreRow(rank: Int, s: PlayerScore) {
    val alpha = if (s.alive) 1f else 0.45f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", color = Color.White.copy(alpha = alpha), modifier = Modifier.width(18.dp), fontSize = 13.sp)
        Box(Modifier.size(10.dp).background(playerColor(s.player).copy(alpha = alpha), CircleShape))
        Text(
            playerName(s.player),
            color = Color.White.copy(alpha = alpha),
            fontSize = 13.sp,
            fontWeight = if (s.player == 0) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (s.alive) null else TextDecoration.LineThrough,
            modifier = Modifier.padding(start = 6.dp).width(96.dp),
        )
        Text("${s.size}", color = Color.White.copy(alpha = alpha), fontSize = 13.sp)
    }
}

@Composable
private fun SettingsPanel(
    stats: FrameStats,
    entityCount: Int,
    duration: Float,
    shadows: Boolean,
    onEntityCount: (Int) -> Unit,
    onDuration: (Float) -> Unit,
    onShadows: (Boolean) -> Unit,
    onRestart: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(PANEL, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            String.format(
                Locale.ROOT, "%.1f fps · sim %.2f ms · cpu %.2f ms · %d entità · %d neutrali",
                stats.fps, stats.simMs, stats.cpuFrameMs, stats.entities, stats.neutrals,
            ),
            color = Color.White,
            fontSize = 12.sp,
        )
        Text("Entità iniziali", color = Color.White)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in ENTITY_OPTIONS) {
                FilterChip(selected = entityCount == n, onClick = { onEntityCount(n) }, label = { Text("$n") })
            }
        }
        Text("Durata", color = Color.White)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in DURATION_OPTIONS) {
                FilterChip(selected = duration.toInt() == s, onClick = { onDuration(s.toFloat()) }, label = { Text(formatClock(s.toFloat())) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ombre", color = Color.White, modifier = Modifier.padding(end = 8.dp))
            Switch(checked = shadows, onCheckedChange = onShadows)
            Spacer(Modifier.weight(1f))
            Button(onClick = onRestart) { Text("Nuova partita") }
        }
    }
}

@Composable
private fun ResultOverlay(result: MatchResult, scores: List<PlayerScore>, onRestart: () -> Unit) {
    val title = when {
        result.reason == EndReason.PLAYER_ELIMINATED -> "Sei stato eliminato"
        0 in result.winners && result.winners.size > 1 -> "Pareggio al primo posto!"
        0 in result.winners -> "Hai vinto!"
        else -> "Ha vinto ${playerName(result.winners.first())}"
    }
    val subtitle = when (result.reason) {
        EndReason.TIMEOUT -> "Tempo scaduto"
        EndReason.LAST_STANDING -> "Hai mangiato tutte le altre folle"
        EndReason.PLAYER_ELIMINATED -> "La tua folla è stata assorbita"
    }
    Box(
        // Il pannello intercetta i tocchi: il joystick sotto resta inattivo.
        Modifier.fillMaxSize().background(Color(0xCC0D0618)).pointerInput(Unit) { detectDragGestures { _, _ -> } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.White.copy(alpha = 0.8f))
            val byPlayer = scores.associateBy { it.player }
            Column(
                Modifier.background(PANEL, RoundedCornerShape(12.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                result.ranking.forEachIndexed { i, p ->
                    ScoreRow(i + 1, byPlayer[p] ?: PlayerScore(p, 0, false))
                }
            }
            Button(onClick = onRestart) { Text("Nuova partita") }
        }
    }
}

private fun formatClock(seconds: Float): String {
    val s = kotlin.math.ceil(seconds).toInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
}

/**
 * Joystick "ovunque": il punto in cui il dito tocca diventa il centro, la distanza dal
 * centro (fino al raggio) dà intensità e direzione. Schermo destra = +X, schermo giù = +Z.
 */
@Composable
private fun Joystick(onInput: (Float, Float) -> Unit) {
    val radiusPx = with(LocalDensity.current) { 64.dp.toPx() }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var knob by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { origin = it; knob = it },
                    onDragEnd = { origin = null; onInput(0f, 0f) },
                    onDragCancel = { origin = null; onInput(0f, 0f) },
                    onDrag = { change, _ ->
                        val o = origin ?: return@detectDragGestures
                        var d = change.position - o
                        if (d.getDistance() > radiusPx) d = d * (radiusPx / d.getDistance())
                        knob = o + d
                        onInput(d.x / radiusPx, d.y / radiusPx)
                    },
                )
            },
    ) {
        val o = origin ?: return@Canvas
        drawCircle(Color.White.copy(alpha = 0.35f), radius = radiusPx, center = o, style = Stroke(width = 4f))
        drawCircle(Color.White.copy(alpha = 0.6f), radius = radiusPx * 0.35f, center = knob)
    }
}
