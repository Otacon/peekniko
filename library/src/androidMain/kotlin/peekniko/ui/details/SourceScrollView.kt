package peekniko.ui.details

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.widget.OverScroller
import android.widget.ScrollView

internal class SourceScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : ScrollView(context, attrs, defStyleAttr) {

    private val flingScroller = OverScroller(context)

    override fun requestChildRectangleOnScreen(child: View, rectangle: Rect, immediate: Boolean): Boolean = false

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int = 0

    private fun scrollRange(): Int {
        val child = getChildAt(0) ?: return 0
        return (child.height - (height - paddingTop - paddingBottom)).coerceAtLeast(0)
    }

    override fun fling(velocityY: Int) {
        if (childCount == 0) return
        flingScroller.fling(scrollX, scrollY, 0, velocityY, 0, 0, 0, scrollRange(), 0, 0)
        postInvalidateOnAnimation()
    }

    override fun computeScroll() {
        if (!flingScroller.computeScrollOffset()) return
        val target = flingScroller.currY.coerceIn(0, scrollRange())
        if (target != scrollY) {
            super.scrollTo(scrollX, target)
        }
        if (target != flingScroller.currY) {
            flingScroller.abortAnimation()
        } else {
            postInvalidateOnAnimation()
        }
    }
}
