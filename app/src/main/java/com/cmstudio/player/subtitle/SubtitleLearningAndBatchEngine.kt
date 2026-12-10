package com.cmstudio.player.subtitle

import com.cmstudio.player.subtitle.OnlineSubtitleClient.SubtitleTranslationOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SrtCueItem(
    val index: Int,
    val timingLine: String,
    val text: String
)

data class SubtitleBatchProgress(
    val completedCues: Int,
    val totalCues: Int,
    val phase: String
)

/**
 * Subtitle learning helpers (word lookup tokens) and offline `.srt`/`.vtt` batch translation engine.
 */
object SubtitleLearningAndBatchEngine {

    private val TRIM_PUNCTUATION = charArrayOf(
        '"', '\'', '(', ')', '[', ']', '{', '}', ',', '.', '!', '?', ':', ';', '-', '\u2014', '\u2013', '<', '>'
    )
    private const val BATCH_SIZE = 6
    private const val BATCH_DELIMITER = "\n@@MPVX_CUE_SEP@@\n"

    fun cleanLookupWord(token: String): String {
        var t = token.trim()
        while (t.isNotEmpty() && t.first() in TRIM_PUNCTUATION) t = t.drop(1)
        while (t.isNotEmpty() && t.last() in TRIM_PUNCTUATION) t = t.dropLast(1)
        return t.trim()
    }

