package peekniko.ui.details

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

internal class SourceTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.textViewStyle,
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private var ignoreScrollRequests = false

    // A selectable TextView scrolls its cursor back into view after every text change, which would yank the
    // viewport (and stop a fling) each time a chunk is appended. Ignore that until the appended text is drawn.
    fun appendChunk(text: CharSequence) {
        ignoreScrollRequests = true
        append(text)
    }

    override fun onPreDraw(): Boolean = super.onPreDraw().also { ignoreScrollRequests = false }

    override fun requestRectangleOnScreen(rectangle: Rect, immediate: Boolean): Boolean =
        !ignoreScrollRequests && super.requestRectangleOnScreen(rectangle, immediate)
}
