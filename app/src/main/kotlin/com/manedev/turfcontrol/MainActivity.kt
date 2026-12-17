package com.manedev.turfcontrol

import android.os.Bundle
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.height
import com.manedev.turfcontrol.render.policeColorRgb
import com.manedev.turfcontrol.render.specialColorRgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.manedev.turfcontrol.core.EndReason
import com.manedev.turfcontrol.core.MatchResult
import com.manedev.turfcontrol.render.FrameStats
import com.manedev.turfcontrol.render.GameRenderer
import com.manedev.turfcontrol.render.PlayerScore
import com.manedev.turfcontrol.render.Gang
import com.manedev.turfcontrol.render.Gangs
import java.util.Locale
import androidx.compose.foundation.clickable
import kotlinx.coroutines.launch
import androidx.core.content.edit
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.style.TextOverflow
import com.manedev.turfcontrol.core.Difficulty
import com.manedev.turfcontrol.core.DifficultyAdaptation
import com.manedev.turfcontrol.core.HighScore
import com.manedev.turfcontrol.core.Logger
import com.manedev.turfcontrol.core.Loot
import com.manedev.turfcontrol.core.WorldConfig
import java.text.DateFormat
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                // Testo dell'HUD: carattere condensato in grassetto con ombra, stile da gioco.
                ProvideTextStyle(HudText) {
                    GameScreen()
                }
            }
        }
    }
}

private val ENTITY_OPTIONS = intArrayOf(300, 500, 1000, 2000, 4000)
private val DURATION_OPTIONS = intArrayOf(60, 180, 300, 600)
private const val PREFS = "turfcontrol"
private const val PREF_GANG = "gang"
private const val PREF_ONBOARDING = "onboarding_seen"
private fun prefAdapt(d: Difficulty) = "adapt_${d.name}"

// --- Stile dell'interfaccia: superfici scure e sobrie, un solo accento tenue, niente gradienti.
private object Ui {
    // Stile "casual game": blu saturi, bordi blu notte spessi, giallo e verde per le azioni.
    val Surface = Color(0xFF2D6FE3)       // pannelli dei menu (blu saturo)
    val SurfaceRaised = Color(0xFF3C82F0) // bottoni secondari (blu)
    val HudSurface = Color(0x8C121B38)    // HUD in gioco: blu notte molto trasparente
    val HudBorder = Color(0x38FFFFFF)     // bordi leggeri dell'HUD
    val Backdrop = Color(0xFF223160)      // sfondo blu delle schermate (con scacchi)
    val PanelBody = Color(0xEB131C3A)     // corpo dei pannelli: blu notte, come l'HUD
    val Card = Color(0xFF2F7DE8)          // schede blu acceso
    val CardBorder = Color(0xFF7DBDFF)    // bordo chiaro delle schede
    val HudRaised = Color(0xF03C82F0)
    val Ink = Color(0xFF0E1838)           // contorni e bordi spessi
    val PanelDeep = Color(0xFF34497C)     // riquadri neutri (posizioni oltre il podio)
    val Header = Color(0xFF0C0C12)        // testate dei pannelli: nere
    val Coral = Color(0xFFFFC928)         // titoli in evidenza (giallo)
    val Peach = Color(0xFFFFE27A)         // etichette di sezione (giallo chiaro)
    val Outline = Color(0xFF0E1838)
    val Text = Color(0xFFFFFFFF)
    val TextMuted = Color(0xE6FFFFFF)
    val TextFaint = Color(0x99FFFFFF)
    val Accent = Color(0xFFFFC928)        // giallo: azione principale, stato attivo
    val OnAccent = Color(0xFFFFFFFF)
    val AccentSoft = Color(0x55FFC928)    // evidenziazioni
    val Green = Color(0xFF6CCB2F)
    val Red = Color(0xFFE63B3B)
    val Scrim = Color(0xF5223160)
    val Shape = RoundedCornerShape(14.dp)
    val ButtonShape = RoundedCornerShape(12.dp)

    val Good = Color(0xFF8BE04E)   // reputazione positiva
    val Bad = Color(0xFFFF6B6B)    // reputazione negativa
    val Easy = Color(0xFF8BE04E)
    val Normal = Color(0xFF5FD0FF)
    val Hard = Color(0xFFFF6B9A)

    // medaglie dei primi tre posti
    val Gold = Color(0xFFFFC928)
    val Silver = Color(0xFFCFD8E3)
    val Bronze = Color(0xFFE08A3C)
}

/** Cifre a larghezza fissa: timer e punteggi non "ballano" quando cambiano. */
private val GameFont = FontFamily(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL))
private val HudShadow = Shadow(Color(0x99000000), Offset(0f, 2.5f), 1.5f)

/** Stile base del testo: condensato, grassetto, con ombra per staccarsi dalla scena 3D. */
private val HudText = TextStyle(fontFamily = GameFont, shadow = HudShadow)

/** Cifre a larghezza fissa con lo stesso stile di base. */
private val TabularNumbers = HudText.copy(fontFeatureSettings = "tnum")

/** Testi lunghi (descrizioni, paragrafi): grassetto normale, più leggibile del carattere Black. */
private val BodyText = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, shadow = HudShadow)

