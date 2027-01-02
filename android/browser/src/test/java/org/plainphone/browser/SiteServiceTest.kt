// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRecord
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAccessibilityNodeInfo
import org.robolectric.shadows.ShadowAccessibilityRecord
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

private const val CHROME = "com.android.chrome"

/** A window as Android would hand it out, and a count of how often it was asked. */
private class Window(val id: Int, val pkg: String) {
    var shown: String? = null
    var typing = false
    var front = true
    var fetched = 0
    val root = node()
    val bar = node().apply { viewIdResourceName = "$pkg:id/url_bar" }
    val page = node().apply { text = "secret page text" }

    private fun node() = AccessibilityNodeInfo().also {
        it.packageName = pkg
        Shadow.extract<FakeNode>(it).window = this
    }
}

@Implements(AccessibilityNodeInfo::class)
internal class FakeNode : ShadowAccessibilityNodeInfo() {
    private var held: Any? = null
    var window: Any?
        get() = held
        set(value) { held = value }
    private val own get() = held as Window?

    @Implementation override fun getWindowId() = own?.id ?: -1
    @Implementation override fun refresh(): Boolean { own?.let { it.fetched++ }; return own?.front == true }
    @Implementation override fun getParent(): AccessibilityNodeInfo? = own?.let { w ->
        w.root.takeIf { Shadow.extract<FakeNode>(it) !== this }
    }
    @Implementation(minSdk = 33) fun getParent(@Suppress("UNUSED_PARAMETER") strategy: Int) = getParent()
    @Implementation fun findAccessibilityNodeInfosByViewId(id: String): List<AccessibilityNodeInfo> {
        val w = own ?: return emptyList()
        if (id != "${w.pkg}:id/url_bar") return emptyList()
        w.bar.text = w.shown
        w.bar.isFocused = w.typing
        return listOf(w.bar)
    }
}

@Implements(AccessibilityRecord::class)
internal class FakeRecord : ShadowAccessibilityRecord() {
    private var from: Any? = null
    var window: Any?
        get() = from
        set(value) { from = value }

    @Implementation override fun getSource(): AccessibilityNodeInfo? = (from as Window?)?.let { it.fetched++; it.page }
    @Implementation(minSdk = 33) fun getSource(@Suppress("UNUSED_PARAMETER") strategy: Int) = getSource()
    @Implementation fun getWindowId() = (from as Window?)?.id ?: -1
}

class FakeSolo : ContentProvider() {
    companion object {
        var picked = setOf<String>()
        var now = true
        var next = 0L
        var asked = 0
    }
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?) = Bundle().apply {
        asked++
        putBoolean("on", true)
        putBoolean("now", now)
        putLong("next", next)
        putStringArray("picked", picked.toTypedArray())
        putInt("seconds", 10)
        putInt("minutes", 5)
    }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}

