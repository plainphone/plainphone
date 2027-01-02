// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import androidx.compose.runtime.*
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.platform.LocalContext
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowUsageStatsManager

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

    @Test fun eightFavouritesStillGiveAnAnswerWhileSearching() {
        val eight = (1..8).map { "chosen$it" }
        val list = eight.map { App(it, "Chosen $it") } + App("maps", "Maps")
        compose.setContent { SoloTheme { Page { HomeSettings(list, Rules(favourites = eight), {}) } } }
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("maps")
        compose.onNode(hasText("Maps") and isToggleable()).assertExists().assertIsNotEnabled()
    }

    @Test fun useIsReadAgainWhenTheUserReturns() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (pkg in listOf("news.a", "news.b")) shadowOf(app.packageManager).run {
            val component = ComponentName(pkg, "Main")
            addActivityIfNotPresent(component)
            addIntentFilterForActivity(component, IntentFilter(launcher.action).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        var refresh by mutableIntStateOf(0)
        var list: List<App>? = null
        compose.setContent {
            // The access granted below belongs to the application context.
            CompositionLocalProvider(LocalContext provides app) { list = installedApps(refresh = refresh) }
        }
        fun used(pkg: String) = list?.find { it.pkg == pkg }?.used
        compose.waitUntil(10000) { used("news.b") == 0L }
        shadowOf(app.getSystemService(AppOpsManager::class.java)!!).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, AppOpsManager.MODE_ALLOWED)
        val now = System.currentTimeMillis()
        shadowOf(app.getSystemService(UsageStatsManager::class.java)!!).addUsageStats(UsageStatsManager.INTERVAL_BEST,
            ShadowUsageStatsManager.UsageStatsBuilder.newBuilder().setPackageName("news.b")
                .setFirstTimeStamp(now - 60_000).setLastTimeStamp(now).setTotalTimeInForeground(5000).build())
        compose.runOnIdle { refresh++ }
        compose.waitUntil(10000) { used("news.b") == 5000L }
        assertEquals(0L, used("news.a"))
    }

    @Test fun enterNeverOpensAGuess() {
        var opened = ""
        compose.setContent {
            SoloTheme { HomeScreen(apps, emptyList(), LocalDateTime.now(), null, { opened = it.pkg }, {}) }
        }
        compose.onNode(hasSetTextAction()).performTextInput("instgram")
        compose.onNodeWithText("Instagram").assertExists()
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals("", opened)
        compose.onNode(hasSetTextAction()).performTextReplacement("instagram")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals("com.instagram.android", opened)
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
