package com.example.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Allows Settings pickers to preview any of the 12 click sounds on demand.
 */
val LocalTapSoundPreview = staticCompositionLocalOf<(String) -> Unit> { {} }

/**
 * Synthesizes and plays 12 distinct, soft, pleasant UI click sounds via Android SoundPool.
 * All WAVs (~3 KB each) are generated once on Dispatchers.IO into app cacheDir.
 */
private class AppClickSoundEngine(context: Context) {
    private val appContext = context.applicationContext
    private var soundPool: SoundPool? = null
    private val soundIdByStyle = ConcurrentHashMap<String, Int>()
    private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()

    suspend fun prepareAll() = withContext(Dispatchers.IO) {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build()

            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    loadedSampleIds.add(sampleId)
                }
            }
            soundPool = pool

            ClickSoundCatalog.allSounds.forEach { option ->
                val wavFile = File(appContext.cacheDir, "rl_tap_${option.id}_v2.wav")
                if (!wavFile.exists() || wavFile.length() < 100L) {
                    val bytes = synthesizeWavForStyle(option.id)
                    FileOutputStream(wavFile).use { it.write(bytes) }
                }
                val sid = pool.load(wavFile.absolutePath, 1)
                if (sid != 0) {
                    soundIdByStyle[option.id] = sid
                }
            }
        }
    }

    @Volatile
    private var lastStreamId: Int = 0

    fun playTap(styleId: String, overridePrevious: Boolean = false) {
        val pool = soundPool ?: return
        val resolvedId = ClickSoundCatalog.resolve(styleId).id
        val sid = soundIdByStyle[resolvedId] ?: soundIdByStyle[ClickSoundCatalog.DEFAULT_ID] ?: return
        if (sid in loadedSampleIds) {
            runCatching {
                if (overridePrevious && lastStreamId != 0) {
                    pool.stop(lastStreamId)
                }
                val vol = if (overridePrevious) 0.72f else 0.54f
                lastStreamId = pool.play(sid, vol, vol, 1, 0, 1.0f)
            }
        }
    }

    fun release() {
        lastStreamId = 0
        loadedSampleIds.clear()
        soundIdByStyle.clear()
        runCatching { soundPool?.release() }
        soundPool = null
    }

    private fun synthesizeWavForStyle(styleId: String): ByteArray {
        val sampleRate = 44100
        val durationSec = when (styleId) {
            "soft_tick" -> 0.018
            "silk_snap" -> 0.024
            "bamboo_clack" -> 0.032
            "crystal_bubble", "velvet_pop", "water_drop" -> 0.038
            "marimba_tap" -> 0.048
            "coin_clink" -> 0.056
            "kalimba_pluck", "bell_shimmer" -> 0.064
            "harp_note" -> 0.072
            "zen_chime" -> 0.085
            else -> 0.036
        }
        val numSamples = (sampleRate * durationSec).toInt()
        val pcmData = ByteArray(numSamples * 2)

        var p1 = 0.0
        var p2 = 0.0
        var p3 = 0.0
        var noiseSeed = 1337L

        for (i in 0 until numSamples) {
            val t = i.toDouble() / sampleRate
            val prog = i.toDouble() / numSamples
            val attackSec = if (styleId == "soft_tick" || styleId == "silk_snap") 0.0012 else 0.0025
            val attack = if (t < attackSec) 0.5 * (1.0 - cos(PI * t / attackSec)) else 1.0
            val tailFade = if (prog > 0.84) (1.0 - prog) / 0.16 else 1.0

            val sample: Double = when (styleId) {
                "crystal_bubble" -> {
                    val f1 = 690.0 + 430.0 * prog
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 1.5) / sampleRate
                    (sin(p1) * 0.78 + sin(p2) * 0.22) * exp(-t * 105.0) * 0.42
                }
                "marimba_tap" -> {
                    val f1 = 523.25 // C5
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 4.0) / sampleRate
                    (sin(p1) * exp(-t * 68.0) * 0.80 + sin(p2) * exp(-t * 240.0) * 0.25) * 0.46
                }
                "water_drop" -> {
                    val f1 = 420.0 + 960.0 * prog * prog
                    p1 += 2.0 * PI * f1 / sampleRate
                    sin(p1) * exp(-t * 85.0) * 0.44
                }
                "soft_tick" -> {
                    p1 += 2.0 * PI * 1850.0 / sampleRate
                    p2 += 2.0 * PI * 920.0 / sampleRate
                    (sin(p1) * 0.6 + sin(p2) * 0.4) * exp(-t * 240.0) * 0.36
                }
                "kalimba_pluck" -> {
                    val f1 = 784.0 // G5
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 2.0) / sampleRate
                    p3 += 2.0 * PI * (f1 * 3.0) / sampleRate
                    (sin(p1) * 0.70 + sin(p2) * 0.22 + sin(p3) * 0.08 * exp(-t * 140.0)) * exp(-t * 52.0) * 0.42
                }
                "velvet_pop" -> {
                    val f1 = 290.0 + 240.0 * prog
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 2.0) / sampleRate
                    (sin(p1) * 0.85 + sin(p2) * 0.15) * exp(-t * 95.0) * 0.50
                }
                "bell_shimmer" -> {
                    p1 += 2.0 * PI * 1318.5 / sampleRate // E6
                    p2 += 2.0 * PI * 1975.5 / sampleRate // B6
                    p3 += 2.0 * PI * 2637.0 / sampleRate // E7
                    (sin(p1) * 0.62 + sin(p2) * 0.28 + sin(p3) * 0.10) * exp(-t * 56.0) * 0.34
                }
                "bamboo_clack" -> {
                    val f1 = 660.0 - 90.0 * prog
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * 1120.0 / sampleRate
                    (sin(p1) * 0.65 + sin(p2) * 0.35 * exp(-t * 180.0)) * exp(-t * 115.0) * 0.45
                }
                "harp_note" -> {
                    val f1 = 659.25 // E5
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 2.0) / sampleRate
                    p3 += 2.0 * PI * (f1 * 3.0) / sampleRate
                    (sin(p1) * 0.65 + sin(p2) * 0.25 * exp(-t * 35.0) + sin(p3) * 0.10 * exp(-t * 90.0)) * exp(-t * 44.0) * 0.42
                }
                "coin_clink" -> {
                    p1 += 2.0 * PI * 2093.0 / sampleRate // C7
                    p2 += 2.0 * PI * 2793.8 / sampleRate // F7
                    val secondHit = if (t > 0.012) exp(-(t - 0.012) * 70.0) else 0.0
                    (sin(p1) * exp(-t * 95.0) * 0.55 + sin(p2) * secondHit * 0.45) * 0.34
                }
                "silk_snap" -> {
                    noiseSeed = (noiseSeed * 1103515245L + 12345L) and 0x7fffffffL
                    val noise = (noiseSeed.toDouble() / 0x7fffffffL) * 2.0 - 1.0
                    p1 += 2.0 * PI * 1240.0 / sampleRate
                    (sin(p1) * 0.72 + noise * 0.28 * exp(-t * 280.0)) * exp(-t * 165.0) * 0.38
                }
                "zen_chime" -> {
                    val f1 = 587.33 // D5
                    p1 += 2.0 * PI * f1 / sampleRate
                    p2 += 2.0 * PI * (f1 * 2.01) / sampleRate // subtle singing bowl shimmer beat
                    (sin(p1) * 0.74 + sin(p2) * 0.26) * exp(-t * 38.0) * 0.40
                }
                else -> {
                    val f1 = 690.0 + 430.0 * prog
                    p1 += 2.0 * PI * f1 / sampleRate
                    sin(p1) * exp(-t * 105.0) * 0.42
                }
            }

            val finalWave = sample * attack * tailFade
            val sampleInt = (finalWave * 32767.0).toInt().coerceIn(-32768, 32767)
            pcmData[i * 2] = (sampleInt and 0xFF).toByte()
            pcmData[i * 2 + 1] = ((sampleInt shr 8) and 0xFF).toByte()
        }

        val byteRate = sampleRate * 2
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(chunkSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16)
        writeShortLE(1)
        writeShortLE(1)
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2)
        writeShortLE(16)
        writeAscii("data")
        writeIntLE(dataSize)
        out.write(pcmData)
        return out.toByteArray()
    }
}

