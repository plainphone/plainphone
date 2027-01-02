// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class LauncherTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val now = LocalDateTime.of(2026, 11, 17, 9, 41)
    private val names = listOf("Brinlo", "Daynest", "Fjordkort", "Hygge Radio", "Lumiope", "Mossly", "Nordlys", "Pipora",
        "Regnvejr", "Sundot", "Tidsrejse", "Vandring")
    private val apps = names.map { App("example.${it.lowercase().replace(" ", "")}", it) }

    private var rules by mutableStateOf(Rules(true, home = true, favourites = listOf("example.brinlo", "example.mossly")))
    private var look by mutableStateOf(Look())
    private var opened = ""
    private var gestures = emptyList<String>()
    private val actions = HomeActions({ opened = it.id }, {}, { rules = it(rules) }, { look = it(look) },
        { gestures = gestures + it.name }, { gestures = gestures + "shade" })

    private fun show(list: List<App> = apps, start: List<String> = emptyList(), press: () -> Int = { 0 }) {
        compose.setContent { LookTheme(look) { Launcher(list.map { it.copy(name = look.names[it.id] ?: it.name) },
            rules, look, now, null, actions, press(), start) } }
    }

    @Test fun allAppsOpensFromTheFrontAndHomeReturns() {
        var press by mutableIntStateOf(0)
        show(press = { press })
        compose.onNodeWithText("Vandring").assertDoesNotExist()
        compose.onNodeWithText("All apps").performClick()
        compose.onNodeWithText("Daynest").performClick()
        assertEquals("example.daynest", opened)
        compose.runOnIdle { press++ }
        compose.waitForIdle()
        compose.onNodeWithText("Daynest").assertDoesNotExist()
        compose.onNodeWithText("All apps").assertIsDisplayed()
    }

    @Test fun swipesWorkOnAPageThatFits() {
        show()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onRoot().performTouchInput { swipeRight() }
        compose.onRoot().performTouchInput { swipeDown() }
        compose.runOnIdle { assertEquals(listOf("CAMERA", "PHONE", "shade"), gestures) }
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onNodeWithText("Daynest").assertIsDisplayed()
    }

    @Test fun renameHideAndMoveAnApp() {
        show(start = listOf("app:example.brinlo"))
        compose.onNodeWithText("Name on the home screen").performTextInput("Music")
        compose.runOnIdle { assertEquals("Music", look.names["example.brinlo"]) }
        compose.onNodeWithText("Move down").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("example.mossly", "example.brinlo"), rules.favourites) }
        compose.onNodeWithText("Pause before it opens").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(setOf("example.brinlo"), rules.picked) }
        compose.onNodeWithText("Hide from the list and search").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(setOf("example.brinlo"), look.hidden)
            assertEquals(listOf("example.mossly"), rules.favourites)
        }
    }

    @Test fun theFirstPauseChosenHereAsksForAccess() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val ops = shadowOf(app.getSystemService(android.app.AppOpsManager::class.java)!!)
        fun usage(mode: Int) = ops.setMode(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), app.packageName, mode)
        usage(android.app.AppOpsManager.MODE_IGNORED)
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        show(start = listOf("app:example.brinlo"))
        compose.onNodeWithText("Allow usage access to continue").assertDoesNotExist()
        compose.onNodeWithText("Pause before it opens").performScrollTo().performClick()
        compose.onNodeWithText("Allow usage access to continue").performScrollTo().performClick()
        assertTrue(shadowOf(app).nextStartedActivity.getBooleanExtra("access", false))
        // Off again, and there is nothing to ask for.
        compose.onNodeWithText("Pause before it opens").performScrollTo().performClick()
        compose.onNodeWithText("Allow usage access to continue").assertDoesNotExist()
    }

    @Test fun aNewFolderLandsOnTheFrontAndOpens() {
        show(start = listOf("app:example.brinlo"))
        compose.onNodeWithText("New folder").performScrollTo().performTextInput("Sound")
        compose.onNodeWithText("Create folder").performScrollTo().performClick()
        compose.runOnIdle {
            val folder = look.folders.single()
            assertEquals("Sound" to listOf("example.brinlo"), folder.name to folder.apps)
            assertTrue(folder.key in rules.favourites)
        }
    }

    @Test fun deletingAFolderKeepsItsApps() {
        look = Look(folders = listOf(Folder("a", "Sound", listOf("example.brinlo"))))
        rules = rules.copy(favourites = listOf("folder:a", "example.brinlo"))
        show(start = listOf("folder:a", "edit:a"))
        compose.onNodeWithText("Delete folder (the apps stay)").performScrollTo().performClick()
        compose.runOnIdle {
            assertTrue(look.folders.isEmpty())
            assertEquals(listOf("example.brinlo"), rules.favourites)
        }
        compose.onNodeWithText("All apps").assertIsDisplayed()
    }

    /** A phone with the keyboard up: what is left above it. */
    private val many = ('A'..'Z').flatMap { c -> listOf("one", "two").map { App("example.${c.lowercase()}$it", "$c $it") } }

    private fun showAboveKeyboard(height: Int, start: List<String>) = compose.setContent {
        LookTheme(look) { Box(Modifier.height(height.dp)) { Launcher(many, rules, look, now, null, actions, start = start) } }
    }

    @Test fun aDragInAllAppsPutsTheKeyboardAwayAndKeepsTheSearch() {
        showAboveKeyboard(430, listOf("apps"))
        compose.onNode(hasSetTextAction()).performClick().performTextInput("one")
        compose.onNode(hasSetTextAction()).assertIsFocused()
        compose.onNodeWithText("A one").performTouchInput { swipeUp(startY = bottom, endY = bottom - 300) }
        compose.onNode(hasSetTextAction()).assertIsNotFocused().assertTextContains("one")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Z one"))
        compose.onNodeWithText("Z one").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed().assertTextContains("one")
    }

    @Test fun aDragInTheResultsOnTheFrontPutsTheKeyboardAway() {
        showAboveKeyboard(430, emptyList())
        compose.onNode(hasSetTextAction()).performClick().performTextInput("one")
        compose.onNodeWithText("A one").performTouchInput { swipeUp(startY = bottom, endY = bottom - 300) }
        compose.onNode(hasSetTextAction()).assertIsNotFocused().assertIsDisplayed().assertTextContains("one")
        compose.onNodeWithText("Z one").performScrollTo().assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "en-w852dp-h393dp-land-xhdpi") fun searchFitsAboveTheKeyboardOnItsSide() {
        for (scale in listOf(100, 140)) {
            look = Look(scale = scale)
            if (scale == 100) showAboveKeyboard(190, emptyList())
            if (scale == 100) compose.onNode(hasSetTextAction()).performTextInput("one")
            compose.onNodeWithText("A one").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).assertIsDisplayed()
        }
    }

    /** 121 dp is what a phone on its side leaves between its clock and the keyboard. */
    @Test @Config(qualifiers = "en-w852dp-h393dp-land-xhdpi") fun allAppsFitsAboveTheKeyboardOnItsSide() {
        var large by mutableStateOf(false)
        compose.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(d.density, if (large) 1.5f else 1f)) {
                LookTheme(look) { Box(Modifier.height(121.dp)) { Launcher(many, rules, look, now, null, actions, start = listOf("apps")) } }
            }
        }
        compose.onNode(hasSetTextAction()).performClick().performTextInput("one")
        for (on in listOf(false, true)) {
            compose.runOnIdle { large = on }
            compose.waitForIdle()
            val row = compose.onNode(hasText("A one") and hasClickAction()).assertIsDisplayed()
            assertTrue(row.getBoundsInRoot().run { bottom - top } >= 40.dp)
            val field = compose.onNode(hasSetTextAction()).assertIsDisplayed().assertIsFocused()
            assertTrue(field.getBoundsInRoot().run { bottom - top } >= 48.dp)
            compose.onNodeWithContentDescription("Back").assertIsDisplayed()
            compose.onNodeWithText("Adjust").assertIsDisplayed()
        }
    }

    @Test fun theSearchStaysWhenThePhoneTurns() {
        val turn = StateRestorationTester(compose)
        turn.setContent { LookTheme(look) { Launcher(many, rules, look, now, null, actions, start = listOf("apps")) } }
        compose.onNode(hasSetTextAction()).performTextInput("two")
        turn.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertTextContains("two")
        compose.onNodeWithText("B two").assertIsDisplayed()
    }

    /** Taps a field on a full page, lets the keyboard take its room, and types. */
    private fun typeWhileTheKeyboardOpens(field: String, start: List<String>) {
        var height by mutableIntStateOf(852)
        compose.setContent {
            LookTheme(look) { Box(Modifier.height(height.dp)) { Launcher(many, rules, look, now, null, actions, start = start) } }
        }
        val node = compose.onNode(hasSetTextAction() and hasText(field))
        node.performScrollTo().performClick().assertIsFocused()
        for (h in listOf(760, 640, 520, 430)) {
            compose.runOnIdle { height = h }
            compose.waitForIdle()
            node.assertIsFocused()
        }
        node.assertIsDisplayed().performTextInput("o")
        compose.onNode(isFocused()).assertTextContains("o").assertIsDisplayed().performTextClearance()
        compose.waitForIdle()
        node.assertIsFocused().assertIsDisplayed()
    }

    @Test fun theSearchKeepsTheKeyboardOnAFullFront() {
        rules = rules.copy(favourites = many.take(8).map { it.id })
        typeWhileTheKeyboardOpens("Search apps", emptyList())
    }

    @Test fun aLowFieldKeepsTheKeyboard() = typeWhileTheKeyboardOpens("New folder", listOf("app:example.aone"))

    @Test fun aNewProcessForgetsTheSearchInAllApps() {
        val restore = StateRestorationTester(compose)
        restore.setContent { LookTheme(look) { Launcher(many, rules, look, now, null, actions) } }
        compose.onNodeWithText("All apps").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("two")
        process = "another"
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("All apps").performClick()
        compose.onNodeWithText("A one").assertIsDisplayed()
        compose.onNodeWithText("two").assertDoesNotExist()
    }

    @Test fun hiddenAppsAreNotFound() {
        look = Look(hidden = setOf("example.pipora"))
        show(start = listOf("apps"))
        compose.onNode(hasSetTextAction()).performTextInput("pip")
        compose.onNodeWithText("Pipora").assertDoesNotExist()
    }

    @Test fun copiesInOtherProfilesAreTheirOwnApps() {
        val twin = App("example.chat", "Chat", profile = 12, activity = "Main")
        assertEquals("example.chat@12", twin.id)
        assertEquals("example.chat", App("example.chat", "Chat", activity = "Main").id)
        assertEquals("example.chat/Second", App("example.chat", "Chat", activity = "Second", main = false).id)
        look = Look(names = mapOf("example.chat@12" to "Work chat"))
        show(listOf(App("example.chat", "Chat"), twin), listOf("apps"))
        compose.onNodeWithText("Chat").assertExists()
        compose.onNodeWithText("Work chat").performClick()
        assertEquals("example.chat@12", opened)
    }

    @Test fun oneBadValueKeepsTheRestOfTheLook() {
        val whole = Look(Shade.DARK, Palette.SAND, 120, mapOf("a" to "A"), setOf("b"),
            listOf(Folder("f", "F", listOf("a"))), Gesture.TIME, Gesture.NONE, false)
        assertEquals(whole, Look.parse(whole.json().toString()))
        assertEquals(whole.copy(palette = Palette.GRAPHITE, scale = 100),
            Look.parse(whole.json().put("palette", "PLAID").put("scale", 7).toString()))
        assertEquals(Look(), Look.parse("not json"))
        assertEquals(Look(), Look.parse(null))
    }

    @Test fun theFrontShowsMinutesLeft() {
        rules = rules.copy(limits = mapOf("example.brinlo" to 30, "example.mossly" to 15))
        val used = mapOf("example.brinlo" to 18 * 60_000L, "example.mossly" to 15 * 60_000L)
        compose.setContent { LookTheme(look) { Launcher(apps, rules, look, now, null, actions, used = used) } }
        compose.onNodeWithText("12 min left").assertIsDisplayed()
        compose.onNodeWithText("Used for today").assertIsDisplayed()
    }

    @Test fun aLimitCanBeSetFromTheApp() {
        show(start = listOf("app:example.brinlo"))
        compose.onNodeWithText("30 min").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(mapOf("example.brinlo" to 30), rules.limits) }
    }

    @Test fun aCopyBringsBackChoicesButSwitchesNothingOn() {
        val saved = Rules(true, setOf("a"), home = true, setup = true, favourites = listOf("folder:f", "a"),
            limits = mapOf("a" to 30))
        val kept = Look(palette = Palette.SAND, names = mapOf("a" to "Å"), folders = listOf(Folder("f", "Familie", listOf("a"))))
        val text = Backup.write(saved, kept)
        assertEquals(saved.copy(enabled = false, home = false, setup = false) to kept, Backup.read(text, Rules()))
        val here = Look(widgets = listOf(HomeWidget(7, 120)))
        assertEquals(kept, Backup.read(Backup.write(saved, kept.copy(widgets = here.widgets)), Rules())?.second)
        assertEquals(here.widgets, Backup.read(text, Rules(), here)?.second?.widgets)
        for (bad in listOf("", "{}", "[]", text.replace("\"plainphone\": 1", "\"plainphone\": 9"),
            text.replace("\"seconds\": 10", "\"seconds\": 11"))) assertNull(bad, Backup.read(bad, Rules()))
    }

    @Test fun threeStartsWithoutAPictureHandTheHomeScreenBack() {
        val store = Store(app)
        val on = Rules(true, setOf("news"), setup = true, home = true)
        store.save(on)
        app.syncHome(on)
        repeat(HomeGuard.MAX) { assertTrue(HomeGuard.starting(app)) }
        assertFalse(HomeGuard.starting(app))
        assertEquals(on.copy(home = false), store.read())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            app.packageManager.getComponentEnabledSetting(app.homeAlias()))
        assertTrue(HomeGuard.gaveUp(app))
        repeat(HomeGuard.MAX + 2) {
            assertTrue(HomeGuard.starting(app))
            HomeGuard.settled(app)
        }
    }

    @Test fun startsFarApartNeverAddUp() {
        Store(app).save(Rules(true, home = true, setup = true))
        for (i in 1..10) assertTrue(HomeGuard.starting(app, now = i * 600_000L))
    }

    @Test fun draggingPastTheEndOfAListKeepsTheSearch() {
        val many = (1..40).map { App("example.app$it", "App number $it") }
        show(many)
        compose.onNode(hasSetTextAction()).performTextInput("app")
        compose.onNodeWithText("App number 1").performTouchInput { swipeDown(endY = bottom + 600f) }
        repeat(12) { compose.onAllNodesWithText("App number", substring = true)[3].performTouchInput { swipeUp(endY = top - 900f) } }
        compose.onNode(hasSetTextAction()).assertTextContains("app")
        compose.runOnIdle { assertTrue(gestures.isEmpty()) }
    }

    @Test fun favouritesThatAreGoneTakeNoRoom() {
        rules = rules.copy(favourites = apps.take(6).map { it.id } + listOf("gone.a", "gone.b@7"))
        show(start = listOf("app:${apps[9].id}"))
        compose.onNodeWithText("On the front").performClick()
        compose.runOnIdle {
            assertEquals(8, rules.favourites.size)
            assertTrue(apps[9].id in rules.favourites && "gone.a" !in rules.favourites)
        }
    }

    @Test fun nothingIsClaimedBeforeTheAppsAreRead() {
        compose.setContent { LookTheme(look) { Launcher(emptyList(), rules, look, now, null, actions, loaded = false) } }
        compose.onNodeWithText("Choose apps").assertDoesNotExist()
        compose.onNodeWithText("All apps").assertIsDisplayed()
    }

    @Test fun aHugeCopyIsCutDown() {
        val big = Look(hidden = (1..5000).map { "a$it" }.toSet(), folders = listOf(Folder("f", "x".repeat(9000))))
        val read = Look.parse(big.json().toString())
        assertEquals(Look.MOST, read.hidden.size)
        assertEquals(100, read.folders.single().name.length)
    }

    @Test fun setupGoesOnWithoutScrollingPastEveryApp() {
        compose.setContent { SoloTheme { Page({ Primary("Continue") { opened = "next" } }) {
            Picker((1..200).map { App("example.app$it", "App $it") }, Rules()) {}
        } } }
        compose.onNodeWithText("Continue").assertIsDisplayed().performClick()
        assertEquals("next", opened)
    }

    @Test fun takingAFolderOffKeepsTheOtherFavourites() {
        val store = LookStore(app)
        store.save(Look(folders = listOf(Folder("f", "Familie"))))
        var saved by mutableStateOf(Rules(favourites = listOf("maps", "folder:f", "news")))
        var list by mutableStateOf(emptyList<App>())
        compose.setContent { SoloTheme { Page { HomeSettings(list, saved, { saved = it }) } } }
        compose.onNodeWithText("Familie").assertDoesNotExist()
        compose.runOnIdle { list = listOf(App("maps", "Maps"), App("news", "News")) }
        compose.waitForIdle()
        compose.onNodeWithText("Familie").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("maps", "news"), saved.favourites) }
        store.save(Look())
    }

    @Test fun aFailedFirstReadIsTriedAgain() {
        last = null
        var tries = 0
        var seen: List<App>? = null
        compose.setContent {
            seen = homeApps(0, emptyMap()) { if (++tries == 1) error("not now") else listOf(App("maps", "Maps")) }
        }
        compose.waitUntil(15000) {
            compose.mainClock.advanceTimeBy(500)
            seen != null
        }
        assertEquals("Maps", seen?.single()?.name)
        last = null
    }

    @Test fun aNewProcessStartsOnTheFrontButATurnDoesNot() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent { LookTheme(look) { Launcher(apps, rules, look, now, null, actions) } }
        compose.onNodeWithText("All apps").performClick()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Daynest").assertIsDisplayed()
        process = "new"
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Daynest").assertDoesNotExist()
        compose.onNodeWithText("All apps").assertIsDisplayed()
    }

    @Test fun everyPaletteIsReadable() {
        fun light(c: androidx.compose.ui.graphics.Color) = androidx.core.graphics.ColorUtils.calculateLuminance(
            android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()))
        for (palette in Palette.entries) for (dark in listOf(true, false)) {
            val t = palette.tokens(dark)
            for ((text, under) in listOf(t.ink to t.paper, t.pencil to t.paper, t.ink to t.sheet, t.pencil to t.sheet,
                t.onAction to t.action, t.action to t.paper)) {
                val a = light(text) + .05
                val b = light(under) + .05
                assertTrue("$palette $dark", maxOf(a, b) / minOf(a, b) >= 4.5)
            }
        }
    }

    @Test @Config(qualifiers = "da-w412dp-h915dp-notnight-xxhdpi") fun pictures() {
        android.provider.Settings.System.putString(app.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        val family = Folder("f", "Familie", apps.take(4).map { it.id })
        val front = Rules(true, setOf(apps[7].pkg), setup = true, home = true,
            favourites = listOf(apps[2].id, apps[3].id, family.key, apps[5].id, apps[8].id))
        rules = front
        look = Look(folders = listOf(family))
        var name by mutableStateOf("1-forside-lys")
        compose.setContent {
            val place = when (name) { "3-alle-apps" -> listOf("apps"); "4-en-app" -> listOf("app:${apps[3].id}"); else -> emptyList() }
            val dark = if (name == "2-forside-mork") look.copy(shade = Shade.DARK) else if (name == "5-salvie") look.copy(palette = Palette.SAGE) else look
            key(name) {
                LookTheme(dark) {
                    if (name == "6-tilpas") Page { LookChoices(look, apps) {} }
                    else Launcher(apps, rules, dark, now, "I dag: 42 min., 8 oplåsninger", actions, 0, place)
                }
            }
        }
        val dir = File("build/launcher").apply { mkdirs() }
        for (shot in listOf("1-forside-lys", "2-forside-mork", "3-alle-apps", "4-en-app", "5-salvie", "6-tilpas")) {
            compose.runOnIdle { name = shot }
            compose.waitForIdle()
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$shot.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
    }
}
