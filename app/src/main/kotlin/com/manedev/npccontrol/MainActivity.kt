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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.style.TextOverflow
import com.manedev.npccontrol.core.Difficulty
import com.manedev.npccontrol.core.HighScore
import java.text.DateFormat
import java.util.Date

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
private const val RIVALS = 7

// --- Stile dell'interfaccia: superfici scure e sobrie, un solo accento tenue, niente gradienti.
private object Ui {
    val Surface = Color(0xEB1F1B26)       // pannelli
    val SurfaceRaised = Color(0xF22A2533) // bottoni secondari
    val HudSurface = Color(0x8C1F1B26)    // HUD in gioco: semitrasparente (55%)
    val HudRaised = Color(0x8C2A2533)
    val Outline = Color(0x1FFFFFFF)       // bordi sottili
    val Text = Color(0xFFF4EFEA)          // bianco caldo
    val TextMuted = Color(0xB3F4EFEA)
    val TextFaint = Color(0x73F4EFEA)
    val Accent = Color(0xFF9FC3CF)        // azzurro polvere
    val OnAccent = Color(0xFF15262C)
    val AccentSoft = Color(0x2E9FC3CF)    // evidenziazioni
    val Scrim = Color(0xF2121016)
    val Shape = RoundedCornerShape(14.dp)
    val ButtonShape = RoundedCornerShape(12.dp)

    val Easy = Color(0xFFA8CBA0)   // salvia
    val Normal = Color(0xFF9FC3CF) // azzurro polvere
    val Hard = Color(0xFFE3A3B8)   // rosa antico
}

/** Cifre a larghezza fissa: timer e punteggi non "ballano" quando cambiano. */
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

private fun Modifier.panel(): Modifier =
    this.background(Ui.Surface, Ui.Shape).border(1.dp, Ui.Outline, Ui.Shape)

/** Variante semitrasparente per l'HUD sopra la scena di gioco. */
private fun Modifier.hudPanel(): Modifier =
    this.background(Ui.HudSurface, Ui.Shape).border(1.dp, Ui.Outline, Ui.Shape)

private fun difficultyColor(d: Difficulty) = when (d) {
    Difficulty.EASY -> Ui.Easy
    Difficulty.NORMAL -> Ui.Normal
    Difficulty.HARD -> Ui.Hard
}

/** Etichetta piccola in maiuscolo con spaziatura, per intestazioni di sezione. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(Locale.getDefault()),
        color = Ui.TextFaint,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = modifier,
    )
}

/** Nomi dei rivali della partita corrente (indice 0 = giocatore 1). */
private val LocalRivalNames = staticCompositionLocalOf { emptyList<String>() }

@Composable
private fun playerName(p: Int): String {
    if (p == 0) return stringResource(R.string.player_you)
    return LocalRivalNames.current.getOrElse(p - 1) { "#$p" }
}

private fun playerColor(p: Int) = Color(0xFF000000.toInt() or playerColorRgb(p))

@Composable
private fun difficultyLabel(d: Difficulty): String = stringResource(
    when (d) {
        Difficulty.EASY -> R.string.difficulty_easy
        Difficulty.NORMAL -> R.string.difficulty_normal
        Difficulty.HARD -> R.string.difficulty_hard
    },
)

/**
 * Bottone dell'interfaccia. Secondario: superficie scura con bordo sottile.
 * Primario: pieno nel colore d'accento. Attivo (pannello aperto): bordo e testo d'accento.
 */
