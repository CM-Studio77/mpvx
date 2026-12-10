package com.cmstudio.player.engine

import java.util.Locale

/**
 * Curated HDR-Toys GLSL shader pipeline presets for MPVX (MIT-licensed shaders).
 * Paths map relative to mpv's `~~/shaders/` config directory.
 */
enum class HdrToysProfile(
    val id: String,
    val label: String,
    val targetPrim: String,
    val targetTrc: String,
    val shaderPaths: List<String>,
    val shaderOptions: List<Pair<String, String>> = emptyList()
) {
    OFF(
        id = "OFF",
        label = "Off",
        targetPrim = "",
        targetTrc = "",
        shaderPaths = emptyList()
    ),
    BT_2100_PQ(
        id = "BT_2100_PQ",
        label = "BT.2100 PQ",
        targetPrim = "bt.2020",
        targetTrc = "pq",
        shaderPaths = listOf(
            "hdr-toys/utils/clip_both.glsl",
            "hdr-toys/transfer-function/pq_inv.glsl",
            "hdr-toys/tone-mapping/astra.glsl",
            "hdr-toys/gamut-mapping/bottosson.glsl",
            "hdr-toys/transfer-function/bt1886.glsl"
        ),
        shaderOptions = listOf("auto_exposure_limit_positive" to "1.02")
    ),
    BT_2100_HLG(
        id = "BT_2100_HLG",
        label = "BT.2100 HLG",
        targetPrim = "bt.2020",
        targetTrc = "hlg",
        shaderPaths = listOf(
            "hdr-toys/utils/clip_both.glsl",
            "hdr-toys/transfer-function/hlg_inv.glsl",
            "hdr-toys/tone-mapping/astra.glsl",
            "hdr-toys/gamut-mapping/bottosson.glsl",
            "hdr-toys/transfer-function/bt1886.glsl"
        )
    ),
    BT_2020(
        id = "BT_2020",
        label = "BT.2020",
        targetPrim = "bt.2020",
        targetTrc = "bt.1886",
        shaderPaths = listOf(
            "hdr-toys/transfer-function/bt1886_inv.glsl",
            "hdr-toys/gamut-mapping/bottosson.glsl",
            "hdr-toys/transfer-function/bt1886.glsl"
        )
    ),
    LINEAR(
        id = "LINEAR",
        label = "Linear",
        targetPrim = "bt.2020",
        targetTrc = "linear",
        shaderPaths = listOf(
            "hdr-toys/utils/clip_black.glsl",
            "hdr-toys/utils/clip_alpha.glsl",
            "hdr-toys/tone-mapping/astra.glsl",
            "hdr-toys/gamut-mapping/bottosson.glsl",
            "hdr-toys/transfer-function/bt1886.glsl"
        ),
        shaderOptions = listOf(
            "spatial_stable_iterations" to "0",
            "temporal_stable_window" to "0",
            "enable_metering" to "1"
        )
    );

    val shaderOptionsValue: String
        get() = shaderOptions.joinToString(",") { (k, v) -> "$k=$v" }

    companion object {
        fun fromId(raw: String?): HdrToysProfile {
            val norm = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.id == norm } ?: OFF
        }
    }
}
