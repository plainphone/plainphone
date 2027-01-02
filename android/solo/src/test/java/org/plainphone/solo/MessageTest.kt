// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo

import android.content.Intent
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.solo.ui.mailIntent
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MessageTest {
    @Test fun composeOnlyAndKeepSpecialCharacters() {
        for (idea in listOf(true, false)) {
            val text = "æøå & ? #\nAndroid"
            val intent = mailIntent(idea, text)
            assertEquals(Intent.ACTION_SENDTO, intent.action)
            assertTrue(intent.dataString!!.startsWith("mailto:support@plainphone.org?"))
            val query = Uri.parse("https://example.org/?" + intent.dataString!!.substringAfter('?'))
            assertEquals(if (idea) "Plainphone: idea" else "Plainphone: bug", query.getQueryParameter("subject"))
            assertEquals(text, query.getQueryParameter("body"))
        }
    }
}