/** Banda di luce in alto: dà un aspetto lucido senza un vero gradiente. */
private fun Modifier.topHighlight(color: Color): Modifier = drawBehind {
    val h = minOf(size.height * 0.18f, 28.dp.toPx())
    drawRoundRect(
        color,
        topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
        size = androidx.compose.ui.geometry.Size(size.width - 6.dp.toPx(), h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
    )
}

/** Pannello dei menu: blu saturo con bordo blu notte spesso. */
private fun Modifier.panel(): Modifier =
    this.clip(Ui.Shape).background(Ui.PanelBody)

/** Sfondo delle schermate a tutto schermo: indaco con scacchi appena accennati. */
private fun Modifier.menuBackdrop(color: Color = Ui.Backdrop): Modifier = this.background(color).drawBehind {
    val cell = 44.dp.toPx()
    val cols = (size.width / cell).toInt() + 1
    val rows = (size.height / cell).toInt() + 1
    for (r in 0..rows) for (c in 0..cols) {
        if ((r + c) % 2 == 0) {
            drawRect(Color(0x0CFFFFFF), topLeft = Offset(c * cell, r * cell), size = androidx.compose.ui.geometry.Size(cell, cell))
        }
    }
}

/** Scheda blu acceso con bordo chiaro; [selected] = bordo giallo. */
private fun Modifier.card(selected: Boolean = false): Modifier {
    val shape = RoundedCornerShape(10.dp)
    return this
        .background(Ui.Card, shape)
        .border(if (selected) 2.5.dp else 1.dp, if (selected) Ui.Accent else Ui.CardBorder, shape)
}

/**
 * Pannello dei menu con testata scura e titolo bianco (senza contorno), come nei giochi casual.
 * Il contenuto va in [content], con un margine uniforme.
 */
@Composable
private fun GamePanel(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(modifier.panel()) {
        if (title != null) {
            Box(
                Modifier.fillMaxWidth().background(Ui.Header).padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    color = Ui.Text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                )
            }
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Variante semitrasparente per l'HUD sopra la scena di gioco. */
private fun Modifier.hudPanel(): Modifier =
    this.clip(Ui.Shape).background(Ui.HudSurface).border(1.dp, Ui.HudBorder, Ui.Shape)

/**
 * Testo da gioco: riempimento con un contorno scuro spesso (disegnato sotto) e ombra.
 */
@Composable
private fun OutlinedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ui.Text,
    fontSize: androidx.compose.ui.unit.TextUnit = 16.sp,
    outline: Color = Ui.Ink,
    outlineWidth: androidx.compose.ui.unit.Dp = 3.dp,
    textAlign: TextAlign? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    tabular: Boolean = false,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val base = (if (tabular) TabularNumbers else HudText).copy(
        fontSize = fontSize,
        lineHeight = lineHeight,
        letterSpacing = 0.5.sp,
        textAlign = textAlign ?: TextAlign.Unspecified,
    )
    Box(modifier) {
        Text(
            text,
            style = base.copy(
                color = outline,
                // il tratto è centrato sul bordo delle lettere: ne resta visibile solo la metà esterna,
                // quindi il contorno risulta sottile come negli esempi di riferimento
                drawStyle = Stroke(width = with(density) { outlineWidth.toPx() }, join = androidx.compose.ui.graphics.StrokeJoin.Round),
            ),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        Text(text, style = base.copy(color = color, shadow = null), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

private fun difficultyColor(d: Difficulty) = when (d) {
    Difficulty.EASY -> Ui.Easy
    Difficulty.NORMAL -> Ui.Normal
    Difficulty.HARD -> Ui.Hard
}

/** Lingua corrente dell'interfaccia, letta in modo osservabile (cambia con la lingua del telefono). */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
private fun currentLocale(): Locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]

/** Etichetta piccola in maiuscolo con spaziatura, per intestazioni di sezione. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    OutlinedText(
        text.uppercase(currentLocale()),
        modifier = modifier,
        color = Ui.Peach,
        fontSize = 12.sp,
        outlineWidth = 2.5.dp,
        maxLines = 1,
    )
}

/** Gang della partita corrente: indice = giocatore (0 = giocatore umano). */
private val LocalGangs = staticCompositionLocalOf { Gangs.forMatch(0, WorldConfig.MAX_PLAYERS) }

@Composable
private fun playerName(p: Int): String = LocalGangs.current.getOrNull(p)?.name ?: "#$p"

private fun rgb(c: Int) = Color(0xFF000000.toInt() or c)

/** Pallino a due colori: corpo pieno, bordo del colore della testa. */
@Composable
private fun GangDot(gang: Gang?, alpha: Float = 1f, size: androidx.compose.ui.unit.Dp = 10.dp) {
    if (gang == null) return
    Box(
        Modifier
            .size(size)
            .background(rgb(gang.body).copy(alpha = alpha), CircleShape)
            .border(2.dp, rgb(gang.head).copy(alpha = alpha), CircleShape),
    )
}
private val PoliceColor = Color(0xFF000000.toInt() or policeColorRgb())
private val SpecialColor = Color(0xFF000000.toInt() or specialColorRgb())

/** Reputazione con segno ("+12", "−5", "0"). */
private fun formatReputation(r: Float): String {
    val v = kotlin.math.round(r).toInt()
    return when {
        v > 0 -> "+$v"
        v < 0 -> "\u2212${-v}"
        else -> "0"
    }
}

private fun reputationColor(r: Float) = when {
    r > 0.5f -> Ui.Good
    r < -0.5f -> Ui.Bad
    else -> Ui.TextFaint
}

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
/** Icone dei bottini dell'HUD, disegnate a mano (nessuna libreria di icone). */
private enum class HudIcon { RESET, OPTIONS, TROPHY, CLOSE }

@Composable
private fun HudIconView(icon: HudIcon, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val stroke = Stroke(width = w * 0.14f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        when (icon) {
            HudIcon.RESET -> {
                // freccia circolare
                drawArc(color, startAngle = -60f, sweepAngle = 290f, useCenter = false,
                    topLeft = Offset(w * 0.12f, w * 0.12f), size = androidx.compose.ui.geometry.Size(w * 0.76f, w * 0.76f), style = stroke)
                val tip = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.66f, w * 0.02f); lineTo(w * 0.98f, w * 0.20f); lineTo(w * 0.64f, w * 0.38f); close()
                }
                drawPath(tip, color)
            }
            HudIcon.OPTIONS -> {
                // tre cursori
                for ((k, knob) in listOf(0.3f, 0.7f, 0.45f).withIndex()) {
                    val y = w * (0.2f + k * 0.3f)
                    drawLine(color, Offset(w * 0.05f, y), Offset(w * 0.95f, y), strokeWidth = w * 0.1f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawCircle(color, radius = w * 0.13f, center = Offset(w * knob, y))
                }
            }
            HudIcon.TROPHY -> {
                // coppa
                val cup = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.22f, w * 0.08f); lineTo(w * 0.78f, w * 0.08f)
                    lineTo(w * 0.72f, w * 0.45f); quadraticTo(w * 0.5f, w * 0.68f, w * 0.28f, w * 0.45f); close()
                }
                drawPath(cup, color)
                drawRect(color, topLeft = Offset(w * 0.44f, w * 0.58f), size = androidx.compose.ui.geometry.Size(w * 0.12f, w * 0.22f))
                drawRect(color, topLeft = Offset(w * 0.26f, w * 0.80f), size = androidx.compose.ui.geometry.Size(w * 0.48f, w * 0.12f))
                drawArc(color, 90f, 180f, false, Offset(w * 0.04f, w * 0.12f), androidx.compose.ui.geometry.Size(w * 0.3f, w * 0.3f), style = Stroke(w * 0.08f))
                drawArc(color, -90f, 180f, false, Offset(w * 0.66f, w * 0.12f), androidx.compose.ui.geometry.Size(w * 0.3f, w * 0.3f), style = Stroke(w * 0.08f))
            }
            HudIcon.CLOSE -> {
                drawLine(color, Offset(w * 0.18f, w * 0.18f), Offset(w * 0.82f, w * 0.82f), strokeWidth = w * 0.16f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(color, Offset(w * 0.82f, w * 0.18f), Offset(w * 0.18f, w * 0.82f), strokeWidth = w * 0.16f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}

/**
 * Bottone da gioco: angoli tagliati, base in rilievo che si "schiaccia" alla pressione,
 * etichetta maiuscola condensata e icona opzionale.
 * Secondario: superficie scura. Primario: pieno nel colore d'accento. Attivo: bordo d'accento.
 */
/** Colori di un bottone da gioco: faccia, spessore in rilievo e banda di luce. */
private enum class ButtonTone(val face: Color, val lip: Color, val shine: Color) {
    YELLOW(Color(0xFFFFC928), Color(0xFFD08B00), Color(0x66FFFFFF)),
    GREEN(Color(0xFF6CCB2F), Color(0xFF3E8E12), Color(0x55FFFFFF)),
    BLUE(Color(0xFF3C82F0), Color(0xFF2350A8), Color(0x44FFFFFF)),
    NAVY(Color(0x99213160), Color(0x990E1530), Color(0x1AFFFFFF)),
    DEEP(Color(0xFF1F2D50), Color(0xFF111A31), Color(0x1AFFFFFF)),
    // blu spento per i bottoni dentro le opzioni in gioco, in linea con l'HUD
    MUTED(Color(0xFF2C4675), Color(0xFF172846), Color(0x22FFFFFF)),
}

/**
 * Bottone chunky da gioco: bordo scuro spesso, spessore colorato sotto, banda di luce in alto,
 * etichetta bianca con contorno. Premendolo la faccia scende sullo spessore.
 * primary = giallo, translucent (HUD) = blu notte, altrimenti blu; [tone] forza un colore.
 */
@Composable
private fun UiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    active: Boolean = false,
    translucent: Boolean = false,
    small: Boolean = false,
    icon: HudIcon? = null,
    tone: ButtonTone? = null,
    /** true: occupa tutta la larghezza assegnata dal genitore (es. con weight) e usa testo più compatto. */
    fill: Boolean = false,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val depth = if (small) 4.dp else 5.dp
    val t = tone ?: when {
        primary || active -> ButtonTone.YELLOW
        translucent -> ButtonTone.NAVY
        else -> ButtonTone.BLUE
    }
    val faceHeight = if (small) 34.dp else 44.dp
    Box(
        modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max))
            .heightIn(min = faceHeight + depth)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .drawBehind {
                val r = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx())
                val d = depth.toPx()
                val off = if (pressed) d else 0f
                val light = t == ButtonTone.NAVY
                val ink = (if (light) 1.dp else 1.5.dp).toPx()
                // contorno attorno a faccia + spessore: scuro, oppure chiaro e leggero nell'HUD
                drawRoundRect(if (light) Ui.HudBorder else Ui.Ink, cornerRadius = r)
                // spessore colorato
                drawRoundRect(t.lip, topLeft = Offset(ink, ink + d), size = androidx.compose.ui.geometry.Size(size.width - 2 * ink, size.height - 2 * ink - d), cornerRadius = r)
                // faccia
                val faceH = size.height - 2 * ink - d
                drawRoundRect(t.face, topLeft = Offset(ink, ink + off), size = androidx.compose.ui.geometry.Size(size.width - 2 * ink, faceH), cornerRadius = r)
                // banda di luce
                drawRoundRect(t.shine, topLeft = Offset(ink + 4.dp.toPx(), ink + off + 3.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 2 * ink - 8.dp.toPx(), faceH * 0.38f), cornerRadius = r)
            }
            .padding(bottom = depth)
            .offset { androidx.compose.ui.unit.IntOffset(0, if (pressed) depth.roundToPx() else 0) }
            .padding(horizontal = if (small || fill) 6.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = faceHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                HudIconView(icon, Color.White, if (small) 14.dp else 17.dp)
                Spacer(Modifier.width(6.dp))
            }
            OutlinedText(
                text.uppercase(currentLocale()),
                fontSize = when {
                    small -> 14.sp
                    fill -> 15.sp
                    else -> 17.sp
                },
                outlineWidth = if (small || fill) 2.5.dp else 3.dp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GameScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE) }
    val store = remember { HighScoreStore(context.applicationContext) }
    var stats by remember { mutableStateOf(FrameStats()) }
    var entityCount by remember { mutableIntStateOf(1000) }
    var duration by remember { mutableFloatStateOf(300f) }
    var difficulty by remember { mutableStateOf(Difficulty.NORMAL) }
    var playerGang by remember { mutableIntStateOf(prefs.getInt(PREF_GANG, 0)) }
    var gangs by remember { mutableStateOf(Gangs.forMatch(playerGang, WorldConfig.MAX_PLAYERS)) }
    // Al primo avvio si sceglie la gang; poi il selettore si apre da "Cambia gang".
    var showGangPicker by remember { mutableStateOf(!prefs.contains(PREF_GANG)) }
    // Al primo avvio la guida alle regole compare prima della scelta della gang.
    var showOnboarding by remember { mutableStateOf(!prefs.getBoolean(PREF_ONBOARDING, false)) }
    var shadows by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showRecords by remember { mutableStateOf(false) }
    var records by remember { mutableStateOf(store.load().entries) }
    var lastRecord by remember { mutableStateOf<HighScore?>(null) }
    var lastRecordPosition by remember { mutableIntStateOf(-1) }
    // Adattamento automatico per livello e valore usato nella partita in corso.
    var adaptations by remember {
        mutableStateOf(Difficulty.entries.associateWith { DifficultyAdaptation.decode(prefs.getString(prefAdapt(it), null)) })
    }
    var matchAdapt by remember { mutableIntStateOf(0) }
    // Cambio di adattamento appena avvenuto (vecchia e nuova percentuale), mostrato a fine partita.
    var adaptChange by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val renderer = remember { GameRenderer(context.applicationContext) { stats = it } }

    fun restart(d: Difficulty, closePicker: Boolean = true) {
        difficulty = d
        gangs = Gangs.forMatch(playerGang, WorldConfig.MAX_PLAYERS)
        val adapt = adaptations.getValue(d)
        matchAdapt = adapt.percent
        adaptChange = null
        renderer.newMatch(entityCount, duration, d, gangs, adapt.factor)
        stats = stats.copy(result = null)
        showSettings = false
        showRecords = false
        if (closePicker) showGangPicker = false
    }

    // Pannello delle opzioni: nell'HUD durante la partita, sopra la schermata finale dopo.
    @Composable
    fun OptionsPanel() {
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
            onChangeGang = { showGangPicker = true; showSettings = false },
            onHowTo = { showOnboarding = true; showSettings = false },
            adaptations = adaptations,
            onResetAdapt = {
                adaptations = Difficulty.entries.associateWith { DifficultyAdaptation() }
                prefs.edit { Difficulty.entries.forEach { remove(prefAdapt(it)) } }
                Logger.i("Adapt", "Adattamento della difficoltà azzerato")
            },
        )
    }

    // Con un menu aperto sopra il gioco la partita è in pausa: nessuno ti cattura mentre cambi le opzioni.
    val menuOpen = showSettings || showRecords || showOnboarding || showGangPicker
    LaunchedEffect(menuOpen) {
        renderer.simulationPaused = menuOpen
        Logger.i("Game", if (menuOpen) "Partita in pausa (menu aperto)" else "Partita ripresa")
    }

    // Prima partita: allinea le gang del renderer con quelle mostrate nell'interfaccia,
    // lasciando aperto il selettore se è il primo avvio.
    LaunchedEffect(Unit) { restart(difficulty, closePicker = false) }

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
            adaptPercent = matchAdapt,
        )
        // Solo le partite finite contano per l'adattamento (Reset e cambi di livello no).
        val before = adaptations.getValue(difficulty)
        val after = before.record(entry.won)
        adaptations = adaptations + (difficulty to after)
        prefs.edit { putString(prefAdapt(difficulty), after.encode()) }
        if (after.percent != before.percent) {
            adaptChange = before.percent to after.percent
            Logger.i("Adapt", "Difficoltà $difficulty adattata: ${before.percent}% -> ${after.percent}%")
        }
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

    CompositionLocalProvider(LocalGangs provides gangs) {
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
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Leaderboard(stats.scores, stats.policeAgents, stats.policeRetreating, stats.specialAgents)
                    Spacer(Modifier.weight(1f))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Column(
                            Modifier.width(124.dp).hudPanel().padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            OutlinedText(
                                formatClock(stats.remainingSeconds),
                                fontSize = 26.sp,
                                outlineWidth = 3.5.dp,
                                tabular = true,
                            )
                            OutlinedText(
                                (difficultyLabel(difficulty) + adaptSuffix(matchAdapt)).uppercase(currentLocale()),
                                color = difficultyColor(difficulty),
                                fontSize = 11.sp,
                                outlineWidth = 2.dp,
                            )
                        }
                        if (stats.graceRemaining > 0f && result == null) {
                            Text(
                                stringResource(R.string.hud_police_in, formatClock(stats.graceRemaining)),
                                color = Ui.Peach,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.2.sp,
                                style = TabularNumbers,
                                modifier = Modifier.hudPanel().padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        val hudButton = Modifier.width(124.dp)
                        UiButton(stringResource(R.string.btn_reset), onClick = { restart(difficulty) }, modifier = hudButton, translucent = true, small = true, icon = HudIcon.RESET)
                        UiButton(
                            if (showSettings) stringResource(R.string.btn_close) else stringResource(R.string.btn_options),
                            onClick = { showSettings = !showSettings; showRecords = false },
                            modifier = hudButton, active = showSettings, translucent = true, small = true,
                            icon = if (showSettings) HudIcon.CLOSE else HudIcon.OPTIONS,
                        )
                        UiButton(
                            if (showRecords) stringResource(R.string.btn_close) else stringResource(R.string.btn_records),
                            onClick = { showRecords = !showRecords; showSettings = false },
                            modifier = hudButton, active = showRecords, translucent = true, small = true,
                            icon = if (showRecords) HudIcon.CLOSE else HudIcon.TROPHY,
                        )
                        if (result == null && stats.specialTarget == 0) {
                            PoliceWarning(stringResource(R.string.warn_special), SpecialColor)
                        } else if (result == null && stats.policeTarget == 0) {
                            PoliceWarning(stringResource(R.string.warn_police), PoliceColor)
                        }
                    }
                }

                if (showSettings && result == null) {
                    OptionsPanel()
                }
                if (showRecords) {
                    RecordsPanel(records, highlight = null)
                }
            }

            // Classifica del denaro in basso a sinistra: lontana dalla folla inquadrata al centro.
            if (result == null && !showSettings && !showRecords) {
                Box(Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(start = 12.dp, bottom = 16.dp)) {
                    MoneyBoard(stats.scores, stats.lootRemaining)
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
                    adaptChange = adaptChange,
                    onRestart = ::restart,
                    onChangeGang = { showGangPicker = true },
                    onOptions = { showSettings = true },
                )
                if (showSettings) {
                    Box(
                        Modifier.fillMaxSize().menuBackdrop(Ui.Scrim).pointerInput(Unit) { detectDragGestures { _, _ -> } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OptionsPanel()
                            UiButton(stringResource(R.string.btn_close), onClick = { showSettings = false }, icon = HudIcon.CLOSE)
                        }
                    }
                }
            }

            if (showGangPicker) {
                GangPicker(
                    selected = playerGang,
                    current = difficulty,
                    onSelect = { playerGang = it },
                    onHowTo = { showOnboarding = true },
                    onStart = { d ->
                        prefs.edit { putInt(PREF_GANG, playerGang) }
                        restart(d)
                    },
                )
            }
            if (showOnboarding) {
                OnboardingGuide(onDone = {
                    prefs.edit { putBoolean(PREF_ONBOARDING, true) }
                    showOnboarding = false
                })
            }
        }
    }
}

