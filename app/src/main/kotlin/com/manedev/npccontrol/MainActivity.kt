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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.manedev.npccontrol.render.FrameStats
import com.manedev.npccontrol.render.GameRenderer
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SpikeScreen()
            }
        }
    }
}

private val ENTITY_OPTIONS = intArrayOf(250, 500, 1000, 2000, 4000)

@Composable
private fun SpikeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var stats by remember { mutableStateOf(FrameStats()) }
    var entityCount by remember { mutableIntStateOf(1000) }
    var shadows by remember { mutableStateOf(true) }
    val renderer = remember { GameRenderer(context.applicationContext) { stats = it } }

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
            Modifier
                .safeDrawingPadding()
                .padding(12.dp)
                .fillMaxWidth()
                .background(Color(0xAA1B1030), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                String.format(
                    Locale.ROOT, "%.1f fps · sim %.2f ms · cpu %.2f ms",
                    stats.fps, stats.simMs, stats.cpuFrameMs,
                ),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Text(
                "${stats.entities} entità · la tua folla ${stats.playerCrowd} · neutrali ${stats.neutrals}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in ENTITY_OPTIONS) {
                    FilterChip(
                        selected = entityCount == n,
                        onClick = {
                            entityCount = n
                            renderer.newMatch(n)
                        },
                        label = { Text(n.toString()) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ombre", color = Color.White, modifier = Modifier.padding(end = 8.dp))
                Switch(checked = shadows, onCheckedChange = {
                    shadows = it
                    renderer.setShadowsEnabled(it)
                })
            }
        }
    }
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
