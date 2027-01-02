// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.HomeScreen
import org.plainphone.solo.pause.Pause
import org.plainphone.solo.rules.Rules
import org.plainphone.solo.time.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StoreScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test @Config(qualifiers = "en-w360dp-h640dp-notnight-xxhdpi") fun en() = capture("en")
    @Test @Config(qualifiers = "da-w360dp-h640dp-notnight-xxhdpi") fun da() = capture("da")
    @Test @Config(qualifiers = "sv-w360dp-h640dp-notnight-xxhdpi") fun sv() = capture("sv")
    @Test @Config(qualifiers = "nb-w360dp-h640dp-notnight-xxhdpi") fun nb() = capture("nb")
    @Test @Config(qualifiers = "de-w360dp-h640dp-notnight-xxhdpi") fun de() = capture("de")
    @Test @Config(qualifiers = "fr-w360dp-h640dp-notnight-xxhdpi") fun fr() = capture("fr")

    private fun capture(lang: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(lang, context.resources.configuration.locales[0].language)
        val dir = File("build/store/$lang").apply { mkdirs() }
        val screens = mapOf(
            "01-setup" to R.string.intro, "02-main" to R.string.on, "03-pause" to R.string.moment,
            "04-screen-time" to R.string.today, "05-app-list" to R.string.paused, "06-home" to R.string.search,
        )
        val apps = listOf("Brinlo", "Daynest", "Lumiope", "Mossly", "Pipora", "Sundot")
            .map { App("example.${it.lowercase()}", it) }
        val rules = Rules(true, setOf(apps[1].pkg, apps[4].pkg), setup = true)
        val now = LocalDateTime.of(2026, 11, 17, 9, 41)
        val today = now.toLocalDate()
        val days = listOf(42L, 65L, 34L, 49L, 72L, 54L, 63L).mapIndexed { i, minutes ->
            today.minusDays(i.toLong()) to Day(minutes, listOf(8, 14, 7, 11, 12, 9, 15)[i])
        }.toMap()
        val report = Report(today, days, listOf(apps[0].name to 25L, apps[2].name to 17L))
        var screen by mutableStateOf(screens.keys.first())
        compose.setContent {
            SoloTheme(dark = false) {
                when (screen) {
                    "01-setup" -> SettingsScreen(0)
                    "02-main" -> Page { Dashboard(rules, true, true, false, {}, {}, {}, report.days[report.today]) }
                    "03-pause" -> Pause(apps[1].name, rules, 3, true, {}) {}
                    "04-screen-time" -> Page {
                        PageTitle(stringResource(R.string.time)) {}
                        TimeScreen(report)
                    }
                    "05-app-list" -> Page {
                        PageTitle(stringResource(R.string.paused)) {}
                        Picker(apps, rules, {})
                    }
                    "06-home" -> HomeScreen(apps, listOf(apps[0].pkg, apps[2].pkg, apps[3].pkg), now,
                        pluralStringResource(R.plurals.summary_today, 8, 42, 8), {}, {})
                }
            }
        }
        compose.waitUntil(15000) {
            compose.onAllNodes(hasText(context.getString(R.string.next)) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        for ((name, label) in screens) {
            compose.mainClock.autoAdvance = name != "03-pause"
            compose.runOnIdle {
                screen = name
                Snapshot.sendApplyNotifications()
            }
            if (!compose.mainClock.autoAdvance) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(4000)
            }
            compose.waitForIdle()
            compose.onNodeWithText(context.getString(label)).assertIsDisplayed()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            val file = File(dir, "$name.png")
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            if (name == "03-pause") {
                assertFalse(file.path, file.readBytes().contentEquals(File(dir, "02-main.png").readBytes()))
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            assertEquals(file.path, 1080, bounds.outWidth)
            assertEquals(file.path, 1920, bounds.outHeight)
        }
    }
}
