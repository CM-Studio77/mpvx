package com.cmstudio.player.subtitle

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontStyle
import android.os.Build
import android.text.SpannableString
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.DisplayMetrics
import androidx.annotation.ColorInt
import androidx.media3.common.text.Cue
import java.util.ArrayList

class CueModifier(context: Context) {

    enum class EdgeStyle { DEFAULT, NONE, OUTLINE, OUTLINE_SHADOW, DROP_SHADOW, RAISED, DEPRESSED }
    enum class FontWeightStyle { REGULAR, MEDIUM, BOLD }

    private val shadowRadiusPx: Float
    private var shadowColor: Int = 0

    var subtitleTypeface: FontWeightStyle = FontWeightStyle.REGULAR
        private set

    private var italicTypeface: Typeface? = null

    var subtitleEdgeType: EdgeStyle = EdgeStyle.DEFAULT

    // bottom padding ignores positioned cues, so bottom cues get an explicit line
    private var bottomFraction = 0.08f
    private var pictureTop = 0f
    private var pictureBottom = 1f

    // extra room under the subtitles, as a share of the picture
    private var lift = 0f

    init {
        val displayMetrics: DisplayMetrics = context.resources.displayMetrics
        shadowRadiusPx = Math.round((1f * displayMetrics.densityDpi) / DisplayMetrics.DENSITY_DEFAULT).toFloat()
    }

    // same units and direction as the value given to mpv
    fun setVerticalPosition(position: Int) {
        bottomFraction = Math.max(0f, Math.min(0.9f, 0.08f + position * 0.01f))
    }

    fun setLift(fraction: Float) {
        lift = Math.max(0f, Math.min(0.5f, fraction))
    }

    // fractions of the subtitle view's height
    fun setPictureArea(top: Float, bottom: Float) {
        pictureTop = Math.max(0f, Math.min(1f, top))
        pictureBottom = Math.max(pictureTop, Math.min(1f, bottom))
    }

    @SuppressLint("InlinedApi")
    fun setSubtitleTypeface(subtitleTypeface: FontWeightStyle, typeface: Typeface?) {
        this.subtitleTypeface = subtitleTypeface
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && typeface != null) {
            this.italicTypeface = Typeface.create(typeface, FontStyle.FONT_WEIGHT_MEDIUM, true)
        } else {
            this.italicTypeface = null
        }
    }

    fun setShadowColor(@ColorInt shadowColor: Int) {
        this.shadowColor = shadowColor
    }

    @ColorInt
    fun getShadowColor(): Int {
        return shadowColor
    }

    fun modifyCues(cues: List<Cue>): List<Cue> {
        val modifiedCues = ArrayList<Cue>(cues.size)
        for (i in cues.indices) {
            modifiedCues.add(modifyCue(cues[i]))
        }
        return modifiedCues
    }

    private fun modifyCue(cue: Cue): Cue {
        val spannableString: SpannableString = when (val text = cue.text) {
            null -> return cue
            else -> SpannableString(text)
        }

        addTextPaintModifier(spannableString)
        modifyItalicTypeface(spannableString)
        addShadow(spannableString)

        val builder = cue.buildUpon().setText(spannableString)
        placeAtBottom(cue, builder)
        return builder.build()
    }

    private fun placeAtBottom(cue: Cue, builder: Cue.Builder) {
        val height = pictureBottom - pictureTop
        if (height <= 0f) {
            return
        }

        if (isSign(cue)) {
            return
        }

        val line = pictureBottom - Math.min(0.9f, bottomFraction + lift) * height
        builder.setLine(
            Math.max(pictureTop, Math.min(pictureBottom, line)),
            Cue.LINE_TYPE_FRACTION
        ).setLineAnchor(Cue.ANCHOR_TYPE_END)

        if (cue.position == Cue.DIMEN_UNSET) {
            builder.setPosition(0.5f).setPositionAnchor(Cue.ANCHOR_TYPE_MIDDLE)
        }
    }

    private fun addTextPaintModifier(spannableString: SpannableString): Boolean {
        if (spannableString.getSpans(0, spannableString.length, TextPaintModifierSpan::class.java).isNotEmpty()) {
            return false
        }
        spannableString.setSpan(TextPaintModifierSpan(), 0, spannableString.length, 0)
        return true
    }

    private fun modifyItalicTypeface(spannableString: SpannableString): Boolean {
        var modified = false
        if (subtitleTypeface == FontWeightStyle.MEDIUM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val styleSpans = spannableString.getSpans(0, spannableString.length, StyleSpan::class.java)
            val currentItalicTypeface = italicTypeface
            if (currentItalicTypeface != null) {
                for (span in styleSpans) {
                    if (span.style == Typeface.ITALIC) {
                        val start = spannableString.getSpanStart(span)
                        val end = spannableString.getSpanEnd(span)
                        val flags = spannableString.getSpanFlags(span)
                        spannableString.removeSpan(span)
                        val newSpan = TypefaceSpan(currentItalicTypeface)
                        spannableString.setSpan(newSpan, start, end, flags)
                        modified = true
                    }
                }
            }
        }
        return modified
    }

    private fun addShadow(spannableString: SpannableString): Boolean {
        if (subtitleEdgeType == EdgeStyle.OUTLINE_SHADOW) {
            if (spannableString.getSpans(0, spannableString.length, ShadowSpan::class.java).isNotEmpty()) {
                return false
            }
            val span = ShadowSpan(shadowRadiusPx, shadowRadiusPx).also { it.setShadowColor(shadowColor) }
            spannableString.setSpan(span, 0, spannableString.length, 0)
            return true
        }
        return false
    }

    companion object {
        // a cue in the top half is a sign; negative lines count up from the bottom
        @JvmStatic
        fun isSign(cue: Cue): Boolean {
            if (cue.line == Cue.DIMEN_UNSET) {
                return false
            }
            if (cue.lineType == Cue.LINE_TYPE_FRACTION) {
                return cue.line < 0.5f
            }
            return cue.line >= 0
        }
    }
}
