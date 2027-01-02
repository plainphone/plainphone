// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.content.Context
import android.app.AppOpsManager
import android.os.Process
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.HomeScreen
import org.plainphone.solo.pause.Pause
import org.plainphone.solo.rules.*
import org.plainphone.solo.time.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LayoutTest {
    @get:Rule val compose = createComposeRule()

    @org.junit.Before fun missingPermissions() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        org.robolectric.Shadows.shadowOf(ctx.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName, AppOpsManager.MODE_IGNORED)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
    }

    @Test @Config(qualifiers = "en-w360dp-h640dp-xhdpi")
    fun smallPortrait() = exercise()

    @Test @Config(qualifiers = "da-rDK-w640dp-h360dp-land-xhdpi")
    fun landscape() = exercise()

    private fun exercise() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val apps = List(8) { App("app$it", "Music and podcasts $it", calls = it == 0) }
        val now = LocalDateTime.of(2026, 11, 17, 15, 30)
        val day = now.toLocalDate()
        val rules = Rules(true, setOf("app0"), ask = true)
        val report = Report(day, (0L..6L).associate { day.minusDays(it) to Day(681, 108) },
            listOf("News" to 86L))
        var screen by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                SoloTheme {
                    key(screen, scale) {
                        when (screen) {
                            0 -> SettingsScreen(0)
                            1 -> Pause("Music and podcasts", rules, 3, true, {}) {}
                            2 -> HomeScreen(apps, apps.map { it.pkg }, now, "86 min", {}, {})
                            3 -> Page { TimeScreen(report) }
                        }
                    }
                }
            }
        }
        fun checkText() {
            compose.waitForIdle()
            val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue(nodes.isNotEmpty())
            compose.runOnIdle {
                for (node in nodes) {
                    val layouts = mutableListOf<TextLayoutResult>()
                    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                    layouts.forEach {
                        // Text layout uses fractional glyph advances and integer pixel bounds.
                        val size = it.size
                        for (line in 0 until it.lineCount) {
                            val width = it.getLineRight(line) - it.getLineLeft(line)
                            val bottom = it.getLineBottom(line)
                            val detail = "screen $screen at $scale: ${it.layoutInput.text} ($width x $bottom in $size)"
                            assertFalse(detail, it.isLineEllipsized(line) || width > size.width + 1 ||
                                bottom > size.height + 1 || it.multiParagraph.didExceedMaxLines)
                        }
                    }
                }
            }
        }
        fun tap(id: Int) {
            compose.onNode(hasText(ctx.getString(id)) and hasClickAction()).performScrollTo().assertIsDisplayed().performClick()
        }
        for (size in listOf(1f, 2f)) {
            compose.runOnIdle {
                Store(ctx).save(Rules())
                screen = 0
                scale = size
            }
            run {
                compose.waitUntil(15000) {
                    compose.onAllNodes(hasText(ctx.getString(R.string.next)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                repeat(3) { checkText(); tap(R.string.next) }
                repeat(3) { checkText(); tap(R.string.not_now) }
                checkText()
                tap(R.string.done)
            }
            checkText()
            for (id in listOf(R.string.paused, R.string.schedule, R.string.pause, R.string.time, R.string.time_limits,
                R.string.home, R.string.message, R.string.about)) {
                tap(id)
                if (id == R.string.schedule) tap(R.string.times)
                checkText()
                compose.onNodeWithContentDescription(ctx.getString(R.string.back)).performScrollTo().performClick()
            }
            for ((i, last) in listOf(R.string.not_now, R.string.camera, R.string.no_lock).withIndex()) {
                compose.runOnIdle { screen = i + 1 }
                checkText()
                compose.onNodeWithText(ctx.getString(last)).performScrollTo().assertIsDisplayed()
            }
        }
    }
}
