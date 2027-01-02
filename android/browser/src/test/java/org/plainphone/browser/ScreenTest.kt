// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAccessibilityService
import org.robolectric.util.ReflectionHelpers

@Implements(AccessibilityService::class)
internal class FakeService : ShadowAccessibilityService() {
    var disabled = 0
    @Implementation fun disableSelf() { disabled++ }

    /** The front window can belong to any app, so nothing may ask for it. */
    var frontAsked = 0
    @Implementation override fun getRootInActiveWindow(): AccessibilityNodeInfo? { frontAsked++; return null }
    @Implementation(minSdk = 33) fun getRootInActiveWindow(@Suppress("UNUSED_PARAMETER") strategy: Int) = getRootInActiveWindow()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w393dp-h852dp-xhdpi")
class ScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val solo = Solo(true, true, setOf("com.instagram.android"), 5, 10, false)

    private fun home(solo: Solo? = this.solo, consent: Boolean = true, running: Boolean = false, own: Set<String> = emptySet(),
                     off: () -> Unit = {}, settings: () -> Unit = {}, read: (Set<String>) -> Unit = {}) {
        compose.setContent {
            var list by remember { mutableStateOf(own) }
            BrowserTheme { Home(solo, list, consent, running, { list = it; read(it) }, {}, off, settings) }
        }
    }

    @Before fun forgetCalls() {
        Calls.blocked(true, -10_000)
        Calls.blocked(false, -10_000)
    }

    @Test fun consentComesFirstAndNoIsRemembered() {
        compose.setContent { BrowserTheme { Screen() } }
        compose.onNodeWithText("May this app read the address in your browser?").assertExists()
        assertNull(Choices(context).consent)
        compose.onNodeWithText("No thanks").performScrollTo().performClick()
        assertEquals(false, Choices(context).consent)
        compose.onNodeWithText("You said no, so nothing is read.").assertExists()
        compose.onNodeWithText("Turn on").assertDoesNotExist()
        compose.onNodeWithText("Read it again").performClick()
        compose.onNodeWithText("Yes, allow it").performScrollTo().performClick()
        assertEquals(true, Choices(context).consent)
    }

