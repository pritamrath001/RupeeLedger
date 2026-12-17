package com.example.ui.screens

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.LocalLedgerColors
import com.example.viewmodel.HelpChapter
import com.example.viewmodel.HelpGuideDefaults
import com.example.viewmodel.HelpGuideViewModel
import com.example.viewmodel.HelpTranslationState
import java.util.Locale

private val CoralAccent = Color(0xFFF45B4E)

/**
 * Selects a natural female voice for the target BCP-47 locale using Android TextToSpeech,
 * preferring local/available female voices and applying a gentle feminine pitch adjustment.
 */
private class FemaleVoiceTtsManager(
    context: Context,
    private val onActiveChapterChanged: (String?) -> Unit,
    private val onStatusNotice: (String?) -> Unit
) {
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pendingAction: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val chapterId = utteranceId?.substringBefore("::")
                        onActiveChapterChanged(chapterId)
                    }

                    override fun onDone(utteranceId: String?) {
                        val isLast = utteranceId?.endsWith("::LAST") == true
                        if (isLast) {
                            onActiveChapterChanged(null)
                        }
                    }

                    @Deprecated("Deprecated in Android API")
                    override fun onError(utteranceId: String?) {
                        onActiveChapterChanged(null)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onActiveChapterChanged(null)
                    }
                })
                pendingAction?.invoke()
                pendingAction = null
            } else {
                onStatusNotice("Audio engine could not initialize on this device.")
            }
        }
    }

    fun speakChapters(
        chapters: List<HelpChapter>,
        bcp47Locale: String,
        speechRate: Float
    ) {
        if (chapters.isEmpty()) return
        val action = {
            val engine = tts
            if (engine != null) {
                engine.stop()
                configureFemaleVoiceForLocale(engine, bcp47Locale, speechRate)
                chapters.forEachIndexed { index, chapter ->
                    val text = chapter.fullSpokenText()
                    val chunks = splitIntoTtsChunks(text)
                    chunks.forEachIndexed { chunkIdx, part ->
                        val isLastOverall = index == chapters.lastIndex && chunkIdx == chunks.lastIndex
                        val uttId = if (isLastOverall) "${chapter.id}::LAST" else "${chapter.id}::$chunkIdx"
                        val queueMode = if (index == 0 && chunkIdx == 0) {
                            TextToSpeech.QUEUE_FLUSH
                        } else {
                            TextToSpeech.QUEUE_ADD
                        }
                        val params = Bundle()
                        engine.speak(part, queueMode, params, uttId)
                    }
                }
            }
        }
        if (isReady) {
            action()
        } else {
            pendingAction = action
        }
    }

    fun stop() {
        pendingAction = null
        tts?.stop()
        onActiveChapterChanged(null)
    }

    fun shutdown() {
        pendingAction = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun configureFemaleVoiceForLocale(
        engine: TextToSpeech,
        bcp47Locale: String,
        speechRate: Float
    ) {
        val targetLocale = Locale.forLanguageTag(bcp47Locale.ifBlank { "hi-IN" })
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back gracefully to same base language or Indian English / Hindi
            val baseOnly = Locale(targetLocale.language)
            val fallbackRes = engine.setLanguage(baseOnly)
            if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                onStatusNotice("Device TTS voice pack for ${targetLocale.displayLanguage} is limited; using closest voice.")
            } else {
                onStatusNotice(null)
            }
        } else {
            onStatusNotice(null)
        }

        val femaleVoice = pickBestFemaleVoice(engine.voices.orEmpty(), targetLocale)
        if (femaleVoice != null) {
            engine.voice = femaleVoice
            // Subtle warm female tone
            engine.setPitch(1.08f)
        } else {
            // Gentle higher pitch so default voice sounds clearly feminine
            engine.setPitch(1.22f)
        }
        engine.setSpeechRate(speechRate.coerceIn(0.65f, 1.5f))
    }

    private fun pickBestFemaleVoice(voices: Set<Voice>, targetLocale: Locale): Voice? {
        if (voices.isEmpty()) return null
        val sameLang = voices.filter {
            it.locale.language.equals(targetLocale.language, ignoreCase = true)
        }
        if (sameLang.isEmpty()) return null

        val femaleHints = listOf(
            "female", "woman", "girl", "sfg", "-f0", "_f0",
            "hia", "hic", "hid", "hie", "ena", "enc", "ene", "eng",
            "mra", "gua", "bna", "tac", "tea", "kna", "mla", "paa", "ura",
            "wavenet-a", "wavenet-c", "wavenet-e", "wavenet-f",
            "neural2-a", "neural2-c", "neural2-e", "standard-a", "standard-c"
        )
        val maleHints = listOf(
            "male", "man", "boy", "-m0", "_m0",
            "hib", "hif", "enb", "end", "enf",
            "wavenet-b", "wavenet-d", "neural2-b", "neural2-d", "standard-b", "standard-d"
        )

        return sameLang.maxByOrNull { voice ->
            val nameLower = voice.name.lowercase(Locale.ROOT)
            val featuresLower = voice.features.joinToString(" ").lowercase(Locale.ROOT)
            var score = 0
            if (voice.locale.country.equals(targetLocale.country, ignoreCase = true)) score += 15
            if (!voice.isNetworkConnectionRequired) score += 10
            if (femaleHints.any { it in nameLower || it in featuresLower }) score += 50
            if (maleHints.any { it in nameLower || it in featuresLower } && "female" !in nameLower) score -= 45
            if (voice.quality >= Voice.QUALITY_HIGH) score += 8
            score
        }
    }

    private fun splitIntoTtsChunks(text: String, maxLen: Int = 900): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val result = mutableListOf<String>()
        var remaining = text.trim()
        while (remaining.length > maxLen) {
            val splitAt = remaining.lastIndexOf('.', maxLen).takeIf { it > 200 }
                ?: remaining.lastIndexOf('।', maxLen).takeIf { it > 200 }
                ?: remaining.lastIndexOf(' ', maxLen).takeIf { it > 200 }
                ?: maxLen
            result.add(remaining.substring(0, splitAt + 1).trim())
            remaining = remaining.substring(splitAt + 1).trim()
        }
        if (remaining.isNotEmpty()) result.add(remaining)
        return result
    }
}

