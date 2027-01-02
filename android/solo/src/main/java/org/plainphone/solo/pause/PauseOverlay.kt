// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.pause

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import kotlinx.coroutines.*
import android.graphics.PixelFormat
import android.os.CountDownTimer
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import android.view.KeyEvent
import androidx.core.widget.doAfterTextChanged
import org.plainphone.solo.R
import org.plainphone.solo.rules.Store
import org.plainphone.solo.watch.PauseService

class PauseOverlay(private val context: Context) {
    private val windows = context.getSystemService(WindowManager::class.java)!!
    private var view: ScrollView? = null
    private var countJob: Job? = null
    private var timer: CountDownTimer? = null
    val visible get() = view != null

    fun hide() {
        countJob?.cancel()
        countJob = null
        timer?.cancel()
        timer = null
        view?.let { runCatching { windows.removeViewImmediate(it) } }
        view = null
    }

    fun show(pkg: String) = with(context) {
        hide()
        val store = Store(this)
        val limit = PauseService.limit
        val rules = store.read().forPause(limit)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        fun gap() = layout.addView(Space(context), LinearLayout.LayoutParams(1, 0, 1f))
        val density = resources.displayMetrics.density
        val ink = getColor(R.color.ink)
        val paper = getColor(R.color.paper)
        gap()
        layout.addView(TextView(this).apply {
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
            setTextColor(getColor(R.color.ink))
            textSize = 24f
            text = if (limit != null) getString(R.string.limit_used, limit, PauseService.title)
                else listOf(PauseService.title, getString(R.string.moment)).joinToString("\n")
        })
        val motion = android.animation.ValueAnimator.areAnimatorsEnabled()
        val countdown = object : TextView(context) {
            var progress = 0f
            private val ring = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 3 * density
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                if (motion) {
                    val pad = ring.strokeWidth
                    canvas.drawArc(pad, pad, width - pad, height - pad, -90f, progress * 360f, false, ring)
                }
            }
        }.apply {
            gravity = Gravity.CENTER
            setTextColor(ink)
            textSize = 32f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val size = (124 * density).toInt()
        layout.addView(countdown, size, size)
        val count = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(ink)
            textSize = 17f
        }
        layout.addView(count)
        suggestion()?.let {
            layout.addView(TextView(this).apply {
                gravity = Gravity.CENTER
                setTextColor(ink)
                textSize = 17f
                text = getString(R.string.instead, it)
            })
        }
        val reason = EditText(this).apply {
            setSingleLine()
            isSaveEnabled = false
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            setTextColor(getColor(R.color.ink))
            setHintTextColor(getColor(R.color.ink))
            hint = getString(R.string.why)
        }
        if (rules.ask) layout.addView(reason)
        gap()
        var waited = false
        fun button(filled: Boolean) = Button(context).apply {
            isAllCaps = false
            background = GradientDrawable().apply {
                cornerRadius = 26 * density
                setColor(if (filled) ink else paper)
                setStroke(density.toInt().coerceAtLeast(1), ink)
            }
            setTextColor(if (filled) paper else ink)
            minHeight = (52 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (10 * density).toInt() }
        }
        val open = button(false).apply {
            isEnabled = false
            alpha = 0.6f
            setOnClickListener {
                if (rules.ask && reason.text.isBlank()) {
                    reason.error = getString(R.string.why)
                } else {
                    val allowed = canPause(pkg)
                    if (allowed) store.open(pkg, rules.minutes, extra = limit != null)
                    PauseService.closed(pkg, opening = allowed)
                    hide()
                }
            }
        }
        fun updateButton() {
            open.isEnabled = waited && (!rules.ask || reason.text.isNotBlank())
            open.alpha = if (open.isEnabled) 1f else 0.6f
        }
        if (rules.ask) reason.doAfterTextChanged { updateButton() }
        layout.addView(open)
        layout.addView(button(true).apply {
            setText(R.string.not_now)
            setOnClickListener { declinePause(pkg); hide() }
        })
        val root = object : ScrollView(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
                if (event.action == KeyEvent.ACTION_UP) {
                    declinePause(pkg)
                    hide()
                }
                return true
            }
        }.apply {
            setBackgroundColor(getColor(R.color.paper))
            isFillViewport = true
            addView(layout)
        }
        val params = WindowManager.LayoutParams(
            -1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, 0, PixelFormat.OPAQUE,
        )
        params.title = getString(R.string.moment)
        if (!canPause(pkg) || runCatching { windows.addView(root, params) }.isFailure) return@with
        view = root
        countJob = CoroutineScope(Dispatchers.Main).launch {
            val n = withContext(Dispatchers.IO) { runCatching { this@PauseOverlay.context.opens(pkg) }.getOrDefault(0) }
            if (n > 0) count.text = context.openCount(n)
        }
        timer = object : CountDownTimer(rules.seconds * 1000L, 500) {
            override fun onTick(left: Long) {
                countdown.progress = 1f - left / (1000f * rules.seconds)
                val seconds = (left + 999) / 1000
                countdown.text = java.text.NumberFormat.getIntegerInstance().format(seconds)
                open.text = getString(R.string.open_in, seconds.toInt())
            }
            override fun onFinish() {
                countdown.progress = 1f
                countdown.text = ""
                open.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                open.text = if (limit != null) getString(R.string.five_more) else resources.getQuantityString(R.plurals.open_for, rules.minutes, rules.minutes)
                waited = true
                updateButton()
            }
        }.start()
    }
}