/** Selettore della gang del giocatore, con avvio della partita al livello scelto. */
@Composable
private fun GangPicker(
    selected: Int,
    current: Difficulty,
    onSelect: (Int) -> Unit,
    onHowTo: () -> Unit,
    onStart: (Difficulty) -> Unit,
) {
    Box(
        Modifier.fillMaxSize().menuBackdrop().pointerInput(Unit) { detectDragGestures { _, _ -> } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Titolo in due toni piatti (niente gradiente): "TURF" corallo, "CONTROL" pesca.
            val words = stringResource(R.string.app_name).uppercase(currentLocale()).split(' ', limit = 2)
            Row {
                OutlinedText(words[0], color = Ui.Coral, fontSize = 38.sp, outlineWidth = 5.dp)
                if (words.size > 1) OutlinedText(" " + words[1], fontSize = 38.sp, outlineWidth = 5.dp)
            }

            val descriptions = stringArrayResource(R.array.gang_descriptions)
            GamePanel(stringResource(R.string.pick_gang).uppercase(currentLocale()), Modifier.fillMaxWidth()) {
                for (g in Gangs.all) {
                    val isSelected = g.id == selected
                    val card = RoundedCornerShape(12.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .card(isSelected)
                            .pointerInput(g.id) { detectTapGestures { onSelect(g.id) } }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GangDot(g, size = 22.dp)
                        Column(Modifier.padding(start = 12.dp)) {
                            OutlinedText(g.name, color = if (isSelected) Ui.Accent else Ui.Text, fontSize = 16.sp, outlineWidth = 2.dp, maxLines = 1)
                            Text(descriptions.getOrElse(g.id) { "" }, color = Ui.TextMuted, fontSize = 12.sp, style = BodyText.copy(shadow = null))
                        }
                    }
                }
            }
            NewMatchButtons(current, onStart)
            UiButton(stringResource(R.string.howto_button), onClick = onHowTo)
        }
    }
}