@Composable
internal fun HelpGuideScreen(
    initialLanguagePreference: String,
    onBack: () -> Unit,
    helpViewModel: HelpGuideViewModel = viewModel()
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    val uiState by helpViewModel.state.collectAsStateWithLifecycle()

    var customLanguageInput by remember { mutableStateOf("") }
    var activeSpeakingChapterId by remember { mutableStateOf<String?>(null) }
    var ttsNotice by remember { mutableStateOf<String?>(null) }
    var speechRate by remember { mutableFloatStateOf(0.95f) }
    var expandedChapterId by remember { mutableStateOf<String?>("overview") }

    val ttsManager = remember(context) {
        FemaleVoiceTtsManager(
            context = context,
            onActiveChapterChanged = { id -> activeSpeakingChapterId = id },
            onStatusNotice = { msg -> ttsNotice = msg }
        )
    }

    DisposableEffect(ttsManager) {
        onDispose { ttsManager.shutdown() }
    }

    // Respect user's language setting once on first open
    var initializedLang by remember { mutableStateOf(false) }
    LaunchedEffect(initialLanguagePreference) {
        if (!initializedLang) {
            initializedLang = true
            if (initialLanguagePreference.contains("English", ignoreCase = true)) {
                helpViewModel.selectLanguage("English", "en-IN")
            } else {
                helpViewModel.selectLanguage("हिन्दी", "hi-IN")
            }
        }
    }

    BackHandler {
        ttsManager.stop()
        onBack()
    }

    val readyState = uiState as? HelpTranslationState.Ready
    val currentLanguageName = when (val s = uiState) {
        is HelpTranslationState.Ready -> s.languageName
        is HelpTranslationState.Loading -> s.targetLanguage
        is HelpTranslationState.Error -> s.targetLanguage
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        ttsManager.stop()
                        onBack()
                    },
                    modifier = Modifier.testTag("help_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = "Help & Complete Guide",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Read or Listen (Female Voice) in Any Language",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        // Language Picker + Custom Any-Language Input Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(HelpGuideDefaults.presets, key = { it.code }) { preset ->
                    val selected = currentLanguageName.equals(preset.displayName, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            ttsManager.stop()
                            helpViewModel.selectLanguage(preset.displayName, preset.bcp47Locale)
                        },
                        label = { Text(preset.displayName, fontSize = 13.sp) },
                        modifier = Modifier.testTag("help_lang_${preset.code}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customLanguageInput,
                    onValueChange = { if (it.length <= 32) customLanguageInput = it },
                    placeholder = { Text("Any other language (e.g. Bhojpuri, Nepali, Odia...)", fontSize = 12.sp) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("help_custom_lang_input")
                )
                Button(
                    onClick = {
                        val query = customLanguageInput.trim()
                        if (query.isNotEmpty()) {
                            ttsManager.stop()
                            helpViewModel.selectLanguage(query)
                            customLanguageInput = ""
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralAccent, contentColor = Color.White),
                    modifier = Modifier.testTag("help_translate_btn")
                ) {
                    Text("Go", fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)

        // Female Voice Audio Player Control Bar
        if (readyState != null) {
            val isSpeaking = activeSpeakingChapterId != null
            Surface(
                color = if (isSpeaking) CoralAccent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(CoralAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = "Female voice audio guide",
                                    tint = CoralAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Female Voice Audio (${readyState.languageName})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isSpeaking) "Listening aloud..." else "Tap Listen All or speaker on any topic",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSpeaking) CoralAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isSpeaking) {
                                    ttsManager.stop()
                                } else {
                                    ttsManager.speakChapters(
                                        chapters = readyState.chapters,
                                        bcp47Locale = readyState.bcp47Locale,
                                        speechRate = speechRate
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSpeaking) MaterialTheme.colorScheme.error else CoralAccent,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("help_listen_all_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSpeaking) "Stop" else "Listen All", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Speed Selector Row
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Voice Speed:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(0.8f to "Slow", 0.95f to "Normal", 1.15f to "Fast").forEach { (rate, label) ->
                            val selected = kotlin.math.abs(speechRate - rate) < 0.05f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) CoralAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) CoralAccent else ledgerColors.cardBorder
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { speechRate = rate }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) CoralAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (!ttsNotice.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = ttsNotice!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
        }

        // Main Body: Loading / Error / Detailed Chapters
        when (val state = uiState) {
            is HelpTranslationState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = CoralAccent)
                        Text(
                            text = "Translating complete guide into ${state.targetLanguage}...",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            is HelpTranslationState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { helpViewModel.selectLanguage(state.targetLanguage) }) {
                                Text("Retry")
                            }
                            OutlinedButton(onClick = { helpViewModel.selectLanguage("हिन्दी", "hi-IN") }) {
                                Text("Back to हिन्दी")
                            }
                        }
                    }
                }
            }

            is HelpTranslationState.Ready -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.chapters, key = { it.id }) { chapter ->
                        val isExpanded = expandedChapterId == chapter.id || activeSpeakingChapterId == chapter.id
                        val isThisSpeaking = activeSpeakingChapterId == chapter.id

                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isThisSpeaking) {
                                    CoralAccent.copy(alpha = 0.06f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isThisSpeaking) 1.5.dp else 1.dp,
                                color = if (isThisSpeaking) CoralAccent else ledgerColors.cardBorder
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedChapterId = if (isExpanded) null else chapter.id
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = chapter.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isThisSpeaking) CoralAccent else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!isExpanded) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = chapter.summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            if (isThisSpeaking) {
                                                ttsManager.stop()
                                            } else {
                                                expandedChapterId = chapter.id
                                                ttsManager.speakChapters(
                                                    chapters = listOf(chapter),
                                                    bcp47Locale = state.bcp47Locale,
                                                    speechRate = speechRate
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("help_speak_${chapter.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (isThisSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = if (isThisSpeaking) "Stop audio" else "Listen in female voice",
                                            tint = if (isThisSpeaking) CoralAccent else MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Icon(
                                        imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                AnimatedVisibility(visible = isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        HorizontalDivider(thickness = 0.5.dp, color = ledgerColors.cardBorder)
                                        Text(
                                            text = chapter.summary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 21.sp
                                        )

                                        chapter.steps.forEachIndexed { idx, step ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "•",
                                                    color = CoralAccent,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp
                                                )
                                                Text(
                                                    text = step,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                                    lineHeight = 20.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }

                                        if (chapter.meaningTip.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = chapter.meaningTip,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    lineHeight = 19.sp,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
