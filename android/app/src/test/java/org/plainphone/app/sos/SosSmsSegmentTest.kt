// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.sos

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The fallback SOS SMS fits one SMS in every language. One character outside the GSM alphabet, such as
 * a curly apostrophe, makes the whole SMS Unicode: 70 characters instead of 160, so it is split in two.
 * The languages come from the resource folders, so a new one is checked without a change here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SosSmsSegmentTest {
    private val languages = listOf("en") + File("src/main/res").listFiles().orEmpty()
        .filter { it.name.startsWith("values-") && File(it, "strings.xml").let { f -> f.exists() && "name=\"sos_sms_text\"" in f.readText() } }
        .map { it.name.removePrefix("values-") }.sorted()

    private fun phone(tag: String): Context {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
    }

    @Test
    fun `the SOS SMS is one GSM-7 segment in every language, with and without a position`() {
        assertThat(languages).containsAtLeast("en", "da", "sv", "nb", "de")
        // As long as a position gets: a Double with all its decimals.
        val positions = listOf(null, -55.67609712345678 to -122.41941550000001)
        for (tag in languages) for ((kind, trigger) in listOf("urgent" to "power", "urgent" to null, "help" to null)) for (position in positions) {
            val text = sosSmsText(phone(tag), "Kim", kind, trigger, null, position)
            assertWithMessage("$tag: characters outside GSM-7 in \"$text\"").that(outsideGsm7(text)).isEmpty()
            assertWithMessage("$tag: GSM-7 length of \"$text\"").that(gsm7Length(text)).isAtMost(160)
        }
    }

    @Test
    fun `the check can fail`() {
        assertThat(outsideGsm7("needs help, braucht Hilfe, behöver hjälp, Envoyé")).isEmpty()
        assertThat(outsideGsm7("a ’ “ ê ç")).containsExactly('’', '“', 'ê', 'ç')
        assertThat(gsm7Length("a[€")).isEqualTo(5)
    }

    private fun outsideGsm7(text: String) = text.filter { it !in BASIC && it !in EXTENDED }.toList()

    /** An extended character takes two places. */
    private fun gsm7Length(text: String) = text.length + text.count { it in EXTENDED }

    private companion object {
        /** The default alphabet and its extension table (3GPP TS 23.038, 6.2.1). */
        const val BASIC = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
            "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
        const val EXTENDED = "^{}\\[~]|€"
    }
}