internal data class TapBurst(
    val id: Long,
    val center: Offset,
    val startNanos: Long,
    val styleId: String
)

internal const val BURST_DURATION_NANOS = 460_000_000L // 460ms tactile animation

/**
 * Global non-intrusive tap feedback layer wrapping the entire app.
 * Supports 12 Click Sounds and 12 Click Animations, independently toggleable.
 */
@Composable
fun TapFeedbackContainer(
    soundEnabled: Boolean,
    animationEnabled: Boolean,
    soundStyleId: String = ClickSoundCatalog.DEFAULT_ID,
    animationStyleId: String = ClickAnimationCatalog.DEFAULT_ID,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val currentSoundEnabled by rememberUpdatedState(soundEnabled)
    val currentAnimationEnabled by rememberUpdatedState(animationEnabled)
    val currentSoundStyleId by rememberUpdatedState(soundStyleId)
    val currentAnimationStyleId by rememberUpdatedState(animationStyleId)

    val soundEngine = remember(context) { AppClickSoundEngine(context) }
    LaunchedEffect(soundEngine) {
        soundEngine.prepareAll()
    }
    DisposableEffect(soundEngine) {
        onDispose { soundEngine.release() }
    }

    val activeBursts = remember { mutableStateListOf<TapBurst>() }
    var nextBurstId by remember { mutableLongStateOf(1L) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(activeBursts.isNotEmpty()) {
        while (activeBursts.isNotEmpty()) {
            withFrameNanos { now ->
                frameNanos = now
                activeBursts.removeAll { now - it.startNanos >= BURST_DURATION_NANOS }
            }
        }
    }

    val touchSlopPx = with(density) { 20.dp.toPx() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val previewSoundCallback = remember(soundEngine) {
        { previewStyleId: String -> soundEngine.playTap(previewStyleId, overridePrevious = true) }
    }

    CompositionLocalProvider(LocalTapSoundPreview provides previewSoundCallback) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(touchSlopPx) {
                    awaitPointerEventScope {
                        var downPos: Offset? = null
                        var downTimeMs = 0L
                        var movedTooFar = false

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val primaryChange = event.changes.firstOrNull() ?: continue

                            if (primaryChange.changedToDownIgnoreConsumed()) {
                                downPos = primaryChange.position
                                downTimeMs = primaryChange.uptimeMillis
                                movedTooFar = false
                            } else if (downPos != null) {
                                val dx = primaryChange.position.x - downPos.x
                                val dy = primaryChange.position.y - downPos.y
                                if (sqrt(dx * dx + dy * dy) > touchSlopPx) {
                                    movedTooFar = true
                                }

                                if (primaryChange.changedToUpIgnoreConsumed()) {
                                    val elapsed = primaryChange.uptimeMillis - downTimeMs
                                    if (!movedTooFar && elapsed in 0L..650L) {
                                        if (currentSoundEnabled) {
                                            soundEngine.playTap(currentSoundStyleId)
                                        }
                                        if (currentAnimationEnabled) {
                                            val now = System.nanoTime()
                                            if (activeBursts.size >= 6) {
                                                activeBursts.removeAt(0)
                                            }
                                            activeBursts.add(
                                                TapBurst(
                                                    id = nextBurstId++,
                                                    center = primaryChange.position,
                                                    startNanos = now,
                                                    styleId = currentAnimationStyleId
                                                )
                                            )
                                            frameNanos = now
                                        }
                                    }
                                    downPos = null
                                    movedTooFar = false
                                }
                            }
                        }
                    }
                }
        ) {
            content()

            if (animationEnabled && activeBursts.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val currentTime = if (frameNanos > 0L) frameNanos else System.nanoTime()
                    activeBursts.forEach { burst ->
                        val rawProgress = ((currentTime - burst.startNanos).toFloat() / BURST_DURATION_NANOS.toFloat())
                            .coerceIn(0f, 1f)
                        if (rawProgress < 1f) {
                            drawTapAnimationStyle(
                                styleId = burst.styleId,
                                center = burst.center,
                                rawProgress = rawProgress,
                                primaryColor = primaryColor,
                                secondaryColor = secondaryColor,
                                accentColor = tertiaryColor
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared drawing routine for all 12 click animation styles (used by both the global overlay
 * and the interactive live-preview tiles in Settings).
 */
internal fun DrawScope.drawTapAnimationStyle(
    styleId: String,
    center: Offset,
    rawProgress: Float,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color
) {
    val p = rawProgress.coerceIn(0f, 1f)
    val eased = FastOutSlowInEasing.transform(p)
    val fade = (1f - p).coerceIn(0f, 1f)

    when (styleId) {
        "sparkle_burst" -> {
            drawCircle(primaryColor.copy(alpha = 0.20f * fade), radius = 6.dp.toPx() + 20.dp.toPx() * eased, center = center)
            drawCircle(
                color = primaryColor.copy(alpha = 0.75f * fade),
                radius = 8.dp.toPx() + 30.dp.toPx() * eased,
                center = center,
                style = Stroke(width = (2.6.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx()))
            )
            drawCircle(
                color = secondaryColor.copy(alpha = 0.45f * fade),
                radius = 4.dp.toPx() + 18.dp.toPx() * eased,
                center = center,
                style = Stroke(width = 1.4.dp.toPx() * fade)
            )
            val dist = 10.dp.toPx() + 26.dp.toPx() * eased
            val rayLen = (6.dp.toPx() * fade).coerceAtLeast(1.dp.toPx())
            val dotR = (2.5.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx())
            for (i in 0 until 6) {
                val angle = (i * (2.0 * PI / 6)).toFloat() + eased * 0.35f
                val cosA = cos(angle)
                val sinA = sin(angle)
                val s = Offset(center.x + cosA * (dist - rayLen), center.y + sinA * (dist - rayLen))
                val e = Offset(center.x + cosA * dist, center.y + sinA * dist)
                val col = if (i % 2 == 0) primaryColor else secondaryColor
                drawLine(col.copy(alpha = 0.80f * fade), s, e, strokeWidth = (1.8.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx()), cap = StrokeCap.Round)
                drawCircle(col.copy(alpha = 0.85f * fade), radius = dotR, center = e)
            }
        }

        "water_ripple" -> {
            val offsets = listOf(0f, 0.18f, 0.36f)
            offsets.forEachIndexed { idx, delay ->
                val lp = ((p - delay) / (1f - delay)).coerceIn(0f, 1f)
                if (lp > 0f) {
                    val le = FastOutSlowInEasing.transform(lp)
                    val lf = (1f - lp).coerceIn(0f, 1f)
                    val col = if (idx % 2 == 0) primaryColor else secondaryColor
                    drawCircle(
                        color = col.copy(alpha = (0.72f - idx * 0.14f) * lf),
                        radius = 6.dp.toPx() + (34.dp.toPx() - idx * 4.dp.toPx()) * le,
                        center = center,
                        style = Stroke(width = (2.4.dp.toPx() * lf).coerceAtLeast(0.6.dp.toPx()))
                    )
                }
            }
            drawCircle(primaryColor.copy(alpha = 0.18f * fade), radius = 12.dp.toPx() * eased, center = center)
        }

        "confetti_pop" -> {
            val palette = listOf(
                primaryColor,
                secondaryColor,
                Color(0xFFF59E0B),
                Color(0xFFEC4899),
                Color(0xFF10B981),
                Color(0xFF6366F1)
            )
            val count = 10
            for (i in 0 until count) {
                val angle = (i * (2.0 * PI / count)).toFloat() + 0.25f
                val dist = 8.dp.toPx() + (26.dp.toPx() + (i % 3) * 6.dp.toPx()) * eased
                val gravityY = 10.dp.toPx() * p * p
                val pos = Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist + gravityY)
                val col = palette[i % palette.size].copy(alpha = 0.92f * fade)
                rotate(degrees = (i * 42f) + p * 180f, pivot = pos) {
                    val w = (5.5.dp.toPx() * (0.4f + 0.6f * fade))
                    val h = (3.dp.toPx() * (0.4f + 0.6f * fade))
                    drawRect(color = col, topLeft = Offset(pos.x - w / 2f, pos.y - h / 2f), size = Size(w, h))
                }
            }
        }

        "star_bloom" -> {
            drawCircle(primaryColor.copy(alpha = 0.24f * fade), radius = 10.dp.toPx() + 24.dp.toPx() * eased, center = center)
            val outerR = 10.dp.toPx() + 26.dp.toPx() * eased
            val innerR = outerR * 0.32f
            val starPath = Path().apply {
                for (i in 0 until 8) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val a = (i * PI / 4.0).toFloat()
                    val x = center.x + cos(a) * r
                    val y = center.y + sin(a) * r
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            rotate(degrees = eased * 45f, pivot = center) {
                drawPath(starPath, color = primaryColor.copy(alpha = 0.35f * fade))
                drawPath(starPath, color = primaryColor.copy(alpha = 0.88f * fade), style = Stroke(width = 2.dp.toPx() * fade))
            }
            drawCircle(secondaryColor.copy(alpha = 0.85f * fade), radius = 3.5.dp.toPx() * fade, center = center)
        }

        "heart_pulse" -> {
            val lift = 22.dp.toPx() * eased
            val heartCenter = Offset(center.x, center.y - lift)
            val s = (10.dp.toPx() + 12.dp.toPx() * eased) * (0.75f + 0.25f * fade)
            val heartColor = Color(0xFFE11D48)
            drawCircle(heartColor.copy(alpha = 0.16f * fade), radius = 8.dp.toPx() + 20.dp.toPx() * eased, center = center)
            val path = Path().apply {
                moveTo(heartCenter.x, heartCenter.y + s * 0.45f)
                cubicTo(
                    heartCenter.x - s * 0.9f, heartCenter.y - s * 0.15f,
                    heartCenter.x - s * 0.65f, heartCenter.y - s * 0.95f,
                    heartCenter.x, heartCenter.y - s * 0.35f
                )
                cubicTo(
                    heartCenter.x + s * 0.65f, heartCenter.y - s * 0.95f,
                    heartCenter.x + s * 0.9f, heartCenter.y - s * 0.15f,
                    heartCenter.x, heartCenter.y + s * 0.45f
                )
                close()
            }
            drawPath(path, color = heartColor.copy(alpha = 0.78f * fade))
            drawPath(path, color = Color.White.copy(alpha = 0.45f * fade), style = Stroke(width = 1.2.dp.toPx()))
        }

        "rupee_glow" -> {
            val gold = Color(0xFFD97706)
            val warmGold = Color(0xFFFBBF24)
            val r = 10.dp.toPx() + 24.dp.toPx() * eased
            drawCircle(warmGold.copy(alpha = 0.22f * fade), radius = r, center = center)
            drawCircle(gold.copy(alpha = 0.85f * fade), radius = r, center = center, style = Stroke(width = (2.8.dp.toPx() * fade).coerceAtLeast(0.7.dp.toPx())))
            drawCircle(warmGold.copy(alpha = 0.65f * fade), radius = r * 0.74f, center = center, style = Stroke(width = (1.4.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx())))
            for (i in 0 until 8) {
                val a = (i * (2.0 * PI / 8)).toFloat() + eased * 0.8f
                val d = r + 5.dp.toPx() * eased
                drawCircle(
                    color = if (i % 2 == 0) gold.copy(alpha = 0.9f * fade) else warmGold.copy(alpha = 0.9f * fade),
                    radius = (2.4.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx()),
                    center = Offset(center.x + cos(a) * d, center.y + sin(a) * d)
                )
            }
        }

        "firework_nova" -> {
            val count = 12
            val inner = 6.dp.toPx() + 14.dp.toPx() * eased
            val outer = 12.dp.toPx() + 28.dp.toPx() * eased
            for (i in 0 until count) {
                val a = (i * (2.0 * PI / count)).toFloat()
                val col = when (i % 3) {
                    0 -> primaryColor
                    1 -> secondaryColor
                    else -> Color(0xFFF59E0B)
                }
                val start = Offset(center.x + cos(a) * inner, center.y + sin(a) * inner)
                val end = Offset(center.x + cos(a) * outer, center.y + sin(a) * outer)
                drawLine(col.copy(alpha = 0.88f * fade), start, end, strokeWidth = (2.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx()), cap = StrokeCap.Round)
                drawCircle(col.copy(alpha = 0.95f * fade), radius = (2.2.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx()), center = end)
            }
        }

        "neon_pulse" -> {
            val outerR = 8.dp.toPx() + 34.dp.toPx() * eased
            val midR = 5.dp.toPx() + 22.dp.toPx() * eased
            drawCircle(primaryColor.copy(alpha = 0.25f * fade), radius = midR, center = center)
            drawCircle(primaryColor.copy(alpha = 0.90f * fade), radius = outerR, center = center, style = Stroke(width = (3.dp.toPx() * fade).coerceAtLeast(0.7.dp.toPx())))
            drawCircle(secondaryColor.copy(alpha = 0.85f * fade), radius = midR, center = center, style = Stroke(width = (2.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx())))
            drawCircle(Color.White.copy(alpha = 0.70f * fade), radius = 4.dp.toPx() * fade, center = center)
        }

        "diamond_prism" -> {
            val s1 = 12.dp.toPx() + 32.dp.toPx() * eased
            val s2 = 8.dp.toPx() + 20.dp.toPx() * eased
            rotate(degrees = 45f + eased * 45f, pivot = center) {
                drawRect(
                    color = primaryColor.copy(alpha = 0.82f * fade),
                    topLeft = Offset(center.x - s1 / 2f, center.y - s1 / 2f),
                    size = Size(s1, s1),
                    style = Stroke(width = (2.4.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx()))
                )
            }
            rotate(degrees = 45f - eased * 35f, pivot = center) {
                drawRect(
                    color = secondaryColor.copy(alpha = 0.65f * fade),
                    topLeft = Offset(center.x - s2 / 2f, center.y - s2 / 2f),
                    size = Size(s2, s2),
                    style = Stroke(width = (1.6.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx()))
                )
            }
        }

        "petal_bloom" -> {
            val petalDist = 8.dp.toPx() + 18.dp.toPx() * eased
            val petalW = 9.dp.toPx() * (0.5f + 0.5f * fade)
            val petalH = 15.dp.toPx() * (0.5f + 0.5f * fade)
            for (i in 0 until 6) {
                val deg = i * 60f + eased * 25f
                val rad = (deg * PI / 180.0).toFloat()
                val pos = Offset(center.x + cos(rad) * petalDist, center.y + sin(rad) * petalDist)
                rotate(degrees = deg + 90f, pivot = pos) {
                    val col = if (i % 2 == 0) primaryColor else secondaryColor
                    drawOval(
                        color = col.copy(alpha = 0.52f * fade),
                        topLeft = Offset(pos.x - petalW / 2f, pos.y - petalH / 2f),
                        size = Size(petalW, petalH)
                    )
                }
            }
            drawCircle(accentColor.copy(alpha = 0.65f * fade), radius = 4.dp.toPx() * fade, center = center)
        }

        "orbital_dots" -> {
            val r = 8.dp.toPx() + 26.dp.toPx() * eased
            drawCircle(primaryColor.copy(alpha = 0.35f * fade), radius = r, center = center, style = Stroke(width = 1.2.dp.toPx() * fade))
            for (i in 0 until 4) {
                val baseAngle = (i * PI / 2.0).toFloat() + eased * 2.4f
                val pos = Offset(center.x + cos(baseAngle) * r, center.y + sin(baseAngle) * r)
                val trailAngle = baseAngle - 0.32f
                val trailPos = Offset(center.x + cos(trailAngle) * r, center.y + sin(trailAngle) * r)
                val col = if (i % 2 == 0) primaryColor else secondaryColor
                drawCircle(col.copy(alpha = 0.35f * fade), radius = 3.dp.toPx() * fade, center = trailPos)
                drawCircle(col.copy(alpha = 0.92f * fade), radius = (4.2.dp.toPx() * fade).coerceAtLeast(0.8.dp.toPx()), center = pos)
            }
        }

        "prism_flare" -> {
            val major = 10.dp.toPx() + 30.dp.toPx() * eased
            val minor = 6.dp.toPx() + 18.dp.toPx() * eased
            val w1 = (2.8.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx())
            val w2 = (1.6.dp.toPx() * fade).coerceAtLeast(0.5.dp.toPx())
            // Horizontal & vertical flare beams
            drawLine(primaryColor.copy(alpha = 0.88f * fade), Offset(center.x - major, center.y), Offset(center.x + major, center.y), w1, StrokeCap.Round)
            drawLine(primaryColor.copy(alpha = 0.88f * fade), Offset(center.x, center.y - major), Offset(center.x, center.y + major), w1, StrokeCap.Round)
            // Diagonal secondary beams
            val diag = minor * 0.707f
            drawLine(secondaryColor.copy(alpha = 0.70f * fade), Offset(center.x - diag, center.y - diag), Offset(center.x + diag, center.y + diag), w2, StrokeCap.Round)
            drawLine(secondaryColor.copy(alpha = 0.70f * fade), Offset(center.x + diag, center.y - diag), Offset(center.x - diag, center.y + diag), w2, StrokeCap.Round)
            drawCircle(primaryColor.copy(alpha = 0.30f * fade), radius = 9.dp.toPx() * fade, center = center)
        }

        else -> {
            drawCircle(
                color = primaryColor.copy(alpha = 0.72f * fade),
                radius = 8.dp.toPx() + 28.dp.toPx() * eased,
                center = center,
                style = Stroke(width = (2.4.dp.toPx() * fade).coerceAtLeast(0.6.dp.toPx()))
            )
        }
    }
}
