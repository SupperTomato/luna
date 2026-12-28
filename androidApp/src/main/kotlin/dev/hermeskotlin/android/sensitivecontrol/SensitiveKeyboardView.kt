package dev.hermeskotlin.android.sensitivecontrol

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import dev.hermeskotlin.android.R
import dev.hermeskotlin.android.dp
import dev.hermeskotlin.android.font
import dev.hermeskotlin.android.quiet
import dev.hermeskotlin.ui.sensitivecontrol.SENSITIVE_TRANSFORM_ORDER
import dev.hermeskotlin.ui.sensitivecontrol.SensitiveTransform
import dev.hermeskotlin.designsystem.R as Pictures

/** What the keyboard's bar does when tapped; the service acts on them. */
internal interface SensitiveKeyboardActions {
    fun nextKeyboard()
    fun pickKeyboard()
    fun mic()
    fun space()
    fun delete()
    fun deleteWord()
    fun enter()
    fun transform(transform: SensitiveTransform)
    fun sayInstruction()
}

/**
 * The Hermes keyboard's view (R3-20-1): a status line (what this field allows, where dictation's audio goes, what's
 * happening), a panel for questions and results, the transforms (each a paid Hermes turn, as their row says), and a
 * row of keys: next keyboard, the mic, space, delete and enter. Plain views, in the phone's light or dark theme: soft keys
 * on black or on paper, of which one is lit, Enter, or while a panel asks something, its answer.
 */
