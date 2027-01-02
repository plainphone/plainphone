// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.browser

data class Site(val name: String, val domains: List<String>, val apps: Set<String> = emptySet(), val social: Boolean = true)

object Sites {
    /** Apps that can be chosen in Plainphone Solo, and the websites that belong to them. */
    val known = listOf(
        Site("Facebook", listOf("facebook.com", "fb.com", "fb.watch"), setOf("com.facebook.katana", "com.facebook.lite")),
        Site("Instagram", listOf("instagram.com"), setOf("com.instagram.android")),
        Site("Threads", listOf("threads.com", "threads.net"), setOf("com.instagram.barcelona")),
        Site("TikTok", listOf("tiktok.com"), setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
        Site("Snapchat", listOf("snapchat.com"), setOf("com.snapchat.android")),
        Site("X", listOf("x.com", "twitter.com"), setOf("com.twitter.android")),
        Site("Reddit", listOf("reddit.com", "redd.it"), setOf("com.reddit.frontpage")),
        Site("LinkedIn", listOf("linkedin.com", "lnkd.in"), setOf("com.linkedin.android")),
        Site("Pinterest", listOf("pinterest.com", "pinterest.dk", "pinterest.co.uk", "pinterest.de", "pinterest.fr",
            "pinterest.se", "pin.it"), setOf("com.pinterest")),
        Site("Tumblr", listOf("tumblr.com"), setOf("com.tumblr")),
        Site("BeReal", listOf("bereal.com", "bere.al"), setOf("com.bereal.ft")),
        Site("Bluesky", listOf("bsky.app"), setOf("xyz.blueskyweb.app")),
        Site("YouTube", listOf("youtube.com", "youtu.be"), setOf("com.google.android.youtube")),
        Site("Twitch", listOf("twitch.tv"), setOf("tv.twitch.android.app"), social = false),
        Site("9GAG", listOf("9gag.com"), setOf("com.ninegag.android.app"), social = false),
        Site("Imgur", listOf("imgur.com"), social = false),
        Site("Netflix", listOf("netflix.com"), setOf("com.netflix.mediaclient"), social = false),
    )

    /** The sites to pause: those of the apps chosen in Solo, and the addresses added here. */
    fun paused(picked: Set<String>, own: Set<String>): List<Site> {
        val fromApps = known.filter { it.chosen(picked, own) }
        val covered = fromApps.flatMap { it.domains }.toSet()
        return fromApps + (own - covered).sorted().map { Site(it, listOf(it), social = false) }
    }

    /** The site at this address, if it is one that can have a pause. */
    fun at(host: String, own: Set<String>): Site? =
        if (neverPause(host)) null else paused(known.flatMap { it.apps }.toSet(), own).find { it.covers(host) }

    /** Public services, identification, banks and payment. They never get a pause, whatever is on the list. */
    private val never = Site("", listOf(
        "mitid.dk", "nemlog-in.dk", "nemid.nu", "borger.dk", "digitalpost.dk", "e-boks.com", "e-boks.dk", "mit.dk",
        "skat.dk", "virk.dk", "sundhed.dk", "politi.dk", "minretssag.dk",
        "danskebank.dk", "danskebank.com", "nordea.dk", "nordea.com", "jyskebank.dk", "sydbank.dk", "nykredit.dk",
        "al-bank.dk", "lunar.app", "lunar.dk", "spks.dk", "sparnord.dk", "sparkassendanmark.dk", "sparkron.dk",
        "vestjyskbank.dk", "landbobanken.dk", "middelfartsparekasse.dk", "djurslandsbank.dk", "skjernbank.dk",
        "lollandsbank.dk", "moensbank.dk", "kreditbanken.dk", "fynskebank.dk", "merkur.dk", "basisbank.dk",
        "handelsbanken.dk", "saxobank.com", "home.saxo", "portalbank.dk", "revolut.com", "wise.com",
        "mobilepay.dk", "mobilepay.com", "vippsmobilepay.com", "betaling.dk", "betalingsservice.dk", "nets.eu", "nets.dk",
        "dankort.dk", "quickpay.net", "epay.dk", "onpay.io", "paypal.com", "klarna.com", "stripe.com",
    ))
    fun neverPause(host: String) = never.covers(host)
}

/** Whether it belongs to an app chosen in Solo, or was added here. */
fun Site.chosen(picked: Set<String>, own: Set<String>) = apps.any { it in picked } || domains.any { it in own }

fun Site.covers(host: String) = domains.any { host == it || host.endsWith(".$it") }

private val address = Regex("""^(?:[a-z][a-z0-9+.-]*://)?(?:[^/?#\s@]*@)?([^/?#\s:]+)""")
private val label = Regex("""[\p{L}\p{N}](?:[\p{L}\p{N}-]{0,61}[\p{L}\p{N}])?""")

/** The host in what a browser shows in its address bar, or null for searches and internal pages. */
fun host(shown: String): String? {
    val text = shown.trim().trimStart('\u200e', '\u200f').lowercase()
    if (text.startsWith("about:") || text.startsWith("chrome:") || text.startsWith("file:") || text.startsWith("data:")) return null
    // Firefox adds a spoken hint after the address, so what follows a space is ignored.
    val host = address.find(text)?.groupValues?.get(1)?.trimEnd('.', ',') ?: return null
    val parts = host.split('.')
    if (parts.size < 2 || host.length > 253 || parts.any { !label.matches(it) }) return null
    return host
}

/** An address typed by the user, reduced to the part that is compared. */
fun typedSite(text: String): String? {
    val clean = text.trim()
    if (clean.any { it.isWhitespace() }) return null
    val host = host(clean)?.removePrefix("www.") ?: return null
    if (host.split('.').last().all { it.isDigit() }) return null
    return host.takeIf { '.' in it && !publicSuffix.matches(it) && !Sites.neverPause(it) }
}

/** Endings such as co.uk that are shared by many websites. */
private val publicSuffix = Regex(
    """(?:com?|net|org|gov|edu|ac|or|ne)\.[a-z]{2}|(?:me|ltd|plc|sch|nhs)\.uk|(?:go|gr|ad|ed|lg)\.jp|(?:go|re|pe)\.kr|(?:gouv|asso)\.fr""",
)