@Composable
private fun UiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    active: Boolean = false,
    translucent: Boolean = false,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = Ui.ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                primary -> Ui.Accent
                translucent -> Ui.HudRaised
                else -> Ui.SurfaceRaised
            },
            contentColor = when {
                primary -> Ui.OnAccent
                active -> Ui.Accent
                else -> Ui.Text
            },
        ),
        border = if (primary) null else BorderStroke(1.dp, if (active) Ui.Accent else Ui.Outline),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun GameScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val namePool = remember { context.resources.getStringArray(R.array.rival_names).toList() }
    val store = remember { HighScoreStore(context.applicationContext) }
    var stats by remember { mutableStateOf(FrameStats()) }
    var entityCount by remember { mutableIntStateOf(1000) }
    var duration by remember { mutableFloatStateOf(300f) }
    var difficulty by remember { mutableStateOf(Difficulty.NORMAL) }
    var rivalNames by remember { mutableStateOf(namePool.shuffled().take(RIVALS)) }
    var shadows by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showRecords by remember { mutableStateOf(false) }
    var records by remember { mutableStateOf(store.load().entries) }
    var lastRecord by remember { mutableStateOf<HighScore?>(null) }
    var lastRecordPosition by remember { mutableIntStateOf(-1) }
    val renderer = remember { GameRenderer(context.applicationContext) { stats = it } }

    fun restart(d: Difficulty) {
        difficulty = d
        rivalNames = namePool.shuffled().take(RIVALS)
        renderer.newMatch(entityCount, duration, d)
        stats = stats.copy(result = null)
        showSettings = false
        showRecords = false
    }

    // Registra il punteggio una sola volta, quando arriva il risultato della partita.
    val result = stats.result
    LaunchedEffect(result) {
        if (result == null) return@LaunchedEffect
        // La schermata finale sostituisce i pannelli aperti, che altrimenti si vedrebbero sotto.
        showSettings = false
        showRecords = false
        val entry = HighScore(
            score = result.peakSizes[0],
            difficulty = difficulty,
            won = 0 in result.winners,
            timestampMillis = System.currentTimeMillis(),
        )
        val (table, position) = store.add(entry)
        records = table.entries
        lastRecord = entry
        lastRecordPosition = position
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

    CompositionLocalProvider(LocalRivalNames provides rivalNames) {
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
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(
                            Modifier.hudPanel().padding(horizontal = 14.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                formatClock(stats.remainingSeconds),
                                color = Ui.Text,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                style = TabularNumbers,
                            )
                            Text(
                                difficultyLabel(difficulty).uppercase(Locale.getDefault()),
                                color = difficultyColor(difficulty),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.2.sp,
                            )
                        }
                        val hudButton = Modifier.width(112.dp)
                        UiButton("Reset", onClick = { restart(difficulty) }, modifier = hudButton, translucent = true)
                        UiButton(
                            if (showSettings) "Chiudi" else "Opzioni",
                            onClick = { showSettings = !showSettings; showRecords = false },
                            modifier = hudButton, active = showSettings, translucent = true,
                        )
                        UiButton(
                            if (showRecords) "Chiudi" else "Record",
                            onClick = { showRecords = !showRecords; showSettings = false },
                            modifier = hudButton, active = showRecords, translucent = true,
                        )
                    }
                }

                if (showSettings) {
                    SettingsPanel(
                        stats = stats,
                        entityCount = entityCount,
                        duration = duration,
                        shadows = shadows,
                        current = difficulty,
                        onEntityCount = { entityCount = it },
                        onDuration = { duration = it },
                        onShadows = { shadows = it; renderer.setShadowsEnabled(it) },
                        onRestart = ::restart,
                    )
                }
                if (showRecords) {
                    RecordsPanel(records, highlight = null)
                }
            }

            result?.let {
                ResultOverlay(
                    result = it,
                    scores = stats.scores,
                    records = records,
                    current = difficulty,
                    lastRecord = lastRecord,
                    lastRecordPosition = lastRecordPosition,
                    onRestart = ::restart,
                )
            }
        }
    }
}

@Composable
private fun Leaderboard(scores: List<PlayerScore>) {
    Column(
        Modifier.hudPanel().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        scores.forEachIndexed { rank, s -> ScoreRow(rank + 1, s) }
    }
}

@Composable
private fun ScoreRow(rank: Int, s: PlayerScore) {
    val me = s.player == 0
    val base = when {
        !s.alive -> Ui.TextFaint
        me -> Ui.Text
        else -> Ui.TextMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", color = Ui.TextFaint, modifier = Modifier.width(18.dp), fontSize = 13.sp, style = TabularNumbers)
        Box(Modifier.size(8.dp).background(playerColor(s.player).copy(alpha = if (s.alive) 0.9f else 0.35f), CircleShape))
        Text(
            playerName(s.player),
            color = base,
            fontSize = 13.sp,
            fontWeight = if (me) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (s.alive) null else TextDecoration.LineThrough,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).width(108.dp),
        )
        Text(
            "${s.size}",
            color = base,
            fontSize = 13.sp,
            fontWeight = if (me) FontWeight.Bold else FontWeight.Medium,
            style = TabularNumbers,
        )
    }
}

/** Tre bottoni per una nuova partita; il livello in corso è l'azione primaria. */
@Composable
private fun NewMatchButtons(current: Difficulty, onRestart: (Difficulty) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Nuova partita")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (d in Difficulty.entries) {
                UiButton(difficultyLabel(d), onClick = { onRestart(d) }, primary = d == current)
            }
        }
    }
}