/** With and without the calls that Android 13 added. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32, 35], shadows = [FakeNode::class, FakeRecord::class, FakeService::class])
class SiteServiceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val audio = app.getSystemService(AudioManager::class.java)!!
    private val service = Robolectric.buildService(SiteService::class.java).create()
    private val chrome = Window(1, CHROME).apply { shown = "instagram.com/reels" }

    @Before fun start() {
        SystemClock.setCurrentTimeMillis(1_000_000)
        Calls.blocked(true, -10_000)
        Calls.blocked(false, -10_000)
        Sites.known.forEach { Openings.open(it.name, 0, 0) }
        ReflectionHelpers.getField<MutableMap<String, Long>>(Openings, "switched").clear()
        FakeSolo.picked = setOf("com.instagram.android")
        FakeSolo.now = true
        FakeSolo.next = 0
        FakeSolo.asked = 0
        Robolectric.buildContentProvider(FakeSolo::class.java).create("org.plainphone.solo.rules")
        Choices(app).consent = true
        ReflectionHelpers.callInstanceMethod<Unit>(service.get(), "onServiceConnected")
    }

    @After fun stop() {
        service.destroy()
        PauseActivity.request = null
    }

    private fun pass(millis: Long) = ShadowLooper.idleMainLooper(millis, TimeUnit.MILLISECONDS)

    private fun event(window: Window, pkg: String = window.pkg) {
        val event = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
        event.packageName = pkg
        Shadow.extract<FakeRecord>(event).window = window
        service.get().onAccessibilityEvent(event)
    }

    private fun see(window: Window = chrome) {
        event(window)
        pass(200)
    }

    private fun paused(): Boolean {
        val started = shadowOf(app).nextStartedActivity ?: return false
        assertEquals(PauseActivity::class.java.name, started.component?.className)
        assertNull("one pause at a time", shadowOf(app).nextStartedActivity)
        return true
    }

    private fun showPause() = Robolectric.buildActivity(PauseActivity::class.java).setup()

    @Test fun aChosenSiteGetsAPause() {
        see()
        assertTrue(paused())
        assertEquals("Instagram", PauseActivity.request?.site)
        assertTrue(chrome.fetched > 0)
    }

    @Test fun nothingIsReadBeforeYesOrAfterNo() {
        for (answer in listOf(null, false)) {
            Choices(app).consent = answer
            see()
            assertEquals(0, chrome.fetched)
            assertFalse(paused())
        }
        Choices(app).consent = true
        event(chrome)
        Choices(app).consent = false
        val before = chrome.fetched
        pass(200)
        assertEquals(before, chrome.fetched)
        assertFalse(paused())
        assertEquals(0, FakeSolo.asked)
    }

    @Test fun otherAppsAreNotFetched() {
        val other = Window(2, "com.example.bank").apply { shown = "instagram.com" }
        see(other)
        assertEquals(0, other.fetched)
        event(chrome)
        chrome.front = false
        pass(200)
        assertEquals(0, other.fetched)
        assertEquals(0, Shadow.extract<FakeService>(service.get()).frontAsked)
        assertFalse(paused())
    }

    @Test fun anAddressBeingTypedIsLeftAlone() {
        chrome.typing = true
        see()
        assertFalse(paused())
        assertEquals(0, FakeSolo.asked)
        chrome.typing = false
        see()
        assertTrue(paused())
    }

    @Test fun aBrowserChosenInSoloIsLeftToSolo() {
        FakeSolo.picked += CHROME
        see()
        assertEquals(1, FakeSolo.asked)
        assertFalse(paused())
    }

    @Test fun identificationNeverGetsAPause() {
        Choices(app).own = setOf("mitid.dk")
        chrome.shown = "www.mitid.dk/login"
        see()
        assertFalse(paused())
        assertEquals(0, FakeSolo.asked)
    }

    @Test fun theTwentySecondsEndWithoutABrowserEvent() {
        see()
        assertTrue(paused())
        Openings.switch("Instagram")
        see()
        assertFalse(paused())
        pass(19_000)
        assertFalse(paused())
        pass(1_500)
        assertTrue(paused())
        assertFalse(Openings.canSwitch("Instagram"))
    }

    @Test fun anOpenSiteIsNotAskedAboutAndIsPausedWhenTheTimeIsUp() {
        Openings.open("Instagram", 300_000)
        see()
        assertEquals(0, FakeSolo.asked)
        val before = chrome.fetched
        pass(299_000)
        assertEquals("no looking in between", before, chrome.fetched)
        assertFalse(paused())
        pass(1_500)
        assertTrue(paused())
    }

    @Test fun noPlannedPauseAfterLeavingTheBrowserOrTheSite() {
        Openings.open("Instagram", 20_000)
        see()
        chrome.front = false
        pass(60_000)
        assertFalse(paused())
        chrome.front = true
        Openings.open("Instagram", 20_000)
        see()
        chrome.shown = "dr.dk"
        see()
        val before = chrome.fetched
        pass(60_000)
        assertEquals(before, chrome.fetched)
        assertFalse(paused())
    }

    @Test fun aChosenTimeBeginsWithoutABrowserEvent() {
        FakeSolo.now = false
        FakeSolo.next = 60_000
        see()
        assertEquals(1, FakeSolo.asked)
        pass(55_000)
        assertEquals(1, FakeSolo.asked)
        FakeSolo.now = true
        pass(6_000)
        assertTrue(paused())
    }

    private fun voip(on: Boolean) = shadowOf(audio).setActivePlaybackConfigurationsFor(
        if (on) listOf(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build()) else emptyList(), true)

    @Test fun anInternetCallClosesThePauseWhichReturnsFiveSecondsAfter() {
        see()
        assertTrue(paused())
        val pause = showPause()
        assertFalse(pause.get().isFinishing)
        voip(true)
        pass(0)
        assertTrue(pause.get().isFinishing)
        pause.pause()
        see()
        assertFalse(paused())
        voip(false)
        pass(4_900)
        assertFalse(paused())
        pass(300)
        assertTrue(paused())
    }

    @Test fun aCallClosesThePause() {
        see()
        assertTrue(paused())
        val pause = showPause()
        audio.mode = AudioManager.MODE_IN_CALL
        pass(0)
        // Robolectric does not report a changed mode by itself.
        shadowOf(audio).setActivePlaybackConfigurationsFor(emptyList(), true)
        pass(0)
        assertTrue(pause.get().isFinishing)
        pause.pause()
    }

    @Test fun nothingHappensAfterTheServiceStops() {
        assertSame(service.get(), SiteService.running)
        event(chrome)
        service.get().onUnbind(Intent())
        val before = chrome.fetched
        pass(60_000)
        assertNull(SiteService.running)
        assertEquals(before, chrome.fetched)
        assertFalse(paused())
    }
}