@Composable
private fun Leaderboard(scores: List<PlayerScore>, policeAgents: Int, policeRetreating: Boolean, specialAgents: Int) {
    // In gioco: le prime 5 gang più la tua, se è più in basso.
    val shown = scores.take(5).toMutableList()
    val meIndex = scores.indexOfFirst { it.player == 0 }
    if (meIndex >= 5) shown += scores[meIndex]
    Column(
        Modifier.hudPanel().padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        ScoreLegend(compact = true)
        shown.forEach { s -> ScoreRow(scores.indexOf(s) + 1, s, compact = true) }
        if (policeAgents > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Spacer(Modifier.width(14.dp))
                Box(Modifier.size(7.dp).background(PoliceColor, CircleShape))
                Text(
                    if (policeRetreating) stringResource(R.string.row_police_retreat) else stringResource(R.string.row_police),
                    color = Ui.TextFaint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp).width(84.dp),
                )
                Text("$policeAgents", color = Ui.TextFaint, fontSize = 11.sp, style = TabularNumbers)
            }
        }
        if (specialAgents > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(14.dp))
                Box(Modifier.size(7.dp).background(SpecialColor, CircleShape).border(1.dp, Ui.TextFaint, CircleShape))
                Text(
                    stringResource(R.string.row_special),
                    color = Ui.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 6.dp).width(84.dp),
                )
                Text("$specialAgents", color = Ui.TextMuted, fontSize = 11.sp, style = TabularNumbers)
            }
        }
    }
}

