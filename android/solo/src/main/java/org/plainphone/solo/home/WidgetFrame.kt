// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.home

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.SizeF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.FrameLayout
import android.widget.StackView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.hypot
import org.plainphone.solo.R
import org.plainphone.solo.ui.Link

/** Keeps whatever goes wrong in a widget inside its own frame, and notices a long press on it. */
@SuppressLint("ViewConstructor")
class WidgetFrame(context: Context, private val broken: () -> Unit, private val hold: () -> Unit) : FrameLayout(context) {
    private val main = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var failed = false
    private var held = false
    private var downX = 0f
    private var downY = 0f
    private val press = Runnable {
        held = true
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        safely { super.dispatchTouchEvent(cancel) }
        cancel.recycle()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        hold()
    }

    fun show(create: (broken: () -> Unit) -> View) = safely {
        addView(create(::fail), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun fail() {
        if (failed) return
        failed = true
        // The frame may be in the middle of a layout or a drawing.
        main.post(broken)
    }

    private inline fun safely(block: () -> Unit) {
        if (failed) return
        try {
            block()
        } catch (e: Throwable) {
            Log.w("Solo", "A widget failed", e)
            fail()
        }
    }

    override fun onMeasure(width: Int, height: Int) {
        safely { super.onMeasure(width, height) }
        if (failed) setMeasuredDimension(getDefaultSize(0, width), getDefaultSize(0, height))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) =
        safely { super.onLayout(changed, left, top, right, bottom) }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        main.post { safely { tellSize(width, height) } }
    }

    private fun tellSize(width: Int, height: Int) {
        val view = getChildAt(0) as? AppWidgetHostView ?: return
        val density = resources.displayMetrics.density
        val wide = width / density
        val high = height / density
        if (Build.VERSION.SDK_INT >= 31) view.updateAppWidgetSize(Bundle(), listOf(SizeF(wide, high)))
        else @Suppress("DEPRECATION") view.updateAppWidgetSize(null, wide.toInt(), high.toInt(), wide.toInt(), high.toInt())
    }

    // Also draw from here when only the widget changed, so that a failing one is caught below.
    override fun onDescendantInvalidated(child: View, target: View) {
        super.onDescendantInvalidated(child, target)
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        val saved = canvas.saveCount
        safely { super.dispatchDraw(canvas) }
        if (failed) canvas.restoreToCount(saved)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held = false
                downX = event.x
                downY = event.y
                main.removeCallbacks(press)
                main.postDelayed(press, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (hypot(event.x - downX, event.y - downY) > slop) main.removeCallbacks(press)
            else -> main.removeCallbacks(press)
        }
        if (!held) safely { super.dispatchTouchEvent(event) }
        return true
    }

    // A list asks for every drag, even at its end. sharesDrags decides instead.
    override fun requestDisallowInterceptTouchEvent(disallow: Boolean) = Unit

    override fun onDetachedFromWindow() {
        main.removeCallbacks(press)
        super.onDetachedFromWindow()
    }

    /** True when a list under the finger can move [by] pixels further. At its end, the page gets the drag. */
    fun canScroll(x: Float, y: Float, by: Float): Boolean {
        var found = false
        safely { found = scrolls(this, x, y, if (by < 0) 1 else -1) }
        return found
    }

    private fun scrolls(view: View, x: Float, y: Float, way: Int): Boolean {
        if (view.visibility != VISIBLE) return false
        val can = when (view) {
            is StackView -> true
            is AbsListView -> view.canScrollList(way)
            else -> view.canScrollVertically(way)
        }
        if (can) return true
        return view is ViewGroup && (0 until view.childCount).any { i ->
            val child = view.getChildAt(i)
            val inX = x + view.scrollX - child.left
            val inY = y + view.scrollY - child.top
            inX >= 0 && inY >= 0 && inX < child.width && inY < child.height && scrolls(child, inX, inY, way)
        }
    }
}

/** A list in a widget gets the vertical drags it can use. The page keeps all the others. */
private fun Modifier.sharesDrags(frame: () -> WidgetFrame?) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            // The page decides in a later pass of the same event, so this must come first.
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == down.id }
            if (change == null || !change.pressed) break
            val by = change.position - down.position
            if (by.getDistance() < viewConfiguration.touchSlop / 2) continue
            val widget = frame()
            if (abs(by.y) > abs(by.x) && widget?.canScroll(down.position.x, down.position.y, by.y) == true) {
                widget.parent?.requestDisallowInterceptTouchEvent(true)
            }
            break
        }
    }
}

@Composable
fun FrontWidget(item: HomeWidget, widgets: FrontWidgets, on: Boolean, dark: Boolean, hold: () -> Unit) {
    val revision = widgets.revision
    var broken by remember(item.id, revision) { mutableStateOf(false) }
    if (!on || broken) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.widget_failed, widgets.title(item)), Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ widgets.remove(item.id) }) { Text(stringResource(R.string.remove)) }
        }
        return
    }
    val fail by rememberUpdatedState { broken = true }
    val currentHold by rememberUpdatedState(hold)
    key(item.id, dark) {
        val frame = remember { arrayOfNulls<WidgetFrame>(1) }
        AndroidView({ context ->
            WidgetFrame(context, { fail() }, { currentHold() }).also {
                frame[0] = it
                it.show { broken -> widgets.view(context, item.id, dark, broken) }
            }
        }, Modifier.fillMaxWidth().height(item.height.dp).clipToBounds().sharesDrags { frame[0] })
    }
}

@Composable
fun FrontWidgets.title(item: HomeWidget): String = remember(item.id, revision) { name(item.id) }
    ?: stringResource(R.string.widget)

@Composable
fun WidgetChoices(item: HomeWidget, look: Look, change: ((Look) -> Look) -> Unit, remove: (Int) -> Unit) {
    Chips(R.string.widget_height, HomeWidget.heights.zip(listOf(R.string.height_low, R.string.height_medium,
        R.string.height_high)), item.height) { v ->
        change { l -> l.copy(widgets = l.widgets.map { if (it.id == item.id) it.copy(height = v) else it }) }
    }
    if (look.widgets.size > 1) MoveButtons(look.widgets.indexOf(item), look.widgets.lastIndex) { by ->
        change { l -> l.copy(widgets = l.widgets.find { it.id == item.id }?.let { l.widgets.move(it, by) } ?: l.widgets) }
    }
    Link(stringResource(R.string.remove)) { remove(item.id) }
}
