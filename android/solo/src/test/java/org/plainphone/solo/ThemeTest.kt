// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Process
import android.view.ContextThemeWrapper
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.children
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.HomeActivity
import org.plainphone.solo.pause.PauseActivity
import org.plainphone.solo.pause.PauseOverlay
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.rules.Store
import org.plainphone.solo.ui.MainActivity
import org.plainphone.solo.ui.PlainTokens
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ThemeTest {
    @Test @Config(qualifiers = "night") fun dark() = checkColors(PlainTokens.Dark)
    @Test @Config(qualifiers = "notnight") fun light() = checkColors(PlainTokens.Light)

    @Test @Config(qualifiers = "night") fun darkOverlay() = checkOverlay(PlainTokens.Dark)
    @Test @Config(qualifiers = "notnight") fun lightOverlay() = checkOverlay(PlainTokens.Light)

    private fun checkOverlay(tokens: PlainTokens) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED,
        )
        ShadowSettings.setCanDrawOverlays(true)
        Store(app).save(Rules(true, setOf("news"), ask = true))
        val overlay = PauseOverlay(app)
        try {
            overlay.show("news")
            val manager = Shadow.extract<ShadowWindowManagerImpl>(app.getSystemService(WindowManager::class.java))
            val root = manager.views.filterIsInstance<ScrollView>().single()
            assertEquals(tokens.paper.toArgb(), (root.background as ColorDrawable).color)
            val layout = root.getChildAt(0) as LinearLayout
            val buttons = layout.children.filterIsInstance<Button>().toList()
            assertEquals(2, buttons.size)
            val (open, decline) = buttons
            assertEquals(app.getString(R.string.not_now), decline.text.toString())
            assertEquals(tokens.ink.toArgb(), (decline.background as GradientDrawable).color?.defaultColor)
            assertEquals(tokens.paper.toArgb(), decline.currentTextColor)
            assertEquals(tokens.paper.toArgb(), (open.background as GradientDrawable).color?.defaultColor)
            assertEquals(tokens.ink.toArgb(), open.currentTextColor)
            for (view in layout.children.filterIsInstance<TextView>().filterNot { it is Button }) {
                assertEquals(tokens.ink.toArgb(), view.currentTextColor)
            }
        } finally {
            overlay.hide()
        }
    }

    private fun checkColors(tokens: PlainTokens) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(tokens.ink.toArgb(), app.getColor(R.color.ink))
        assertEquals(tokens.paper.toArgb(), app.getColor(R.color.paper))
        for (activity in listOf(MainActivity::class.java, PauseActivity::class.java, HomeActivity::class.java)) {
            val info = app.packageManager.getActivityInfo(ComponentName(app, activity), 0)
            val context = ContextThemeWrapper(app, info.themeResource)
            val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
            val background = attrs.getDrawable(0)
            attrs.recycle()
            assertEquals(activity.name, tokens.paper.toArgb(), (background as? ColorDrawable)?.color)
        }
    }
}
