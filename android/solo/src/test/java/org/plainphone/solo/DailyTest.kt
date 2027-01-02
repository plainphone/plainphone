// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDateTime
import java.time.ZonedDateTime
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.home.*
import org.plainphone.solo.pause.*
import org.plainphone.solo.rules.*
import org.plainphone.solo.ui.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class DailyTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val now = LocalDateTime.of(2026, 11, 17, 9, 41)
    private val names = listOf("Brinlo", "Daynest", "Fjordkort", "Hygge Radio", "Lumiope", "Mossly", "Nordlys", "Pipora",
        "Regnvejr", "Sundot", "Tidsrejse", "Vandring")
    private val apps = names.map { App("example.${it.lowercase().replace(" ", "")}", it) }
    private var rules by mutableStateOf(Rules(true, home = true, favourites = listOf("example.brinlo", "example.mossly")))
    private var look by mutableStateOf(Look())
    private var opened = ""
    private val actions = HomeActions({ opened = it.id }, {}, { rules = it(rules) }, { look = it(look) })

    private fun show(start: List<String> = emptyList(), used: Map<String, Long> = emptyMap()) =
        compose.setContent { LookTheme(look) { Launcher(apps, rules, look, now, null, actions, 0, start, used) } }

    private fun shoot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(File("build/daily").apply { mkdirs() }, "$name.png").outputStream()
            .use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun aLookFromBeforeReadsTheSame() {
        val old = """{"shade":"DARK","palette":"SAND","scale":120,"names":{"a":"A"},"hidden":["b"],
            "folders":[{"id":"f","name":"F","apps":["a"]}],"left":"TIME","right":"NONE","search":false,
            "widgets":[{"id":4,"height":96}]}"""
        assertEquals(Look(Shade.DARK, Palette.SAND, 120, mapOf("a" to "A"), setOf("b"),
            listOf(Folder("f", "F", listOf("a"))), Gesture.TIME, Gesture.NONE, false, listOf(HomeWidget(4, 96))), Look.parse(old))
    }

    @Test fun errandsNeverPauseOrRunOut() {
        val time = ZonedDateTime.now()
        val picked = Rules(true, setOf("pay", "news"), limits = mapOf("pay" to 15))
        val used = mapOf("pay" to 60 * 60_000L)
        assertTrue(picked.isPaused("pay", time))
        assertEquals(0, limitLeft(picked, used, "pay"))
        Store(app).save(picked)
        LookStore(app).save(Look().hold(Folder.ERRANDS, "pay", true))
        val read = Store(app).read()
        assertFalse(read.isPaused("pay", time))
        assertNull(limitLeft(read, used, "pay"))
        assertTrue(read.isPaused("news", time))
        // The choices stay, so they count again when the app leaves the group.
        Store(app).save(read)
        LookStore(app).save(Look())
        assertEquals(picked, Store(app).read())
        assertFalse(picked.copy(errands = setOf("pay", "news")).active)
    }

    @Test fun aWorkCopyUnderErrandsDoesNotFreeTheOwnApp() {
        assertEquals(setOf("pay"), Look(errands = listOf("chat@12", "pay/Second")).free)
    }

    @Test fun errandsAreKeptAndReadWithCare() {
        val whole = Look(search = false, errands = listOf("pay", "park"))
        assertEquals(whole, Look.parse(whole.json().toString()))
        assertEquals(whole.copy(errands = emptyList()), Look.parse(whole.json().put("errands", 7).toString()))
        assertEquals(whole, Backup.read(Backup.write(Rules(), whole), Rules())?.second)
    }

    @Test fun errandsFillAndOpenLikeAFolder() {
        rules = rules.copy(favourites = apps.take(8).map { it.id }, picked = setOf("example.pipora"),
            limits = mapOf("example.pipora" to 15))
        show(listOf("app:example.pipora"))
        compose.onNodeWithText("Pause before it opens").assertExists()
        compose.onNodeWithText("Small errands").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf("example.pipora"), look.errands)
            assertEquals(8, rules.favourites.size)
        }
        compose.onNodeWithText("Pause before it opens").assertDoesNotExist()
        compose.onNodeWithText("Time limits").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performScrollTo().performClick()
        compose.onNodeWithText("Small errands").performScrollTo().performClick()
        compose.onNodeWithText("never get a pause", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Pipora").performClick()
        assertEquals("example.pipora", opened)
        compose.onNodeWithText("Change folder").performClick()
        compose.onNodeWithText("Folder name").assertDoesNotExist()
        compose.onNodeWithText("Sundot").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("example.pipora", "example.sundot"), look.errands) }
    }

    @Test fun nothingNewShowsAtFirst() {
        show()
        for (text in listOf("Small errands", "Remember")) compose.onNodeWithText(text).assertDoesNotExist()
    }

    @Test fun theNoteIsWrittenKeptShortAndTickedOff() {
        look = Look(remember = true)
        show()
        compose.onNodeWithText("Remember").performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput("Call the plumber")
        compose.onNode(hasSetTextAction()).performImeAction()
        compose.onNodeWithText("Call the plumber").performClick()
        // The cursor waits at the end.
        compose.onNode(hasSetTextAction()).performTextInput("\nat noon" + "x".repeat(200))
        compose.runOnIdle {
            assertEquals(120, look.note.length)
            assertTrue(look.note, look.note.startsWith("Call the plumber at noon"))
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Tick off").performClick()
        compose.runOnIdle { assertEquals(Look(remember = true), look) }
        compose.onNodeWithText("Remember").assertIsDisplayed()
    }

    @Test fun theNoteNeverLeavesThePhone() {
        val here = Look(remember = true, note = "Secret plan")
        val text = Backup.write(Rules(), here)
        assertFalse(text, "Secret" in text)
        assertEquals(here.copy(note = "Mine"), Backup.read(text, Rules(), Look(note = "Mine"))?.second)
        val planted = JSONObject(text).apply { getJSONObject("look").put("note", "Theirs") }.toString()
        assertEquals("Mine", Backup.read(planted, Rules(), Look(note = "Mine"))?.second?.note)
    }

    @Test fun theNoteIsReadWithCare() {
        val whole = Look(remember = true, note = "Milk")
        assertEquals(whole, Look.parse(whole.json().toString()))
        assertEquals(whole.copy(remember = false), Look.parse(whole.json().put("remember", "x").toString()))
        assertEquals("x".repeat(119), Look.parse(whole.json().put("note", "x".repeat(119) + "\uD83D\uDE00").toString()).note)
    }

    @Test fun suggestionsTakeTurns() {
        assertNull(app.suggestion())
        LookStore(app).save(Look().suggest(listOf(" read ", "", "walk", "tea")))
        assertEquals(listOf("read", "walk", "tea"), LookStore(app).read().instead)
        val seen = List(6) { app.suggestion() }
        assertEquals(setOf("read", "walk", "tea"), seen.take(3).toSet())
        assertEquals(seen.take(3), seen.drop(3))
    }

    @Test fun suggestionsAreKeptShortAndReadWithCare() {
        val whole = Look(search = false).suggest(List(7) { "$it".repeat(80) })
        assertEquals(List(5) { "$it".repeat(60) }, whole.instead)
        assertEquals(whole, Look.parse(whole.json().toString()))
        assertEquals(whole.copy(instead = emptyList()), Look.parse(whole.json().put("instead", "no").toString()))
        assertEquals(whole, Backup.read(Backup.write(Rules(), whole), Rules())?.second)
    }

    @Test fun suggestionsAreWrittenInTheSettings() {
        compose.setContent { SoloTheme { Page { InsteadSettings() } } }
        for ((i, text) in listOf("read", "walk", "tea", "call", "nap").withIndex()) {
            compose.onNodeWithText("Suggestion ${i + 1}").performScrollTo().performTextInput(text)
        }
        compose.onNodeWithText("Suggestion 6").assertDoesNotExist()
        compose.onNodeWithText("walk").performTextClearance()
        compose.runOnIdle { assertEquals(listOf("read", "tea", "call", "nap"), LookStore(app).read().instead) }
    }

    @Test fun theHandIsReadWithCare() {
        for (hand in Hand.entries) assertEquals(hand, Look.parse(Look(hand = hand).json().toString()).hand)
        assertEquals(Look(search = false), Look.parse(Look(search = false).json().put("hand", "FOOT").toString()))
        assertEquals(Hand.LEFT, Backup.read(Backup.write(Rules(), Look(hand = Hand.LEFT)), Rules())?.second?.hand)
    }

    private fun gap(text: String): Float {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        compose.runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) }
        return compose.onRoot().fetchSemanticsNode().size.width - node.positionInRoot.x - layouts.single().getLineRight(0)
    }

    /** What a screen reader meets, in its order: the order set in the code, then down the page and from the left. */
    private fun read() = compose.onAllNodes(hasClickAction() or isHeading()).fetchSemanticsNodes()
        .sortedWith(compareBy({ it.boundsInRoot.center.y }, { it.config.getOrNull(SemanticsProperties.TraversalIndex) ?: 0f },
            { it.boundsInRoot.left }))
        .map { it.config.getOrNull(SemanticsProperties.Text).orEmpty() + it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    @Test fun theRightHandMovesTheRowsButNotTheOrder() {
        rules = rules.copy(limits = mapOf("example.brinlo" to 30))
        look = full
        show(used = mapOf("example.brinlo" to 18 * 60_000L))
        val before = read()
        assertTrue("$before", before.indexOfFirst { "Tick off" in it.toString() } < before.indexOfFirst { "Køb" in it.toString() })
        assertTrue(gap("Mossly") > 400)
        compose.runOnIdle { look = look.copy(hand = Hand.RIGHT) }
        compose.waitForIdle()
        assertEquals(before, read())
        for (name in listOf("Brinlo", "Mossly", "Small errands", "All apps")) assertTrue(name, gap(name) in 40f..50f)
        assertTrue(gap("12 min left") > 400)
        compose.runOnIdle { look = look.copy(hand = Hand.LEFT) }
        compose.waitForIdle()
        assertEquals(before, read())
        assertTrue(gap("Mossly") > 400)
    }

    @Test fun theAlphabetFollowsTheHand() {
        show(listOf("apps"))
        val before = read()
        fun left() = compose.onNodeWithText("Daynest").fetchSemanticsNode().boundsInRoot.left
        assertEquals(44f, left())
        compose.runOnIdle { look = Look(hand = Hand.RIGHT) }
        compose.waitForIdle()
        assertEquals(before, read())
        assertEquals(44f, left())
        // The names end where the alphabet begins.
        assertTrue(gap("Daynest") in 90f..94f)
        compose.runOnIdle { look = Look(hand = Hand.LEFT) }
        compose.waitForIdle()
        assertEquals(before, read())
        assertEquals(92f, left())
    }

    @Test fun theAlphabetStillJumpsFromTheLeftEdge() {
        look = Look(hand = Hand.LEFT)
        val many = ('A'..'Z').flatMap { c -> List(4) { App("example.$c$it", "$c$it") } }
        compose.setContent { LookTheme(look) { Launcher(many, rules, look, now, null, actions, 0, listOf("apps")) } }
        compose.onNodeWithText("Z3").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(56f, height * .88f)) }
        compose.onNodeWithText("Z3").assertIsDisplayed()
    }

    @Test fun errandsFromTheSettingsSaveAndLeaveThePickers() {
        LookStore(app).save(Look(errands = listOf("chat@12")))
        var told = 0
        compose.setContent { SoloTheme { Page {
            ErrandsSettings(listOf(App("pay", "Pay"), App("park", "Park"))) { told++ }
            Picker(listOf(App("news", "News"), App("bank", "Bank")), Rules(errands = setOf("bank"))) {}
        } } }
        compose.onNodeWithText("Park").performClick()
        compose.runOnIdle {
            assertEquals(listOf("chat@12", "park"), LookStore(app).read().errands)
            assertEquals(1, told)
        }
        compose.onNodeWithText("News").assertExists()
        compose.onNodeWithText("Bank").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "de-w360dp-h640dp-xhdpi") fun nothingIsCutWithLargeTextInGerman() = large()
    @Test @Config(qualifiers = "da-w360dp-h640dp-xhdpi") fun nothingIsCutWithLargeTextInDanish() = large()
    @Test @Config(qualifiers = "fr-w360dp-h640dp-xhdpi") fun nothingIsCutWithLargeTextInFrench() = large()

    private fun large() {
        look = full
        var place by mutableStateOf("")
        compose.setContent { androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(2f, 2f)) {
            key(place) { LookTheme(look) { Place(place) } }
        } }
        for (hand in Hand.entries) for (next in places) {
            compose.runOnIdle {
                look = full.copy(hand = hand)
                place = next
            }
            compose.checkText("$next $hand")
            if (next == "front" && hand == Hand.RIGHT) shoot("stor-${app.resources.configuration.locales[0].language}")
        }
    }

    private val full get() = Look(errands = listOf(apps[7].id, apps[9].id), remember = true,
        note = "Køb mælk, hent pakken og ring til tandlægen om en ny tid til kontrol i næste uge, helst om formiddagen")
        .suggest(listOf("læs to sider i den bog, der har ligget på natbordet siden maj"))
    private val places = listOf("front", "apps", "folder:errands", "edit:errands", "look", "pause", "instead")

    @Composable
    private fun Place(place: String) = when (place) {
        "pause" -> Pause("Mossly", Rules(), 3, true, {}, instead = look.instead.first()) {}
        "instead" -> Page { InsteadSettings() }
        "look" -> Page { LookChoices(look, apps) {} }
        else -> Launcher(apps, rules, look, now, null, actions, 0, if (place == "front") emptyList() else listOf(place))
    }

    @Test @Config(qualifiers = "da-w412dp-h915dp-notnight-xxhdpi") fun pictures() {
        android.provider.Settings.System.putString(app.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        rules = rules.copy(favourites = listOf(2, 3, 5, 8).map { apps[it].id })
        var shot by mutableStateOf("" to "front")
        compose.setContent { key(shot) { LookTheme(look) { Place(shot.second) } } }
        for ((next, its) in shots) {
            compose.runOnIdle {
                look = its
                shot = next
            }
            compose.waitForIdle()
            shoot(next.first)
        }
    }

    private val shots get() = listOf(
        ("1-smaa-aerinder-forside" to "front") to Look(errands = full.errands),
        ("1-smaa-aerinder-aaben" to "folder:errands") to Look(errands = full.errands),
        ("2-husk" to "front") to Look(remember = true, note = "Ring til tandlægen før kl. 12"),
        ("2-husk-tom" to "front") to Look(remember = true),
        ("2-husk-skriv" to "note") to Look(remember = true, note = "Ring til tandlægen før kl. 12"),
        ("3-pause" to "pause") to Look().suggest(listOf("læs to sider")),
        ("4-hoejre-forside" to "front") to full.copy(hand = Hand.RIGHT, note = "Ring til tandlægen før kl. 12"),
        ("4-hoejre-alle-apps" to "apps") to Look(hand = Hand.RIGHT),
        ("4-venstre-alle-apps" to "apps") to Look(hand = Hand.LEFT),
        ("5-tilpas" to "look") to Look(remember = true, hand = Hand.RIGHT),
        ("5-pausen" to "instead") to Look(),
    )

    @Test fun anOlderCopyLeavesWhatItDoesNotKnow() {
        val here = Look(errands = listOf("example.bank"), instead = listOf("Read"), remember = true, note = "Milk", hand = Hand.LEFT)
        val old = JSONObject(Backup.write(Rules(), Look(scale = 120))).apply {
            getJSONObject("look").let { look -> listOf("errands", "instead", "remember", "note", "hand").forEach(look::remove) }
        }.toString()
        assertEquals(here.copy(scale = 120), Backup.read(old, Rules(), here)?.second)
    }

    @Test fun aFullLineKeepsItsEnd() {
        val full = "a".repeat(9) + "z"
        assertEquals(full, full.typed("b$full", 10))
        assertEquals(full, full.typed(full + "b", 10))
        assertEquals("b", full.typed("b", 10))
    }
}
