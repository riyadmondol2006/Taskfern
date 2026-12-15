package com.riyadmondol2006.taskfern.dock

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.riyadmondol2006.taskfern.R
import com.riyadmondol2006.taskfern.data.prefs.DockSide
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The dock handle: a slim tab at the screen edge. Tap it or pull it inwards to open the panel, drag it up or down to
 * move it. Drawn by hand because it stays in memory all day; a Compose hierarchy would be far heavier.
 */
@SuppressLint("ViewConstructor") // only ever created in code
class DockHandleView(
    context: Context,
    private val onOpen: () -> Unit,
    /** The window's new top, not yet limited to the screen; true once the finger is lifted. */
    private val onMoved: (top: Int, done: Boolean) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var side = DockSide.RIGHT

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    // A thin light outline keeps the tab visible on wallpapers of its own colour.
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = Color.argb(0x66, 0xFF, 0xFF, 0xFF)
    }
    private val lines = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2 * density
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    private val tab = RectF()

    private enum class Gesture { NONE, PRESSED, MOVING, OPENED }
    private var gesture = Gesture.NONE
    private var downX = 0f
    private var downY = 0f
    /**
     * What to take off the finger's screen position to get the window's top: where the finger holds the tab, plus the
     * status bar that window positions start below. Measured once per touch, as moves reach the screen a little late.
     */
    private var grip = 0f

    init {
        isClickable = true
        contentDescription = context.getString(R.string.dock_handle)
    }

    fun look(side: DockSide, color: Int) {
        this.side = side
        fill.color = Color.argb(0xE6, Color.red(color), Color.green(color), Color.blue(color))
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Pulling the tab inwards is ours; without this, gesture navigation would read it as Back.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
    }

    override fun onDraw(canvas: Canvas) {
        val thickness = TAB_WIDTH_DP * density
        val inset = (height - TAB_HEIGHT_DP * density) / 2
        val radius = 9 * density
        // The outer half of the rounded rectangle lies beyond the edge, which leaves only the inner corners round.
        if (side == DockSide.RIGHT) tab.set(width - thickness, inset, width + radius * 2, height - inset)
        else tab.set(-radius * 2, inset, thickness, height - inset)
        canvas.drawRoundRect(tab, radius, radius, fill)
        canvas.drawRoundRect(tab, radius, radius, outline)
        val centre = if (side == DockSide.RIGHT) width - thickness / 2 else thickness / 2
        val half = 3 * density
        for (i in -1..1) {
            val y = height / 2f + i * 5 * density
            canvas.drawLine(centre - half, y, centre + half, y, lines)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gesture = Gesture.PRESSED
                downX = event.rawX
                downY = event.rawY
                val onScreen = IntArray(2).also(::getLocationOnScreen)
                grip = event.y + onScreen[1] - (layoutParams as WindowManager.LayoutParams).y
            }
            MotionEvent.ACTION_MOVE -> {
                val inwards = if (side == DockSide.RIGHT) downX - event.rawX else event.rawX - downX
                val vertical = abs(event.rawY - downY)
                if (gesture == Gesture.PRESSED && inwards > slop && inwards > vertical) {
                    gesture = Gesture.OPENED
                    open()
                } else if (gesture == Gesture.PRESSED && vertical > slop) {
                    gesture = Gesture.MOVING
                }
                if (gesture == Gesture.MOVING) onMoved(topFor(event), false)
            }
            MotionEvent.ACTION_UP -> {
                if (gesture == Gesture.MOVING) onMoved(topFor(event), true)
                else if (gesture == Gesture.PRESSED) performClick()
                gesture = Gesture.NONE
            }
            MotionEvent.ACTION_CANCEL -> {
                if (gesture == Gesture.MOVING) onMoved(topFor(event), true)
                gesture = Gesture.NONE
            }
        }
        return true
    }

    private fun topFor(event: MotionEvent): Int = (event.rawY - grip).roundToInt()

    override fun performClick(): Boolean {
        super.performClick()
        open()
        return true
    }

    private fun open() {
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        onOpen()
    }

    companion object {
        private const val TAB_WIDTH_DP = 16
        private const val TAB_HEIGHT_DP = 72

        /** The window is a little larger than the tab: easier to hit, still out of the way of what is below. */
        fun widthPx(context: Context): Int = (28 * context.resources.displayMetrics.density).roundToInt()
        fun heightPx(context: Context): Int = (96 * context.resources.displayMetrics.density).roundToInt()
    }
}
