// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class SitesTest {
    private fun pausedFor(shown: String, picked: Set<String> = emptySet(), own: Set<String> = emptySet()) =
        host(shown)?.let { h -> Sites.paused(picked, own).find { it.covers(h) }?.name }

    @Test fun readsTheHostFromWhatBrowsersShow() {
        for ((shown, expected) in listOf(
            "example.com/login" to "example.com", "https://m.youtube.com/watch?v=1" to "m.youtube.com",
            "example.com/login. Search or enter address" to "example.com",
            "example.com. Search or enter address" to "example.com", "Example.COM:8443/a" to "example.com",
            "https://instagram.com@evil.example/x" to "evil.example", "borger.dk#top" to "borger.dk",
            "rødgrød.dk/opskrift" to "rødgrød.dk",
        )) assertEquals(shown, expected, host(shown))
        for (none in listOf("", "Search or enter address", "about:blank", "chrome://newtab", "localhost", "instagram", "a..b"))
            assertNull(none, host(none))
    }

    @Test fun anAppChosenInSoloAlsoCoversItsWebsite() {
        val picked = setOf("com.instagram.android", "com.facebook.katana")
        for (shown in listOf("instagram.com", "www.instagram.com/reels/", "m.facebook.com/home", "fb.watch/abc"))
            assertNotNull(shown, pausedFor(shown, picked))
        for (shown in listOf("youtube.com", "notinstagram.com", "instagram.com.example.org", "danskebank.dk", "mitid.dk",
            "example.org/instagram.com", "example.org/?u=https://instagram.com"))
            assertNull(shown, pausedFor(shown, picked))
    }

    @Test fun ownAddressesCoverTheirSubdomainsOnly() {
        assertEquals("ekstrabladet.dk", pausedFor("https://sport.ekstrabladet.dk/a", own = setOf("ekstrabladet.dk")))
        assertNull(pausedFor("blad.dk", own = setOf("ekstrabladet.dk")))
        assertEquals("X", pausedFor("twitter.com/home", own = setOf("x.com")))
        assertNull(pausedFor("netflix.com", own = setOf("x.com")))
    }

    @Test fun typedAddressesAreReducedAndChecked() {
        assertEquals("dr.dk", typedSite(" https://www.dr.dk/nyheder?x=1 "))
        assertEquals("sport.dr.dk", typedSite("sport.dr.dk"))
        for (bad in listOf("dr", "dr dk", "", "www.dk ", "192.168.1.1", "-a.dk")) {
            if (bad == "www.dk ") assertNull(bad, typedSite(bad)) else assertNull(bad, typedSite(bad))
        }
    }

    @Test fun banksPublicServicesAndSharedEndingsCannotBeAdded() {
        val never = listOf("mitid.dk", "www.nemlog-in.dk", "https://post.borger.dk/a", "skat.dk", "sundhed.dk", "e-boks.com",
            "e-boks.dk", "danskebank.dk", "netbank.nordea.dk", "jyskebank.dk", "sydbank.dk", "nykredit.dk", "al-bank.dk",
            "lunar.app", "spks.dk", "mit.sparnord.dk", "mobilepay.dk", "betaling.dk")
        for (shown in never) {
            assertNull(shown, typedSite(shown))
            val host = requireNotNull(host(shown))
            assertNull(shown, Sites.at(host, setOf(host, host.substringAfter('.'))))
        }
        for (shared in listOf("co.uk", "www.co.uk", "com.au", "co.jp", "org.uk", "gouv.fr")) assertNull(shared, typedSite(shared))
        for (fine in listOf("bbc.co.uk", "abc.net.au", "notmitid.dk", "mitid.dk.example.com", "t.co"))
            assertEquals(fine, typedSite(fine))
    }

    @Test fun goingElsewhereIsNotOfferedAgainRightAway() {
        assertTrue(Openings.canSwitch("Tumblr", 1000))
        Openings.switch("Tumblr", 1000)
        assertEquals(20_000, Openings.left("Tumblr", 1000))
        assertFalse(Openings.canSwitch("Tumblr", 21_000))
        assertTrue(Openings.canSwitch("Imgur", 21_000))
        assertTrue(Openings.canSwitch("Tumblr", 601_000))
    }

    @Test fun callsKeepFiveQuietSeconds() {
        assertTrue(Calls.blocked(true, 1000))
        assertTrue(Calls.blocked(false, 9000))
        assertEquals(5000, Calls.quietLeft(9000))
        assertTrue(Calls.blocked(false, 13_999))
        assertFalse(Calls.blocked(false, 14_000))
    }

    @Test fun openingsEnd() {
        Openings.open("X", 1000, now = 5000)
        assertEquals(1, Openings.left("X", 5999))
        assertEquals(0, Openings.left("X", 6000))
        assertTrue(Openings.left("Instagram", 5500) <= 0)
    }

    private fun xml(file: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(file)).documentElement

    @Test fun asksForNothingAndListensToFourBrowsersOnly() {
        val manifest = xml(requireNotNull(System.getProperty("browser.manifest")))
        assertEquals(0, manifest.getElementsByTagName("uses-permission").length)
        assertEquals(0, manifest.getElementsByTagName("uses-permission-sdk-23").length)
        val app = manifest.getElementsByTagName("application").item(0) as Element
        assertEquals("false", app.getAttribute("android:allowBackup"))
        val service = xml("src/main/res/xml/site_service.xml")
        assertEquals(Browsers.all, service.getAttribute("android:packageNames").split(',').toSet())
        assertEquals(4, Browsers.all.size)
        assertFalse(service.hasAttribute("android:isAccessibilityTool"))
        assertEquals("flagReportViewIds", service.getAttribute("android:accessibilityFlags"))
        for (off in listOf("canPerformGestures", "canTakeScreenshot", "canRequestFilterKeyEvents", "canRequestTouchExplorationMode"))
            assertFalse(off, service.hasAttribute("android:$off"))
    }

    @Test fun nothingIsLoggedOrSent() {
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach {
            assertFalse(it.name, it.readText().contains(Regex("""\bLog\.|println|URL\(|HttpURL|Socket|FileOutputStream""")))
        }
    }

    @Test fun danishHasEveryText() {
        fun texts(dir: String) = xml("src/main/res/$dir/strings.xml").getElementsByTagName("*").let { all ->
            (0 until all.length).map { all.item(it) as Element }.filter { it.tagName in listOf("string", "item") }.associate {
                val name = it.getAttribute("name").ifEmpty { (it.parentNode as Element).getAttribute("name") + it.getAttribute("quantity") }
                name to Regex("%[0-9]\\$[ds]").findAll(it.textContent).map { m -> m.value }.toList()
            }
        }
        assertEquals(texts("values"), texts("values-da"))
    }
}