@Composable
private fun RecordsPanel(records: List<HighScore>, highlight: HighScore?) {
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    Column(
        Modifier.fillMaxWidth().panel().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("I tuoi record", color = Ui.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (records.isEmpty()) {
            Text("Nessuna partita ancora conclusa.", color = Ui.TextMuted, fontSize = 13.sp)
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            SectionLabel("#", Modifier.width(22.dp))
            SectionLabel("Punti", Modifier.width(52.dp))
            SectionLabel("Livello", Modifier.width(74.dp))
            SectionLabel("Esito", Modifier.width(52.dp))
            SectionLabel("Data")
        }
        records.forEachIndexed { i, r ->
            val rowModifier = if (r == highlight) Modifier.background(Ui.AccentSoft, RoundedCornerShape(8.dp)) else Modifier
            Row(
                rowModifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${i + 1}", color = Ui.TextFaint, fontSize = 13.sp, style = TabularNumbers, modifier = Modifier.width(22.dp))
                Text("${r.score}", color = Ui.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = TabularNumbers, modifier = Modifier.width(52.dp))
                Text(difficultyLabel(r.difficulty), color = difficultyColor(r.difficulty), fontSize = 13.sp, modifier = Modifier.width(74.dp))
                Text(if (r.won) "Vinta" else "—", color = if (r.won) Ui.Text else Ui.TextFaint, fontSize = 13.sp, modifier = Modifier.width(52.dp))
                Text(dateFormat.format(Date(r.timestampMillis)), color = Ui.TextMuted, fontSize = 12.sp, style = TabularNumbers)
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    stats: FrameStats,
    entityCount: Int,
    duration: Float,
    shadows: Boolean,
    current: Difficulty,
    onEntityCount: (Int) -> Unit,
    onDuration: (Float) -> Unit,
    onShadows: (Boolean) -> Unit,
    onRestart: (Difficulty) -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = Ui.SurfaceRaised,
        labelColor = Ui.TextMuted,
        selectedContainerColor = Ui.Accent,
        selectedLabelColor = Ui.OnAccent,
    )
    Column(
        Modifier.fillMaxWidth().panel().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel("Entità iniziali")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in ENTITY_OPTIONS) {
                FilterChip(selected = entityCount == n, onClick = { onEntityCount(n) }, label = { Text("$n") }, colors = chipColors)
            }
        }
        SectionLabel("Durata")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in DURATION_OPTIONS) {
                FilterChip(
                    selected = duration.toInt() == s,
                    onClick = { onDuration(s.toFloat()) },
                    label = { Text(formatClock(s.toFloat())) },
                    colors = chipColors,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ombre", color = Ui.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = shadows,
                onCheckedChange = onShadows,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = Ui.Accent,
                    checkedThumbColor = Ui.OnAccent,
                    uncheckedTrackColor = Ui.SurfaceRaised,
                    uncheckedThumbColor = Ui.TextMuted,
                    uncheckedBorderColor = Ui.Outline,
                ),
            )
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            NewMatchButtons(current, onRestart)
        }
        Text(
            String.format(
                Locale.ROOT, "%.1f fps · sim %.2f ms · cpu %.2f ms · %d entità · %d neutrali",
                stats.fps, stats.simMs, stats.cpuFrameMs, stats.entities, stats.neutrals,
            ),
            color = Ui.TextFaint,
            fontSize = 11.sp,
            style = TabularNumbers,
        )
    }
}

@Composable
private fun ResultOverlay(
    result: MatchResult,
    scores: List<PlayerScore>,
    records: List<HighScore>,
    current: Difficulty,
    lastRecord: HighScore?,
    lastRecordPosition: Int,
    onRestart: (Difficulty) -> Unit,
) {
    val title = when {
        result.reason == EndReason.PLAYER_ELIMINATED -> "Sei stato eliminato"
        0 in result.winners && result.winners.size > 1 -> "Pareggio al primo posto"
        0 in result.winners -> "Hai vinto"
        else -> "Ha vinto ${playerName(result.winners.first())}"
    }
    val subtitle = when (result.reason) {
        EndReason.TIMEOUT -> "Tempo scaduto"
        EndReason.LAST_STANDING -> "Hai assorbito tutte le altre folle"
        EndReason.PLAYER_ELIMINATED -> "La tua folla è stata assorbita"
    }
    Box(
        // Lo sfondo intercetta i tocchi: il joystick sotto resta inattivo.
        Modifier.fillMaxSize().background(Ui.Scrim).pointerInput(Unit) { detectDragGestures { _, _ -> } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = Ui.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Ui.TextMuted, fontSize = 14.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel("Punteggio")
                Text("${result.peakSizes[0]}", color = Ui.Accent, fontSize = 44.sp, fontWeight = FontWeight.Bold, style = TabularNumbers)
                if (lastRecordPosition >= 0) {
                    Text(
                        "Nuovo record · ${lastRecordPosition + 1}° posto",
                        color = Ui.Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.border(1.dp, Ui.Accent.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
            val byPlayer = scores.associateBy { it.player }
            Column(
                Modifier.panel().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                result.ranking.forEachIndexed { i, p ->
                    ScoreRow(i + 1, byPlayer[p] ?: PlayerScore(p, 0, false))
                }
            }
            NewMatchButtons(current, onRestart)
            RecordsPanel(records, highlight = lastRecord?.takeIf { lastRecordPosition >= 0 })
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
