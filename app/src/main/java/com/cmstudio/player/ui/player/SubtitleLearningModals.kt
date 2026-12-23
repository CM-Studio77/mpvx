package com.cmstudio.player.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.cmstudio.player.subtitle.OnlineSubtitleClient
import com.cmstudio.player.subtitle.SubtitleBatchProgress
import com.cmstudio.player.subtitle.SubtitleLearningAndBatchEngine
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.VocabFlashcard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleWordLookupDialog(
    contextSentence: String,
    initialWord: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val translateLang by AppSettings.translateSubtitlesLang.collectAsState()
    val aiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
    val aiEndpoint by AppSettings.subtitleAiEndpoint.collectAsState()
    val aiModel by AppSettings.subtitleAiModel.collectAsState()

    val words = remember(contextSentence) {
        SubtitleLearningAndBatchEngine.extractTappableWords(contextSentence)
    }
    var manualQuery by remember(initialWord, words) {
        mutableStateOf(initialWord?.ifBlank { null } ?: words.firstOrNull().orEmpty())
    }
    var selectedWord by remember(initialWord, words) {
        mutableStateOf(initialWord?.ifBlank { null } ?: words.firstOrNull().orEmpty())
    }
    var meaningText by remember { mutableStateOf("") }
    var providerLabel by remember { mutableStateOf("") }
    var isLookingUp by remember { mutableStateOf(false) }

    LaunchedEffect(selectedWord, translateLang, aiEnabled, aiEndpoint, aiModel) {
        val target = selectedWord.trim()
        if (target.isEmpty()) {
            meaningText = ""
            return@LaunchedEffect
        }
        isLookingUp = true
        val apiKey = if (aiEnabled) AppSettings.getSubtitleAiApiKey() else ""
        val out = SubtitleLearningAndBatchEngine.lookupWordMeaning(
            rawWord = target,
            targetLang = translateLang,
            contextLine = contextSentence,
            aiApiKey = apiKey,
            aiEndpoint = aiEndpoint,
            aiModel = aiModel
        )
        meaningText = out.text
        providerLabel = out.provider
        isLookingUp = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Word Dictionary & Flashcards", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (words.isNotEmpty()) {
                    Text(
                        text = "Tap any word from the active line:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        words.take(24).forEach { w ->
                            FilterChip(
                                selected = selectedWord.equals(w, ignoreCase = true),
                                onClick = {
                                    selectedWord = w
                                    manualQuery = w
                                },
                                label = { Text(w, maxLines = 1) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = manualQuery,
                    onValueChange = { manualQuery = it },
                    label = { Text("Lookup word or phrase") },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(onClick = { selectedWord = manualQuery.trim() }) {
                            Text("Go")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedWord.ifBlank { "—" }} → ${OnlineSubtitleClient.languageDisplayName(translateLang)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (providerLabel.isNotBlank()) {
                                Text(
                                    text = providerLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isLookingUp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Looking up...", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text(
                                text = meaningText.ifBlank { "Tap a word or enter one above to translate." },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    enabled = meaningText.isNotBlank(),
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Word Translation", "$selectedWord: $meaningText"))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Button(
                    enabled = selectedWord.isNotBlank() && meaningText.isNotBlank() && !isLookingUp,
                    onClick = {
                        AppSettings.addVocabCard(
                            VocabFlashcard(
                                word = selectedWord,
                                translation = meaningText,
                                language = translateLang,
                                contextSentence = OnlineSubtitleClient.sanitizeSubtitleCue(contextSentence)
                            )
                        )
                        Toast.makeText(context, "Saved '$selectedWord' to Flashcards", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Card")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleBatchTranslateSheet(
    onAttachTranslatedSrt: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultLang by AppSettings.translateSubtitlesLang.collectAsState()
    val aiEnabled by AppSettings.subtitleAiEnabled.collectAsState()
    val aiEndpoint by AppSettings.subtitleAiEndpoint.collectAsState()
    val aiModel by AppSettings.subtitleAiModel.collectAsState()

    var targetLang by remember { mutableStateOf(defaultLang) }
    var pickedName by remember { mutableStateOf("") }
    var rawSourceText by remember { mutableStateOf("") }
    var parsedCueCount by remember { mutableStateOf(0) }
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<SubtitleBatchProgress?>(null) }
    var translatedSrt by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val pickFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        com.cmstudio.player.Utils.readTextBounded(it, 4 * 1024 * 1024)
                    }.orEmpty()
                }.getOrDefault("")
            }
            val cues = SubtitleLearningAndBatchEngine.parseSrtOrVttCues(loaded)
            if (cues.isEmpty()) {
                errorText = "No valid SRT/VTT cues found in that file."
                rawSourceText = ""
                parsedCueCount = 0
            } else {
                errorText = null
                rawSourceText = loaded
                parsedCueCount = cues.size
                pickedName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "subtitle.srt"
                translatedSrt = ""
            }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { destUri: Uri? ->
        destUri ?: return@rememberLauncherForActivityResult
        val textToSave = translatedSrt
        if (textToSave.isBlank()) return@rememberLauncherForActivityResult
        scope.launch {
            val savedOk = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(destUri)
                        ?: throw IllegalStateException("Could not open output stream")
                    out.use { it.write(textToSave.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (savedOk) "Translated subtitle saved" else "Failed to save translated subtitle",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Batch Translate Subtitle File", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Translate a full .srt / .vtt track cleanly with AI or multi-provider fallback",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }

            OutlinedButton(
                enabled = !isRunning,
                onClick = { pickFileLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (pickedName.isBlank()) "Pick .srt or .vtt File" else "$pickedName ($parsedCueCount cues)")
            }

            var showBatchLangPicker by remember { mutableStateOf(false) }
            val batchLangLabel = OnlineSubtitleClient.TRANSLATION_LANGUAGES
                .firstOrNull { it.first.equals(targetLang, ignoreCase = true) }?.second ?: targetLang.uppercase()
            Text("Target Language", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("en" to "English", "hi" to "Hindi", "bn" to "Bengali", "mr" to "Marathi", "ta" to "Tamil", "te" to "Telugu", "pl" to "Polish", "es" to "Spanish", "fr" to "French", "de" to "German", "ar" to "Arabic", "ru" to "Russian", "ja" to "Japanese", "ko" to "Korean", "zh-CN" to "Chinese").forEach { (code, label) ->
                    FilterChip(
                        selected = targetLang.equals(code, ignoreCase = true),
                        onClick = { if (!isRunning) targetLang = code },
                        label = { Text(label) }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { if (!isRunning) showBatchLangPicker = true },
                    label = { Text("More (${OnlineSubtitleClient.TRANSLATION_LANGUAGES.size}) • $batchLangLabel") }
                )
            }
            if (showBatchLangPicker) {
                com.cmstudio.player.ui.settings.SearchableLanguagePickerDialog(
                    title = "Target Translation Language",
                    languages = OnlineSubtitleClient.TRANSLATION_LANGUAGES,
                    selectedCode = targetLang,
                    onSelect = {
                        targetLang = it
                        showBatchLangPicker = false
                    },
                    onDismiss = { showBatchLangPicker = false }
                )
            }

            if (isRunning && progress != null) {
                val p = progress!!
                val frac = if (p.totalCues > 0) p.completedCues.toFloat() / p.totalCues else 0f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text(p.phase, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (!errorText.isNullOrBlank()) {
                Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = rawSourceText.isNotBlank() && !isRunning,
                onClick = {
                    isRunning = true
                    errorText = null
                    scope.launch {
                        val key = if (aiEnabled) AppSettings.getSubtitleAiApiKey() else ""
                        val res = SubtitleLearningAndBatchEngine.batchTranslateSubtitleText(
                            rawContent = rawSourceText,
                            targetLang = targetLang,
                            aiApiKey = key,
                            aiEndpoint = aiEndpoint,
                            aiModel = aiModel,
                            onProgress = { progress = it }
                        )
                        isRunning = false
                        res.onSuccess { translatedSrt = it }
                            .onFailure { errorText = it.message ?: "Batch translation failed." }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isRunning) "Translating..." else "Translate All Cues")
            }

            if (translatedSrt.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = translatedSrt.lines().take(12).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val base = pickedName.substringBeforeLast('.').ifBlank { "subtitles" }
                            saveFileLauncher.launch("${base}_${targetLang}.srt")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save .srt")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val outUri = withContext(Dispatchers.IO) {
                                    val dir = File(context.cacheDir, "translated_subs").apply { mkdirs() }
                                    val base = pickedName.substringBeforeLast('.').ifBlank { "subtitles" }
                                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    val file = File(dir, "${base}_${targetLang}_${System.currentTimeMillis()}.srt")
                                    file.writeText(translatedSrt, Charsets.UTF_8)
                                    runCatching {
                                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                    }.getOrElse { Uri.fromFile(file) }
                                }
                                onDismiss()
                                onAttachTranslatedSrt(outUri)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Attach & Play")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleVocabFlashcardsSheet(
    onDismiss: () -> Unit
) {
    val cards by AppSettings.savedVocabCards.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var revealedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vocabulary Flashcards (${cards.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap any card to reveal its meaning",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (cards.isNotEmpty()) {
                    TextButton(onClick = { AppSettings.clearVocabCards() }) { Text("Clear") }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }

            if (cards.isEmpty()) {
                Text(
                    "No saved flashcards yet. Tap any word during subtitle playback and hit 'Save Card' to build your deck!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(cards, key = { "${it.language}:${it.word.lowercase()}" }) { card ->
                        val cardKey = "${card.language}:${card.word.lowercase()}"
                        val isRevealed = cardKey in revealedKeys
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    revealedKeys = if (isRevealed) revealedKeys - cardKey else revealedKeys + cardKey
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(card.word, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text(
                                            card.language.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = if (isRevealed) card.translation else "Tap to reveal translation",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isRevealed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isRevealed && card.contextSentence.isNotBlank()) {
                                        Text(
                                            text = "\"${card.contextSentence}\"",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { AppSettings.removeVocabCard(card.word, card.language) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Card")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