    @Test fun turningOnExplainsBanksBeforeSettings() {
        var opened = false
        home(settings = { opened = true })
        compose.onNodeWithText("Turn on").performClick()
        compose.onNodeWithText("Some bank apps", substring = true).assertExists()
        assertFalse(opened)
        compose.onNodeWithText("Open accessibility settings").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test fun oneButtonTurnsItOff() {
        var off = false
        home(running = true, off = { off = true })
        compose.onNodeWithText("On").assertExists()
        compose.onNodeWithText("Turn off").performClick()
        assertTrue(off)
    }

    @Test @Config(shadows = [FakeService::class])
    fun turnOffDisablesTheServiceButReadingDoesNot() {
        Choices(context).consent = true
        val service = Robolectric.buildService(SiteService::class.java).create()
        ReflectionHelpers.callInstanceMethod<Unit>(service.get(), "onServiceConnected")
        val shadow = Shadow.extract<FakeService>(service.get())
        compose.setContent { BrowserTheme { Screen() } }
        compose.onNodeWithText("What the app reads").performScrollTo().performClick()
        compose.onNodeWithText("Back").performScrollTo().performClick()
        assertEquals(0, shadow.disabled)
        compose.onNodeWithText("Turn off").performScrollTo().performClick()
        assertEquals(1, shadow.disabled)
        assertEquals(true, Choices(context).consent)
        service.destroy()
    }

    @Test fun goingElsewhereIsNotAlwaysOffered() {
        var again by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { BrowserTheme { Pause("Instagram", solo, true, {}, if (again) null else ({})) {} } }
        compose.onNodeWithText("Go to another page (20 seconds)").assertExists()
        again = true
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Go to another page (20 seconds)").assertDoesNotExist()
        compose.onNodeWithText("Not now").assertExists()
    }

    @Test fun choicesFromSoloAreShownButNotChangedHere() {
        home()
        compose.onNode(hasText("Instagram") and isToggleable()).performScrollTo().assertIsOn().assertIsNotEnabled()
        compose.onNode(hasText("TikTok") and isToggleable()).performScrollTo().assertIsOff().assertIsEnabled()
    }

    @Test fun sitesAreSuggestedAndOwnAddressesAdded() {
        var own = emptySet<String>()
        home(read = { own = it })
        val field = compose.onNode(hasSetTextAction())
        field.performScrollTo().performTextInput("twich")
        compose.onNode(hasText("Twitch") and isToggleable()).performScrollTo().performClick()
        assertEquals(setOf("twitch.tv"), own)
        field.performTextReplacement("https://www.ekstrabladet.dk/sport")
        compose.onNodeWithText("Add ekstrabladet.dk").performScrollTo().performClick()
        assertEquals(setOf("twitch.tv", "ekstrabladet.dk"), own)
        compose.onNode(hasText("ekstrabladet.dk") and isToggleable()).performScrollTo().assertIsOn().performClick()
        assertEquals(setOf("twitch.tv"), own)
    }

    @Test fun missingSoloIsExplained() {
        home(solo = null)
        compose.onNodeWithText("Needs Plainphone Launcher 0.1.5 or later on this phone.").assertExists()
        assertNull(Solo.read(context))
    }

    @Test fun neverSaysOnWithoutSolo() {
        home(solo = null, running = true)
        compose.onNodeWithText("Off").assertExists()
        compose.onNodeWithText("On").assertDoesNotExist()
        compose.onNodeWithText("Turn off").assertExists()
    }

    @Test fun readingWhatTheAppReadsChangesNothing() {
        Choices(context).consent = true
        compose.setContent { BrowserTheme { Screen() } }
        compose.onNodeWithText("What the app reads").performScrollTo().performClick()
        compose.onNodeWithText("address bar", substring = true).assertExists()
        compose.onNodeWithText("Yes, allow it").assertDoesNotExist()
        assertEquals(true, Choices(context).consent)
        compose.onNodeWithText("Back").performScrollTo().performClick()
        compose.onNodeWithText("Turn on").assertExists()
    }

    @Test fun aBankIsRefusedWithAReason() {
        var own = emptySet<String>()
        home(read = { own = it })
        compose.onNode(hasSetTextAction()).performScrollTo().performTextInput("www.danskebank.dk")
        compose.onNodeWithText("This website never gets a pause.").performScrollTo().assertExists()
        compose.onNodeWithText("Add danskebank.dk").assertDoesNotExist()
        assertEquals(emptySet<String>(), own)
    }

    @Test fun pauseWaitsBeforeOpening() {
        compose.mainClock.autoAdvance = false
        var opened = false
        compose.setContent { BrowserTheme { Pause("Instagram", solo, true, {}, {}) { opened = true } } }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("Open in 5 s").assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(5100)
        compose.onNodeWithText("Open for 10 minutes").assertIsEnabled().performClick()
        assertTrue(opened)
    }

    @Test fun pauseStepsAsideForACall() {
        PauseActivity.request = PauseActivity.Request("Instagram", solo)
        val audio = context.getSystemService(AudioManager::class.java)!!
        audio.mode = AudioManager.MODE_RINGTONE
        val ringing = Robolectric.buildActivity(PauseActivity::class.java).setup()
        assertTrue(ringing.get().isFinishing)
        assertFalse(PauseActivity.showing)
        audio.mode = AudioManager.MODE_NORMAL
        PauseActivity.request = PauseActivity.Request("Instagram", solo)
        assertTrue(Robolectric.buildActivity(PauseActivity::class.java).setup().get().isFinishing)
        SystemClock.setCurrentTimeMillis(SystemClock.uptimeMillis() + 5000)
        PauseActivity.request = PauseActivity.Request("Instagram", solo)
        val quiet = Robolectric.buildActivity(PauseActivity::class.java).setup()
        assertFalse(quiet.get().isFinishing)
        assertTrue(PauseActivity.showing)
        quiet.pause()
        assertFalse(PauseActivity.showing)
        assertNull(shadowOf(quiet.get()).nextStartedActivity)
    }
}
