package com.cmstudio.player.ui.player

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CustomPlayerButton(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val commandText: String,
    val enabled: Boolean = true
)

/**
 * Serialization, safety validation, and starter templates for user-defined quick player buttons.
 */
object CustomPlayerButtonCatalog {
    private val blockedCommandPrefixes = setOf("run", "subprocess", "os.execute", "io.popen", "quit")

    val starterPresets: List<CustomPlayerButton> = listOf(
        CustomPlayerButton(
            id = "preset_deband_toggle",
            title = "Toggle Deband",
            commandText = "cycle deband"
        ),
        CustomPlayerButton(
            id = "preset_sub_next",
            title = "Next Subtitle",
            commandText = "cycle sub"
        ),
        CustomPlayerButton(
            id = "preset_audio_next",
            title = "Next Audio",
            commandText = "cycle audio"
        ),
        CustomPlayerButton(
            id = "preset_frame_step",
            title = "Step +1 Frame",
            commandText = "frame-step"
        )
    )

    fun parseCommandArgs(commandLine: String): List<String>? {
        val clean = commandLine.trim()
        if (clean.isEmpty() || clean.startsWith("#") || clean.startsWith("--")) return null
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val cmdHead = tokens.first().lowercase()
        if (cmdHead in blockedCommandPrefixes) return null
        return tokens
    }

    fun deserialize(rawJson: String?): List<CustomPlayerButton> {
        val clean = rawJson?.trim().orEmpty()
        if (clean.isEmpty()) return emptyList()
        return runCatching {
            val arr = JSONArray(clean)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    val commandText = obj.optString("commandText", "").trim()
                    if (title.isEmpty() || commandText.isEmpty()) continue
                    add(
                        CustomPlayerButton(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            title = title,
                            commandText = commandText,
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(buttons: List<CustomPlayerButton>): String {
        val arr = JSONArray()
        buttons.forEach { btn ->
            arr.put(
                JSONObject().apply {
                    put("id", btn.id)
                    put("title", btn.title.trim())
                    put("commandText", btn.commandText.trim())
                    put("enabled", btn.enabled)
                }
            )
        }
        return arr.toString()
    }
}