    fun extractTappableWords(rawCue: String): List<String> {
        val clean = OnlineSubtitleClient.sanitizeSubtitleCue(rawCue)
        if (clean.isEmpty()) return emptyList()
        return clean
            .split(Regex("\\s+"))
            .map(::cleanLookupWord)
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun parseSrtOrVttCues(rawContent: String): List<SrtCueItem> {
        val normalized = rawContent.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (normalized.isBlank()) return emptyList()

        val blocks = normalized.split(Regex("\\n{2,}"))
        val cues = ArrayList<SrtCueItem>(blocks.size)
        var autoIdx = 1
        for (block in blocks) {
            val lines = block.trim().lines().filter { it.isNotEmpty() }
            if (lines.isEmpty()) continue
            val first = lines.first().trim()
            if (first.startsWith("WEBVTT", ignoreCase = true) ||
                first.startsWith("NOTE", ignoreCase = true) ||
                first.startsWith("STYLE", ignoreCase = true)
            ) {
                continue
            }
            val timingPos = lines.indexOfFirst { "-->" in it }
            if (timingPos < 0) continue

            val explicitIdx = if (timingPos > 0) lines[timingPos - 1].trim().toIntOrNull() else null
            val timingLine = normalizeTimingToSrt(lines[timingPos].trim())
            val bodyLines = lines.drop(timingPos + 1)
            val body = bodyLines.joinToString("\n").trim()
            if (body.isEmpty()) continue

            cues += SrtCueItem(
                index = explicitIdx ?: autoIdx,
                timingLine = timingLine,
                text = body
            )
            autoIdx++
        }
        return cues
    }

    fun formatAsSrt(cues: List<SrtCueItem>): String = buildString {
        cues.forEachIndexed { idx, cue ->
            if (idx > 0) append('\n')
            append(idx + 1).append('\n')
            append(cue.timingLine).append('\n')
            append(cue.text.trim()).append('\n')
        }
    }

    suspend fun lookupWordMeaning(
        rawWord: String,
        targetLang: String,
        contextLine: String = "",
        aiApiKey: String = "",
        aiEndpoint: String = "",
        aiModel: String = ""
    ): SubtitleTranslationOutcome {
        val clean = cleanLookupWord(rawWord)
        if (clean.isEmpty()) return SubtitleTranslationOutcome("", succeeded = true, provider = "empty")
        val promptInput = if (contextLine.isNotBlank() && aiApiKey.isNotBlank()) {
            "$clean (context: ${OnlineSubtitleClient.sanitizeSubtitleCue(contextLine).take(120)})"
        } else {
            clean
        }
        val outcome = OnlineSubtitleClient.translateCueSmart(
            text = clean,
            targetLang = targetLang,
            aiApiKey = aiApiKey,
            aiEndpoint = aiEndpoint,
            aiModel = aiModel
        )
        if (outcome.succeeded && !outcome.text.equals(clean, ignoreCase = true)) {
            return outcome
        }
        return if (promptInput != clean) {
            OnlineSubtitleClient.translateCueSmart(
                text = promptInput,
                targetLang = targetLang,
                aiApiKey = aiApiKey,
                aiEndpoint = aiEndpoint,
                aiModel = aiModel
            )
        } else {
            outcome
        }
    }

    suspend fun batchTranslateSubtitleText(
        rawContent: String,
        targetLang: String,
        aiApiKey: String = "",
        aiEndpoint: String = "",
        aiModel: String = "",
        onProgress: (SubtitleBatchProgress) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cues = parseSrtOrVttCues(rawContent)
            if (cues.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("No valid SRT or VTT subtitle cues found."))
            }
            val total = cues.size
            val translatedCues = ArrayList<SrtCueItem>(total)
            val chunks = cues.chunked(BATCH_SIZE)
            var done = 0

            for (chunk in chunks) {
                onProgress(
                    SubtitleBatchProgress(
                        completedCues = done,
                        totalCues = total,
                        phase = "Translating cues ${done + 1}-${(done + chunk.size).coerceAtMost(total)} of $total..."
                    )
                )
                val sanitizedChunk = chunk.map { OnlineSubtitleClient.sanitizeSubtitleCue(it.text) }
                val canBatch = chunk.size > 1 && sanitizedChunk.all { it.isNotEmpty() && "@@MPVX_CUE_SEP@@" !in it }
                val batchAttempt = if (canBatch) {
                    val joined = sanitizedChunk.joinToString(BATCH_DELIMITER)
                    val out = OnlineSubtitleClient.translateCueSmart(
                        text = joined,
                        targetLang = targetLang,
                        aiApiKey = aiApiKey,
                        aiEndpoint = aiEndpoint,
                        aiModel = aiModel
                    )
                    if (out.succeeded) {
                        val split = out.text.split(Regex("\\s*@@MPVX_CUE_SEP@@\\s*"))
                        if (split.size == chunk.size) split else null
                    } else null
                } else null

                if (batchAttempt != null) {
                    chunk.forEachIndexed { i, orig ->
                        val tx = batchAttempt[i].trim().ifEmpty { sanitizedChunk[i].ifEmpty { orig.text } }
                        translatedCues += orig.copy(text = tx)
                    }
                    done += chunk.size
                } else {
                    for (i in chunk.indices) {
                        val orig = chunk[i]
                        val cleanCue = sanitizedChunk[i]
                        val tx = if (cleanCue.isEmpty()) {
                            orig.text
                        } else {
                            OnlineSubtitleClient.translateCueSmart(
                                text = cleanCue,
                                targetLang = targetLang,
                                aiApiKey = aiApiKey,
                                aiEndpoint = aiEndpoint,
                                aiModel = aiModel
                            ).text.ifBlank { cleanCue }
                        }
                        translatedCues += orig.copy(text = tx)
                        done++
                    }
                }
            }
            onProgress(SubtitleBatchProgress(total, total, "Completed $total cues"))
            Result.success(formatAsSrt(translatedCues))
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun normalizeTimingToSrt(rawTiming: String): String {
        val parts = rawTiming.split("-->", limit = 2)
        if (parts.size != 2) return rawTiming
        val start = fixVttTimestamp(parts[0].trim())
        val endPart = parts[1].trim().substringBefore(' ').trim()
        val end = fixVttTimestamp(endPart)
        return "$start --> $end"
    }

    private fun fixVttTimestamp(ts: String): String {
        val commaFixed = ts.replace('.', ',')
        val colonCount = commaFixed.count { it == ':' }
        return if (colonCount == 1) "00:$commaFixed" else commaFixed
    }
}