/** Denaro in forma compatta: $850, $125K, $1M. */
@Composable
private fun formatCashShort(v: Int): String {
    val amount = when {
        v >= 1_000_000 -> String.format(Locale.ROOT, "%.2f", v / 1_000_000f).trimEnd('0').trimEnd('.') + "M"
        v >= 1_000 -> "${v / 1_000}K"
        else -> "$v"
    }
    // la valuta dipende dalla lingua: dollari in inglese, euro in italiano
    return stringResource(R.string.currency_format, amount)
}

/** Denaro per esteso, con separatori delle migliaia della lingua del telefono. */
@Composable
private fun formatCash(v: Int): String =
    stringResource(R.string.currency_format, java.text.NumberFormat.getIntegerInstance(currentLocale()).format(v))

private val MoneyGreen = Color(0xFF7CF06B)

/**
 * Classifica parallela del denaro: le prime 3 gang, più la tua se non è tra queste,
 * con il denaro ancora a terra e l'obiettivo dei 2/3 per vincere.
 */
@Composable
private fun MoneyBoard(scores: List<PlayerScore>, lootRemaining: Int) {
    if (scores.isEmpty()) return
    val byCash = scores.sortedByDescending { it.cash }
    val shown = byCash.take(3).toMutableList()
    val me = byCash.firstOrNull { it.player == 0 }
    if (me != null && me !in shown) shown += me
    Column(
        Modifier.hudPanel().padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        shown.forEach { s ->
            val rank = byCash.indexOf(s) + 1
            val isMe = s.player == 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                RankBadge(rank, 16.dp)
                Spacer(Modifier.width(4.dp))
                GangDot(LocalGangs.current.getOrNull(s.player), alpha = if (s.alive) 1f else 0.35f, size = 8.dp)
                Text(
                    playerName(s.player),
                    color = if (isMe) Ui.Accent else Ui.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = if (isMe) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp).width(84.dp),
                )
                OutlinedText(
                    formatCashShort(s.cash),
                    color = MoneyGreen,
                    fontSize = 13.sp,
                    outlineWidth = 2.dp,
                    textAlign = TextAlign.End,
                    tabular = true,
                    modifier = Modifier.width(54.dp),
                )
            }
        }
        Text(
            stringResource(R.string.money_footer, formatCashShort(lootRemaining), formatCashShort(Loot.WIN_AMOUNT)),
            color = Ui.TextFaint,
            fontSize = 10.sp,
        )
    }
}


/** Avviso discreto quando la polizia insegue il giocatore. */
@Composable
private fun PoliceWarning(text: String, color: Color) {
    Row(
        Modifier.width(124.dp).hudPanel().border(1.dp, color, Ui.Shape).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(
            text,
            color = Ui.Text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** Badge della posizione: oro, argento e bronzo per i primi tre, blu per gli altri. */
@Composable
private fun RankBadge(rank: Int, size: androidx.compose.ui.unit.Dp) {
    val fill = when (rank) {
        1 -> Ui.Gold
        2 -> Ui.Silver
        3 -> Ui.Bronze
        else -> Ui.PanelDeep
    }
    Box(
        Modifier.size(size).background(fill, CircleShape).border(androidx.compose.ui.unit.Dp.Hairline, Color(0x66000000), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedText("$rank", fontSize = (size.value * 0.55f).sp, outlineWidth = 1.dp, tabular = true)
    }
}

/** Intestazione delle colonne di [ScoreRow], allineata alle stesse larghezze. */
@Composable
private fun ScoreLegend(compact: Boolean = false) {
    val font = if (compact) 8.sp else 10.sp
    @Composable
    fun label(text: String, width: androidx.compose.ui.unit.Dp?, end: Boolean) = Text(
        text.uppercase(currentLocale()),
        color = Ui.Peach,
        fontSize = font,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        textAlign = if (end) TextAlign.End else TextAlign.Start,
        modifier = if (width != null) Modifier.width(width) else Modifier,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(if (compact) 34.dp else 44.dp))
        label(stringResource(R.string.col_gang), if (compact) 90.dp else 124.dp, end = false)
        label(stringResource(R.string.col_crowd), if (compact) 34.dp else 46.dp, end = true)
        label(stringResource(R.string.col_rep), if (compact) 28.dp else 40.dp, end = true)
    }
}

@Composable
private fun ScoreRow(rank: Int, s: PlayerScore, compact: Boolean = false) {
    val me = s.player == 0
    val font = if (compact) 11.sp else 13.sp
    val base = when {
        !s.alive -> Ui.TextFaint
        me -> Ui.Text
        else -> Ui.TextMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        RankBadge(rank, if (compact) 16.dp else 20.dp)
        Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        GangDot(LocalGangs.current.getOrNull(s.player), alpha = if (s.alive) 1f else 0.35f, size = if (compact) 8.dp else 10.dp)
        Text(
            playerName(s.player),
            color = if (me && s.alive) Ui.Accent else base,
            fontSize = font,
            fontWeight = if (me) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (s.alive) null else TextDecoration.LineThrough,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = if (compact) 6.dp else 8.dp).width(if (compact) 90.dp else 124.dp),
        )
        OutlinedText(
            "${s.size}",
            color = if (s.alive) Ui.Text else Ui.TextFaint,
            fontSize = if (compact) 12.sp else 14.sp,
            outlineWidth = 2.dp,
            textAlign = TextAlign.End,
            tabular = true,
            modifier = Modifier.width(if (compact) 34.dp else 46.dp),
        )
        Text(
            formatReputation(s.reputation),
            color = if (s.alive) reputationColor(s.reputation) else Ui.TextFaint,
            fontSize = if (compact) 10.sp else 12.sp,
            style = TabularNumbers,
            textAlign = TextAlign.End,
            modifier = Modifier.width(if (compact) 28.dp else 40.dp),
        )
    }
}

/** Tre bottoni per una nuova partita; il livello in corso è l'azione primaria. */
@Composable
private fun NewMatchButtons(current: Difficulty, onRestart: (Difficulty) -> Unit, tone: ButtonTone = ButtonTone.BLUE) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.new_match))
        // i tre livelli si dividono la larghezza in parti uguali: le etichette stanno intere in ogni lingua
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in Difficulty.entries) {
                UiButton(
                    difficultyLabel(d), onClick = { onRestart(d) }, modifier = Modifier.weight(1f), fill = true,
                    tone = if (d == current) ButtonTone.YELLOW else tone,
                )
            }
        }
    }
}