@SuppressLint("ViewConstructor")
internal class SensitiveKeyboardView(base: Context, private val actions: SensitiveKeyboardActions) : LinearLayout(themed(base)) {
    private val status = context.quiet("", sp = 13f).apply {
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(12), dp(6), dp(12), dp(4))
    }
    private val panelText = context.quiet("").apply {
        setTextColor(ContextCompat.getColor(context, R.color.widget_text))
        setPadding(dp(12), dp(4), dp(12), dp(8))
        setTextIsSelectable(false)
    }
    private val panelScroll = ScrollView(context).apply { addView(panelText) }
    private val panelButtons = LinearLayout(context).apply { orientation = HORIZONTAL }
    private val panel = LinearLayout(context).apply {
        orientation = VERTICAL
        visibility = GONE
        addView(panelScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(panelButtons)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    private val transforms = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val transformsRow = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(transforms)
    }
    private val mic: Button
    private val enter: ImageButton

    init {
        orientation = VERTICAL
        setBackgroundColor(ContextCompat.getColor(context, R.color.widget_surface))
        setPadding(dp(5), dp(2), dp(5), dp(6))
        addView(status, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        // The transforms: each sends the field's text to Hermes, so the row starts by saying it's a paid turn.
        transforms.addView(context.quiet(context.getString(R.string.sc_ime_paid), sp = 13f).apply { setPadding(dp(12), 0, dp(6), 0) })
        for (t in SENSITIVE_TRANSFORM_ORDER) transforms.addView(chip(label(t), lit = false) { actions.transform(t) })
        transforms.addView(chip(context.getString(R.string.sc_ime_say), lit = false) { actions.sayInstruction() })
        addView(transformsRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        val keys = LinearLayout(context).apply { orientation = HORIZONTAL }
        // Switching to the next keyboard is always one tap; a long press lists them all.
        keys.addView(key(R.drawable.ic_key_next, context.getString(R.string.sc_ime_next), 1f, actions::nextKeyboard).apply {
            setOnLongClickListener { actions.pickKeyboard(); true }
        })
        mic = key(context.getString(R.string.sc_ime_mic), 2f, actions::mic)
        keys.addView(mic)
        keys.addView(key(context.getString(R.string.sc_ime_space), 3f, actions::space))
        keys.addView(key(R.drawable.ic_key_delete, context.getString(R.string.sc_ime_delete), 1f, actions::delete).apply {
            setOnLongClickListener { actions.deleteWord(); true }
        })
        enter = key(R.drawable.ic_key_enter, context.getString(R.string.sc_ime_enter), 1f, actions::enter)
        keys.addView(enter)
        light(enter, true)
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setStatus(said: String) {
        status.text = said
    }

    /** The mic: shown or not, and what it says (Dictate, Stop, …). */
    fun setMic(shown: Boolean, label: String) {
        mic.visibility = if (shown) VISIBLE else INVISIBLE
        mic.text = label
        mic.contentDescription = label
    }

    fun setTransforms(shown: Boolean) {
        transformsRow.visibility = if (shown) VISIBLE else GONE
    }

    /**
     * The panel with [said] and a button per [choices] (label to action); none: the panel goes. With [firstLit] the first is
     * what the panel is for: it has the light, and Enter gives it up until the panel is gone.
     */
    fun showPanel(said: String, choices: List<Pair<String, () -> Unit>>, firstLit: Boolean = false) {
        panelText.text = said
        panelScroll.layoutParams = panelScroll.layoutParams.apply { height = if (said.length > 160) dp(120) else ViewGroup.LayoutParams.WRAP_CONTENT }
        panelButtons.removeAllViews()
        choices.forEachIndexed { i, (label, act) -> panelButtons.addView(chip(label, lit = firstLit && i == 0, act)) }
        panel.visibility = VISIBLE
        light(enter, !firstLit)
    }

    fun hidePanel() {
        panel.visibility = GONE
        panelButtons.removeAllViews()
        panelText.text = ""
        light(enter, true)
    }

    private fun label(t: SensitiveTransform): String = context.getString(
        when (t) {
            SensitiveTransform.Rephrase -> R.string.sc_ime_rephrase
            SensitiveTransform.FixGrammar -> R.string.sc_ime_grammar
            SensitiveTransform.Shorter -> R.string.sc_ime_shorter
            SensitiveTransform.Formal -> R.string.sc_ime_formal
            SensitiveTransform.Friendly -> R.string.sc_ime_friendly
            SensitiveTransform.Bullets -> R.string.sc_ime_bullets
            SensitiveTransform.Summarize -> R.string.sc_ime_summarize
            SensitiveTransform.Translate -> R.string.sc_ime_translate
            SensitiveTransform.Replies -> R.string.sc_ime_replies
            SensitiveTransform.Spoken -> R.string.sc_ime_say
        },
    )

    /** A small key in a row that scrolls: a transform, or an answer to the panel. */
    private fun chip(label: String, lit: Boolean, onClick: () -> Unit): Button = worded(label, 14f, 40, onClick).apply {
        background = ground(lit)
        setTextColor(ink(lit))
        setPadding(dp(17), 0, dp(17), 0)
    }

    /** A key with a word on it, [weight] of the row wide. */
    private fun key(label: String, weight: Float, onClick: () -> Unit): Button = worded(label, 16f, 52, onClick).apply {
        contentDescription = label
        background = ground(lit = false)
        setTextColor(ink(lit = false))
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, weight)
    }

    /** A key with a glyph on it, called [spoken]. */
    private fun key(@DrawableRes glyph: Int, spoken: String, weight: Float, onClick: () -> Unit): ImageButton = ImageButton(context).apply {
        setImageResource(glyph)
        contentDescription = spoken
        light(this, false)
        layoutParams = LayoutParams(0, dp(52), weight)
        setOnClickListener { onClick() }
    }

    private fun light(key: ImageButton, lit: Boolean) {
        key.background = ground(lit)
        key.setPadding(0, 0, 0, 0)
        key.imageTintList = ColorStateList.valueOf(ink(lit))
    }

    private fun worded(label: String, sp: Float, height: Int, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        isAllCaps = false
        maxLines = 1
        typeface = context.font(Pictures.font.hanken_medium)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        minHeight = dp(height)
        minimumHeight = dp(height)
        minWidth = 0
        minimumWidth = 0
        stateListAnimator = null
        setOnClickListener { onClick() }
    }

    /** A key's pane, a little smaller than what answers to the finger, so two never touch. */
    private fun ground(lit: Boolean): Drawable =
        InsetDrawable(ContextCompat.getDrawable(context, if (lit) R.drawable.widget_key_lit else R.drawable.widget_key), dp(3))

    private fun ink(lit: Boolean): Int = ContextCompat.getColor(context, if (lit) R.color.widget_on_lit else R.color.widget_text)

    private companion object {
        fun themed(base: Context): Context {
            val night = (base.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return ContextThemeWrapper(base, if (night) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light)
        }
    }
}
