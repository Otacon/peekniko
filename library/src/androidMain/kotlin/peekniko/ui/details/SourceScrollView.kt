package peekniko.ui.details

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.OverScroller
import android.widget.ScrollView

internal class SourceScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.scrollViewStyle,
) : ScrollView(context, attrs, defStyleAttr) {

    private val flingScroller = OverScroller(context)

    // The stock fling is bounded by the text loaded when it starts, then overshoots that end and springs back.
    // This one carries on into text appended meanwhile and stops at the end without bouncing.
    override fun fling(velocityY: Int) {
        if (childCount == 0) return
        flingScroller.fling(scrollX, scrollY, 0, velocityY, 0, 0, 0, Int.MAX_VALUE)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (!flingScroller.computeScrollOffset()) {
            super.computeScroll()
            return
        }
        val target = flingScroller.currY.coerceIn(0, scrollRange())
        if (target != scrollY) scrollTo(scrollX, target)
        if (target == flingScroller.currY) postInvalidateOnAnimation() else stopFling()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) stopFling()
        return super.dispatchTouchEvent(event)
    }

    fun stopFling() {
        flingScroller.forceFinished(true)
    }

    private fun scrollRange(): Int {
        val child = getChildAt(0) ?: return 0
        return (child.height - (height - paddingTop - paddingBottom)).coerceAtLeast(0)
    }
}