@Composable
private fun RecordsPanel(records: List<HighScore>, highlight: HighScore?) {
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    GamePanel(stringResource(R.string.records_title).uppercase(currentLocale()), Modifier.fillMaxWidth()) {
        if (records.isEmpty()) {
            Text(stringResource(R.string.records_empty), color = Ui.TextMuted, fontSize = 14.sp, style = BodyText)
            return@GamePanel
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Spacer(Modifier.width(28.dp))
            SectionLabel(stringResource(R.string.col_points), Modifier.width(60.dp))
            SectionLabel(stringResource(R.string.col_level), Modifier.width(80.dp))
            SectionLabel(stringResource(R.string.col_result), Modifier.width(56.dp))
            SectionLabel(stringResource(R.string.col_date))
        }
        records.forEachIndexed { i, r ->
            val isNew = r == highlight
            Row(
                Modifier
                    .fillMaxWidth()
                    .card(isNew)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RankBadge(i + 1, 20.dp)
                Spacer(Modifier.width(8.dp))
                OutlinedText("${r.score}", fontSize = 15.sp, outlineWidth = 2.dp, tabular = true, modifier = Modifier.width(60.dp))
                Column(Modifier.width(80.dp)) {
                    Text(difficultyLabel(r.difficulty), color = difficultyColor(r.difficulty), fontSize = 13.sp, maxLines = 1)
                    if (r.adaptPercent != 0) {
                        Text(DifficultyAdaptation.label(r.adaptPercent), color = Ui.TextMuted, fontSize = 10.sp, maxLines = 1)
                    }
                }
                Text(
                    if (r.won) stringResource(R.string.result_won) else "—",
                    color = if (r.won) Ui.Gold else Ui.TextFaint, fontSize = 13.sp, modifier = Modifier.width(56.dp),
                )
                Text(dateFormat.format(Date(r.timestampMillis)), color = Ui.TextMuted, fontSize = 12.sp, style = BodyText)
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
    onChangeGang: () -> Unit,
    onHowTo: () -> Unit,
    adaptations: Map<Difficulty, DifficultyAdaptation>,
    onResetAdapt: () -> Unit,
) {
    GamePanel(stringResource(R.string.btn_options).uppercase(currentLocale()), Modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.settings_entities))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in ENTITY_OPTIONS) ChoiceChip("$n", selected = entityCount == n) { onEntityCount(n) }
        }
        SectionLabel(stringResource(R.string.settings_duration))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (sec in DURATION_OPTIONS) ChoiceChip(formatClock(sec.toFloat()), selected = duration.toInt() == sec) { onDuration(sec.toFloat()) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(stringResource(R.string.settings_shadows), Modifier.weight(1f))
            ChoiceChip(stringResource(R.string.toggle_on), selected = shadows) { onShadows(true) }
            Spacer(Modifier.width(6.dp))
            ChoiceChip(stringResource(R.string.toggle_off), selected = !shadows) { onShadows(false) }
        }
        SectionLabel(stringResource(R.string.settings_adapt))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (d in Difficulty.entries) {
                    val pct = adaptations[d]?.percent ?: 0
                    Column {
                        Text(difficultyLabel(d), color = difficultyColor(d), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        OutlinedText(
                            if (pct == 0) "0%" else DifficultyAdaptation.label(pct),
                            color = when {
                                pct > 0 -> Ui.Bad
                                pct < 0 -> Ui.Good
                                else -> Ui.Text
                            },
                            fontSize = 15.sp,
                            outlineWidth = 2.dp,
                            tabular = true,
                        )
                    }
                }
            }
            UiButton(stringResource(R.string.adapt_reset), onClick = onResetAdapt, small = true, tone = ButtonTone.DEEP)
        }
        Text(stringResource(R.string.adapt_note), color = Ui.TextMuted, fontSize = 11.sp, style = BodyText.copy(shadow = null))
        NewMatchButtons(current, onRestart, ButtonTone.MUTED)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UiButton(stringResource(R.string.change_gang), onClick = onChangeGang, modifier = Modifier.weight(1f), fill = true, tone = ButtonTone.MUTED)
            UiButton(stringResource(R.string.howto_button), onClick = onHowTo, modifier = Modifier.weight(1f), fill = true, tone = ButtonTone.MUTED)
        }
        Text(
            String.format(
                Locale.ROOT, "%.1f fps · sim %.2f ms · cpu %.2f ms · %d entità · %d neutrali",
                stats.fps, stats.simMs, stats.cpuFrameMs, stats.entities, stats.neutrals,
            ),
            color = Ui.TextFaint,
            fontSize = 10.sp,
            style = BodyText.copy(shadow = null),
        )
    }
}

/** Scelta tra opzioni: mini-bottone chunky, giallo quando selezionato. */
@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    UiButton(text, onClick = onClick, small = true, tone = if (selected) ButtonTone.YELLOW else ButtonTone.DEEP)
}

