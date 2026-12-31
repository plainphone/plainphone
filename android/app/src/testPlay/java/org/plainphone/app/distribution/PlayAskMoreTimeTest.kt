// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.R
import org.plainphone.app.light.BlockedActivity
import org.plainphone.app.light.BlockedScreen
import org.plainphone.app.time.MoreTime
import org.plainphone.app.ui.PlainphoneTheme
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The stop screen without a yes to sharing app data: asking for one app says that its name is sent before
 * anything can be, in every language, on a small screen with large text. Screenshots in
 * `build/screenshots/play-more-time-*.png`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayAskMoreTimeTest(private val language: String, private val large: Boolean) {
    @get:Rule
    val compose = createComposeRule()

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

    @Test fun theNameIsOnlySentWithAYesToTheText() {
        RuntimeEnvironment.setQualifiers(if (large) "+$language-w320dp-h480dp-xhdpi" else "+$language-w393dp-h852dp-xxhdpi")
        var state by mutableStateOf<MoreTime.Ui>(MoreTime.Ui.OfferNamingApp)
        val sent = mutableListOf<String>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, if (large) 2f else 1f)) {
                PlainphoneTheme {
                    BlockedScreen(
                        BlockedActivity.Reason.TIME_USED_UP, "Example app", {}, {}, {}, ask = state,
                        onAsk = { state = MoreTime.Ui.ComposingNamingApp },
                        onCancelAsk = { state = MoreTime.Ui.OfferNamingApp },
                        onSendAsk = { sent += it; state = MoreTime.Ui.Saved },
                    )
                }
            }
        }
        val body = compose.onNodeWithText(text(R.string.app_data_more_time_body))
        val agree = compose.onNodeWithText(text(R.string.app_data_more_time_agree))
        compose.onNodeWithText(text(R.string.more_time_ask)).performScrollTo().performClick()
        body.performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.more_time_send)).assertDoesNotExist()
        // The screen names the button that is the yes, and the way out sends nothing.
        assertThat(text(R.string.app_data_more_time_body)).contains(text(R.string.app_data_more_time_agree))
        save()
        compose.onNodeWithText(text(R.string.disclosure_not_now)).performScrollTo().assertIsDisplayed().performClick()
        body.assertDoesNotExist()
        assertThat(sent).isEmpty()

        compose.onNodeWithText(text(R.string.more_time_ask)).performScrollTo().performClick()
        val reason = compose.onNodeWithText(text(R.string.more_time_reason_hint))
        reason.performScrollTo().performTextInput("Made up")
        // The keyboard's own button is not a yes.
        compose.onNodeWithText("Made up").performImeAction()
        assertThat(sent).isEmpty()
        agree.performScrollTo().assertIsDisplayed().performClick()
        assertThat(sent).containsExactly("Made up")
    }

    private fun save() {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "play-more-time-$language${if (large) "-large" else ""}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-large={1}")
        fun cases(): List<Array<Any>> = listOf("en", "da", "sv", "nb", "de", "fr").flatMap { l -> listOf(false, true).map { arrayOf<Any>(l, it) } }
    }
}
