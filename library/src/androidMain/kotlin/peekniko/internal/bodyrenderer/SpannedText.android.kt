package peekniko.internal.bodyrenderer

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.TextView

internal val SpannedText.platformText: Spanned
    get() = (this as StyledText).toSpannable()

/**
 * This text with Android spans. Adding a span makes Android check every span already there, so this takes
 * quadratic time: keep it to texts small enough to display whole, such as a page of a [PagedBodyFile].
 */
internal fun StyledText.toSpannable(): SpannableStringBuilder {
    val spannable = SpannableStringBuilder(text)
    for (run in 0 until runs.size) {
        val start = runs.start(run)
        val end = runs.end(run)
        if (runs.hasColor(run)) {
            spannable.setSpan(ForegroundColorSpan(runs.color(run)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (runs.isBold(run)) {
            spannable.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
    return spannable
}

internal fun TextView.setSpannedText(text: SpannedText?) {
    this.text = (text ?: spannedText()).platformText
}