@Composable
private fun ResultOverlay(
    result: MatchResult,
    scores: List<PlayerScore>,
    records: List<HighScore>,
    current: Difficulty,
    lastRecord: HighScore?,
    lastRecordPosition: Int,
    adaptChange: Pair<Int, Int>?,
    onRestart: (Difficulty) -> Unit,
    onChangeGang: () -> Unit,
    onOptions: () -> Unit,
) {
    val title = when {
        result.reason == EndReason.PLAYER_ELIMINATED -> stringResource(R.string.res_eliminated)
        0 in result.winners && result.winners.size > 1 -> stringResource(R.string.res_tie)
        0 in result.winners -> stringResource(R.string.res_won)
        else -> stringResource(R.string.res_other_won, playerName(result.winners.first()))
    }
    val subtitle = when (result.reason) {
        EndReason.TIMEOUT -> stringResource(R.string.sub_timeout)
        EndReason.LAST_STANDING -> stringResource(R.string.sub_last_standing)
        EndReason.PLAYER_ELIMINATED -> stringResource(R.string.sub_eliminated)
        EndReason.MONEY_MAJORITY ->
            if (0 in result.winners) stringResource(R.string.sub_money_you) else stringResource(R.string.sub_money_other)
    }
    Box(
        // Lo sfondo intercetta i tocchi: il joystick sotto resta inattivo.
        Modifier.fillMaxSize().menuBackdrop(Ui.Scrim).pointerInput(Unit) { detectDragGestures { _, _ -> } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // titolo grande giallo con contorno spesso (interlinea esplicita: niente righe accavallate)
                OutlinedText(
                    title.uppercase(currentLocale()),
                    color = Ui.Coral,
                    fontSize = 36.sp,
                    lineHeight = 42.sp,
                    outlineWidth = 5.dp,
                    textAlign = TextAlign.Center,
                )
                OutlinedText(subtitle, fontSize = 15.sp, outlineWidth = 2.5.dp, textAlign = TextAlign.Center)
                if (adaptChange != null) {
                    val (old, new) = adaptChange
                    val pct = if (new == 0) "0%" else DifficultyAdaptation.label(new)
                    OutlinedText(
                        stringResource(if (new > old) R.string.adapt_up else R.string.adapt_down, difficultyLabel(current), pct),
                        color = Ui.Peach,
                        fontSize = 13.sp,
                        outlineWidth = 2.dp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SectionLabel(stringResource(R.string.label_score))
                OutlinedText("${result.peakSizes[0]}", fontSize = 52.sp, outlineWidth = 5.dp, tabular = true)
                if (lastRecordPosition >= 0) {
                    Box(
                        Modifier.background(Ui.Accent, RoundedCornerShape(50)).border(2.5.dp, Ui.Ink, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                    ) {
                        OutlinedText(stringResource(R.string.new_record, lastRecordPosition + 1), fontSize = 14.sp, outlineWidth = 2.5.dp)
                    }
                }
            }
            val byPlayer = scores.associateBy { it.player }
            GamePanel(stringResource(R.string.label_ranking).uppercase(currentLocale()), Modifier.fillMaxWidth()) {
                ScoreLegend()
                result.ranking.forEachIndexed { i, p ->
                    ScoreRow(i + 1, byPlayer[p] ?: PlayerScore(p, 0, false))
                }
            }
            GamePanel(stringResource(R.string.label_money).uppercase(currentLocale()), Modifier.fillMaxWidth()) {
                val cash = result.cash
                cash.indices.sortedByDescending { cash[it] }.forEachIndexed { i, p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RankBadge(i + 1, 20.dp)
                        Spacer(Modifier.width(6.dp))
                        GangDot(LocalGangs.current.getOrNull(p))
                        Text(
                            playerName(p),
                            color = if (p == 0) Ui.Accent else Ui.TextMuted,
                            fontSize = 13.sp,
                            fontWeight = if (p == 0) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(start = 8.dp).width(140.dp),
                        )
                        OutlinedText(formatCash(cash[p]), color = MoneyGreen, fontSize = 15.sp, outlineWidth = 2.dp, tabular = true)
                    }
                }
            }
            NewMatchButtons(current, onRestart)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UiButton(stringResource(R.string.change_gang), onClick = onChangeGang, modifier = Modifier.weight(1f), fill = true)
                UiButton(stringResource(R.string.btn_options), onClick = onOptions, modifier = Modifier.weight(1f), fill = true, icon = HudIcon.OPTIONS)
            }
            RecordsPanel(records, highlight = lastRecord?.takeIf { lastRecordPosition >= 0 })
        }
    }
}

/** " +10%" accanto al nome del livello, vuoto senza adattamento. */
private fun adaptSuffix(percent: Int): String =
    if (percent == 0) "" else " " + DifficultyAdaptation.label(percent)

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

// ------------------------------------------------------------------ guida di onboarding

/** Una scheda della guida: titolo, testo e disegno illustrativo. */
private data class OnboardingPage(val title: Int, val text: Int, val art: OnboardingArt)

private enum class OnboardingArt { GOAL, FIGHT, LOOT, POLICE, SPECIAL, CONTROLS }

private val ONBOARDING_PAGES = listOf(
    OnboardingPage(R.string.onb_goal_title, R.string.onb_goal_text, OnboardingArt.GOAL),
    OnboardingPage(R.string.onb_fight_title, R.string.onb_fight_text, OnboardingArt.FIGHT),
    OnboardingPage(R.string.onb_loot_title, R.string.onb_loot_text, OnboardingArt.LOOT),
    OnboardingPage(R.string.onb_police_title, R.string.onb_police_text, OnboardingArt.POLICE),
    OnboardingPage(R.string.onb_special_title, R.string.onb_special_text, OnboardingArt.SPECIAL),
    OnboardingPage(R.string.onb_controls_title, R.string.onb_controls_text, OnboardingArt.CONTROLS),
)

/**
 * Guida alle regole: schede da scorrere con un disegno ciascuna. Compare al primo avvio e si
 * riapre da "Come si gioca". [onDone] viene chiamato alla fine o con "Salta".
 */
@Composable
private fun OnboardingGuide(onDone: () -> Unit) {
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { ONBOARDING_PAGES.size })
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val last = pager.currentPage == ONBOARDING_PAGES.lastIndex
    Box(
        Modifier.fillMaxSize().menuBackdrop().pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(stringResource(R.string.howto_button))
                Spacer(Modifier.weight(1f))
                if (!last) UiButton(stringResource(R.string.onb_skip), onClick = onDone, small = true)
            }
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val page = ONBOARDING_PAGES[index]
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.panel().padding(16.dp)) {
                        OnboardingArtView(page.art, Modifier.size(width = 240.dp, height = 150.dp))
                    }
                    OutlinedText(
                        stringResource(page.title).uppercase(currentLocale()),
                        color = Ui.Coral,
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        outlineWidth = 4.5.dp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(page.text),
                        color = Ui.TextMuted,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        style = BodyText,
                    )
                }
            }
            // pallini di avanzamento
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(ONBOARDING_PAGES.size) { i ->
                    Box(
                        Modifier
                            .size(if (i == pager.currentPage) 10.dp else 8.dp)
                            .background(if (i == pager.currentPage) Ui.Accent else Ui.TextFaint, CircleShape),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (pager.currentPage > 0) {
                    UiButton(
                        stringResource(R.string.onb_back),
                        onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        modifier = Modifier.width(130.dp),
                    )
                }
                UiButton(
                    stringResource(if (last) R.string.onb_start else R.string.onb_next),
                    onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    modifier = Modifier.width(130.dp),
                    primary = true,
                )
            }
        }
    }
}

