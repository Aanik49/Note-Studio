package com.notestudio.app.ui.editor

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import com.notestudio.app.domain.TextEdit
import com.notestudio.app.domain.TextSpan
import com.notestudio.app.domain.continueList
import com.notestudio.app.domain.toggleList
import com.notestudio.app.domain.toggleSpan

// Own subclasses, so the keyboard's and spell checker's spans are never saved as formatting.
private class NoteBold : StyleSpan(Typeface.BOLD)
private class NoteItalic : StyleSpan(Typeface.ITALIC)
private class NoteUnderline : UnderlineSpan()
private class NoteStrike : StrikethroughSpan()
private class NoteColorSpan(color: Int) : ForegroundColorSpan(color)
private class NoteSize(val percent: Int) : RelativeSizeSpan(percent / 100f)

/**
 * A platform EditText, because it keeps spans in place while text is edited; Compose text fields do not.
 */
class RichEditText(context: Context) : EditText(context) {
    /** Called after the user changes text or formatting. */
    var onEdited: (text: String, spans: List<TextSpan>) -> Unit = { _, _ -> }

    private var applying = false

    init {
        background = null
        gravity = Gravity.TOP or Gravity.START
        hint = "Start writing…"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        // The view model owns the text; restored view state would overwrite it.
        isSaveEnabled = false
        addTextChangedListener(object : TextWatcher {
            private var newline = -1

            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                // Keyboards may resend the word being composed, so look only for one more newline.
                val added = s.subSequence(start, start + count)
                newline = if (count == before + 1 && added.lastOrNull() == '\n') start + count - 1 else -1
            }

            override fun afterTextChanged(s: Editable) {
                if (applying) return
                val at = newline
                newline = -1
                if (at >= 0) continueList(s.toString(), at)?.let { apply(listOf(it)) }
                publish()
            }
        })
    }

    fun show(content: String, spans: List<TextSpan>) {
        applying = true
        setText(SpannableStringBuilder(content))
        applySpans(spans)
        applying = false
    }

    /** Toggles a style on the selection, or on the word around the cursor. False if there is neither. */
    fun toggle(style: TextSpan.Style, value: Int = 0): Boolean {
        val (start, end) = target() ?: return false
        applySpans(toggleSpan(readSpans(), style, start, end, value))
        publish()
        return true
    }

    fun toggleList(numbered: Boolean) {
        val from = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val to = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        apply(toggleList(text.toString(), from, to, numbered))
        publish()
    }

    private fun publish() = onEdited(text.toString(), readSpans())

    private fun apply(edits: List<TextEdit>) {
        applying = true
        edits.forEach {
            text.replace(it.start, it.start + it.length, it.text)
            // A marker inserted at the cursor should leave the cursor after it.
            if (it.text.isNotEmpty() && selectionStart == it.start) setSelection(it.start + it.text.length)
        }
        applying = false
    }

    private fun target(): Pair<Int, Int>? {
        var start = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        var end = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        if (start == end) {
            while (start > 0 && !text[start - 1].isWhitespace()) start--
            while (end < text.length && !text[end].isWhitespace()) end++
        }
        return if (start < end) start to end else null
    }

    private fun noteSpans(): List<Any> = text.getSpans(0, text.length, Any::class.java).filter {
        it is NoteBold || it is NoteItalic || it is NoteUnderline || it is NoteStrike ||
            it is NoteColorSpan || it is NoteSize
    }

    private fun readSpans(): List<TextSpan> = noteSpans().mapNotNull { span ->
        val start = text.getSpanStart(span)
        val end = text.getSpanEnd(span)
        if (start >= end) return@mapNotNull null
        when (span) {
            is NoteBold -> TextSpan(TextSpan.Style.BOLD, start, end)
            is NoteItalic -> TextSpan(TextSpan.Style.ITALIC, start, end)
            is NoteUnderline -> TextSpan(TextSpan.Style.UNDERLINE, start, end)
            is NoteStrike -> TextSpan(TextSpan.Style.STRIKE, start, end)
            is NoteColorSpan -> TextSpan(TextSpan.Style.COLOR, start, end, span.foregroundColor)
            is NoteSize -> TextSpan(TextSpan.Style.SIZE, start, end, span.percent)
            else -> null
        }
    }.sortedWith(compareBy({ it.start }, { it.style }))

    private fun applySpans(spans: List<TextSpan>) {
        noteSpans().forEach(text::removeSpan)
        spans.filter { it.end <= text.length }.forEach {
            val span: Any = when (it.style) {
                TextSpan.Style.BOLD -> NoteBold()
                TextSpan.Style.ITALIC -> NoteItalic()
                TextSpan.Style.UNDERLINE -> NoteUnderline()
                TextSpan.Style.STRIKE -> NoteStrike()
                TextSpan.Style.COLOR -> NoteColorSpan(it.value)
                TextSpan.Style.SIZE -> NoteSize(it.value)
            }
            // Text typed right after a styled run keeps the style.
            text.setSpan(span, it.start, it.end, Spanned.SPAN_EXCLUSIVE_INCLUSIVE)
        }
    }

    /** [sizePx] comes from the app, so its text size setting applies here too. */
    fun look(textColor: Int, hintColor: Int, sizePx: Float, font: Typeface) {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
        if (typeface != font) typeface = font
        setTextColor(textColor)
        setHintTextColor(hintColor)
        highlightColor = Color.argb(80, 138, 92, 246)
    }
}
