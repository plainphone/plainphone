// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class SearchTest {
    @get:Rule val compose = createComposeRule()

    private val apps = listOf(
        App("bank", "Bank", used = 10), App("calendar", "Google Calendar", used = 50),
        App("instant", "Instant Notes", used = 900), App("com.instagram.android", "Instagram", used = 5),
        App("maps", "Maps", used = 70), App("com.google.android.youtube", "YouTube"),
        App("train", "Rejseplanen", used = 30), App("read", "Læs højt", used = 1),
    )
    private fun names(query: String) = apps.search(query).map { it.name }

    @Test fun oneLetterFindsStartsOfWordsWithSocialAndMostUsedFirst() {
        assertEquals(listOf("Instagram", "Instant Notes"), names("i"))
        assertEquals(listOf("Google Calendar"), names("c"))
        assertEquals(listOf("Instagram", "Instant Notes"), names("inst"))
    }

    @Test fun findsWordsAndLettersInsideTheName() {
        assertEquals(listOf("Google Calendar"), names("cal"))
        assertEquals(listOf("Rejseplanen"), names("plan"))
        assertEquals(listOf("YouTube"), names("you tube"))
        assertEquals(listOf("YouTube"), names("tube"))
    }

    @Test fun toleratesSmallSlips() {
        for (slip in listOf("instgram", "inatagram", "isntagram", "instagrm", "Instagran")) {
            assertEquals(slip, listOf("Instagram"), names(slip))
        }
        assertEquals(listOf("YouTube"), names("yuotube"))
        assertEquals(listOf("Rejseplanen"), names("rejsplan"))
    }

    @Test fun shortOrDifferentTextDoesNotGuess() {
        assertEquals(emptyList<String>(), names("mxp"))
        assertEquals(emptyList<String>(), names("weather"))
        assertEquals(emptyList<String>(), names("  "))
        assertEquals(emptyList<String>(), names("!?"))
    }

    @Test fun nordicLettersMatchWithAndWithoutMarks() {
        assertEquals(listOf("Læs højt"), names("læs"))
        assertEquals(listOf("Læs højt"), names("hojt"))
        assertEquals(listOf("Læs højt"), names("HØJ"))
    }

    @Test fun pickerSuggestsWhileTypingAndOneTapChooses() {
        var rules by mutableStateOf(Rules(picked = setOf("bank")))
        compose.setContent { SoloTheme { Page { Picker(apps, rules, { rules = it }) } } }
        compose.onNodeWithText("Other apps").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("instg")
        compose.onNodeWithText("Other apps").assertDoesNotExist()
        compose.onNodeWithText("Maps").assertDoesNotExist()
        compose.onNode(hasText("Instagram") and isToggleable()).assertIsOff().performClick().assertIsOn()
        assertEquals(setOf("bank", "com.instagram.android"), rules.picked)
    }

    @Test fun pickerSaysWhenNothingMatchesAndNeverOffersProtectedApps() {
        compose.setContent {
            SoloTheme { Page { Picker(listOf(App("dialer", "Phone", essential = true), App("maps", "Maps")), Rules(), {}) } }
        }
        compose.onNode(hasSetTextAction()).performTextInput("phone")
        compose.onNodeWithText("No apps match.").assertExists()
        compose.onNode(hasText("Phone") and isToggleable()).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasText("Maps") and isToggleable()).assertExists()
    }

    @Test fun favouritesCanBeSearched() {
        var rules by mutableStateOf(Rules())
        compose.setContent { SoloTheme { Page { HomeSettings(apps, rules, { rules = it }) } } }
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("calndar")
        compose.onNode(hasText("Google Calendar") and isToggleable()).performScrollTo().performClick()
        assertEquals(listOf("calendar"), rules.favourites)
    }

    @Test fun homeSuggestsInOrderAndOneTapOpens() {
        var opened = ""
        compose.setContent {
            SoloTheme { HomeScreen(apps, emptyList(), LocalDateTime.now(), null, { opened = it.pkg }, {}) }
        }
        compose.onNode(hasSetTextAction()).performTextInput("i")
        val social = compose.onNodeWithText("Instagram").fetchSemanticsNode().boundsInRoot.top
        assertTrue(social < compose.onNodeWithText("Instant Notes").fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("Instagram").performClick()
        assertEquals("com.instagram.android", opened)
    }
}