/** Disegni semplici delle schede, con i colori del gioco. */
@Composable
private fun OnboardingArtView(art: OnboardingArt, modifier: Modifier) {
    val white = Color(0xFFF2F2F2)
    val gangA = rgb(Gangs.byId(0).body)        // Neon Vipers
    val gangAHead = rgb(Gangs.byId(0).head)
    val gangB = rgb(Gangs.byId(4).body)        // Sunset Syndicate
    val police = PoliceColor
    val special = SpecialColor
    val money = MoneyGreen
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun person(x: Float, y: Float, body: Color, head: Color = body, scale: Float = 1f) {
            val r = h * 0.045f * scale
            drawRoundRect(body, topLeft = Offset(x - r, y - r * 0.4f), size = androidx.compose.ui.geometry.Size(r * 2, r * 2.4f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
            drawCircle(head, radius = r * 0.85f, center = Offset(x, y - r * 1.2f))
        }
        fun crowd(cx: Float, cy: Float, n: Int, body: Color, head: Color, spread: Float) {
            for (k in 0 until n) {
                val a = k * 2.4f
                val d = spread * kotlin.math.sqrt((k + 1f) / n)
                person(cx + kotlin.math.cos(a) * d, cy + kotlin.math.sin(a) * d * 0.6f, body, head)
            }
            person(cx, cy - h * 0.02f, body, head, scale = 1.6f) // capo più grande
        }
        fun arrow(from: Offset, to: Offset, color: Color) {
            drawLine(color, from, to, strokeWidth = h * 0.03f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val dir = (to - from) / (to - from).getDistance()
            val n = Offset(-dir.y, dir.x)
            val head = androidx.compose.ui.graphics.Path().apply {
                moveTo(to.x + dir.x * h * 0.05f, to.y + dir.y * h * 0.05f)
                lineTo(to.x - dir.x * h * 0.04f + n.x * h * 0.05f, to.y - dir.y * h * 0.04f + n.y * h * 0.05f)
                lineTo(to.x - dir.x * h * 0.04f - n.x * h * 0.05f, to.y - dir.y * h * 0.04f - n.y * h * 0.05f)
                close()
            }
            drawPath(head, color)
        }
        when (art) {
            OnboardingArt.GOAL -> {
                listOf(0.12f to 0.3f, 0.2f to 0.75f, 0.85f to 0.25f, 0.9f to 0.7f, 0.7f to 0.85f, 0.32f to 0.2f)
                    .forEach { (x, y) -> person(w * x, h * y, white) }
                crowd(w * 0.5f, h * 0.55f, 9, gangA, gangAHead, h * 0.16f)
                arrow(Offset(w * 0.32f, h * 0.62f), Offset(w * 0.22f, h * 0.72f), Ui.TextMuted)
            }
            OnboardingArt.FIGHT -> {
                crowd(w * 0.28f, h * 0.55f, 14, gangA, gangAHead, h * 0.22f)
                crowd(w * 0.8f, h * 0.55f, 4, gangB, gangB, h * 0.1f)
                arrow(Offset(w * 0.68f, h * 0.55f), Offset(w * 0.5f, h * 0.55f), Ui.TextMuted)
            }
            OnboardingArt.LOOT -> {
                // auto con fascio verde e mazzetta
                drawRoundRect(Color(0xFFE9C6C6), topLeft = Offset(w * 0.3f, h * 0.55f), size = androidx.compose.ui.geometry.Size(w * 0.4f, h * 0.22f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.04f, h * 0.04f))
                drawRoundRect(Color(0xFF3A4A5C), topLeft = Offset(w * 0.38f, h * 0.45f), size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.12f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.03f, h * 0.03f))
                drawRect(money.copy(alpha = 0.6f), topLeft = Offset(w * 0.49f, h * 0.02f), size = androidx.compose.ui.geometry.Size(w * 0.02f, h * 0.45f))
                drawRect(money, topLeft = Offset(w * 0.43f, h * 0.18f), size = androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.1f))
                person(w * 0.15f, h * 0.8f, gangA, gangAHead, 1.4f)
                arrow(Offset(w * 0.2f, h * 0.72f), Offset(w * 0.28f, h * 0.66f), Ui.TextMuted)
            }
            OnboardingArt.POLICE -> {
                crowd(w * 0.7f, h * 0.55f, 8, gangB, gangB, h * 0.15f)
                for (k in 0 until 5) person(w * (0.12f + (k % 3) * 0.08f), h * (0.45f + (k / 3) * 0.2f), police, Color(0xFF93C5FD))
                person(w * 0.3f, h * 0.55f, police, Color(0xFF93C5FD), 1.6f)
                drawRect(Color(0xFFFF2D2D), topLeft = Offset(w * 0.3f - h * 0.05f, h * 0.34f), size = androidx.compose.ui.geometry.Size(h * 0.05f, h * 0.03f))
                drawRect(Color(0xFF2D6BFF), topLeft = Offset(w * 0.3f, h * 0.34f), size = androidx.compose.ui.geometry.Size(h * 0.05f, h * 0.03f))
                arrow(Offset(w * 0.38f, h * 0.55f), Offset(w * 0.52f, h * 0.55f), Ui.TextMuted)
            }
            OnboardingArt.SPECIAL -> {
                crowd(w * 0.5f, h * 0.55f, 22, gangA, gangAHead, h * 0.25f)
                listOf(0.08f to 0.3f, 0.1f to 0.75f, 0.9f to 0.3f, 0.92f to 0.72f, 0.5f to 0.1f).forEach { (x, y) ->
                    person(w * x, h * y, special, Color(0xFF0A0A12), 1.1f)
                }
            }
            OnboardingArt.CONTROLS -> {
                val c = Offset(w * 0.5f, h * 0.55f)
                drawCircle(Ui.TextMuted, radius = h * 0.3f, center = c, style = Stroke(width = h * 0.02f))
                drawCircle(Ui.Text.copy(alpha = 0.7f), radius = h * 0.11f, center = c + Offset(h * 0.16f, -h * 0.08f))
                arrow(c, c + Offset(h * 0.12f, -h * 0.06f), Ui.Accent)
                person(w * 0.15f, h * 0.7f, gangA, gangAHead, 1.6f)
            }
        }
    }
}
