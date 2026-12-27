// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.AppOpsManager
import android.graphics.Bitmap
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.lang.ref.WeakReference
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.R
import org.plainphone.app.light.AppDataConsent
import org.plainphone.app.light.GuardService
import org.plainphone.app.light.HomeActivity
import org.plainphone.app.light.LightSetup
import org.plainphone.app.light.LightSetupActivity
import org.plainphone.app.light.Protections
import org.plainphone.app.light.SetupAudience
import org.plainphone.app.safety.SharingActivity
import org.plainphone.app.sync.PlainphoneApiReleaseTest.PairedStore
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAccessibilityService
import org.robolectric.shadows.ShadowRoleManager
import org.robolectric.shadows.ShadowVpnService
import org.robolectric.util.ReflectionHelpers

/**
 * The Play edition's setup: Child only, and a separate disclosure with an explicit yes before the
 * guard (accessibility) and location steps open Android's screens. Screenshots in
 * `app/build/screenshots/play-*.png`, light and dark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35], qualifiers = "en-w393dp-h852dp-xxhdpi",
    shadows = [PairedStore::class, PlayDisclosureUiTest.GuardShadow::class], instrumentedPackages = ["org.plainphone.app.sync"],
)
class PlayDisclosureUiTest {
    @get:Rule val compose = createAndroidComposeRule<LightSetupActivity>()
    private val activity get() = compose.activity

    private fun text(id: Int) = activity.getString(id)

    @Test fun setupOffersChildAndParentButNotMyself() = audience("light")

    @Test @Config(qualifiers = "+night") fun setupOffersChildAndParentButNotMyselfDark() = audience("dark")

    private fun audience(theme: String) {
        compose.onNodeWithText("Whose phone is this?").assertIsDisplayed()
        compose.onNodeWithText("Child").assertIsDisplayed()
        compose.onNodeWithText("Parent").assertIsDisplayed()
        compose.onNodeWithText("Myself").assertDoesNotExist()
        capture("play-audience-$theme")
        compose.onNodeWithText("Parent").performClick()
        compose.onNodeWithText("Open dashboard").assertIsDisplayed()
        compose.onNodeWithText("Want to use your own phone less? Set up Plainphone for yourself.").assertDoesNotExist()
    }

    @Test fun guardDisclosureComesBeforeAccessibilitySettings() = guard("light")

    @Test @Config(qualifiers = "+night") fun guardDisclosureComesBeforeAccessibilitySettingsDark() = guard("dark")

    private fun guard(theme: String) {
        compose.runOnIdle { readyUpTo(LightSetup.Step.GUARD) }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_guard_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.disclosure_guard_body)).assertIsDisplayed()
        capture("play-disclosure-guard-$theme")
        compose.runOnIdle { assertThat(shadowOf(activity).nextStartedActivityForResult).isNull() }

        // Not now: nothing opens, the step waits, and the disclosure can be read again.
        compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
        compose.onNodeWithText(text(R.string.disclosure_guard_declined)).assertIsDisplayed()
        capture("play-disclosure-guard-declined-$theme")
        compose.runOnIdle {
            assertThat(shadowOf(activity).nextStartedActivityForResult).isNull()
            assertThat(LightSetup.disclosureAgreed(activity, LightSetup.Step.GUARD)).isFalse()
            assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.GUARD)
        }
        compose.onNodeWithText(text(R.string.disclosure_read_again)).performClick()
        compose.onNodeWithText(text(R.string.disclosure_guard_body)).assertIsDisplayed()

        // Agree: only now does Android's accessibility list open.
        compose.onNodeWithText(text(R.string.disclosure_guard_agree)).performClick()
        compose.runOnIdle {
            assertThat(LightSetup.disclosureAgreed(activity, LightSetup.Step.GUARD)).isTrue()
            assertThat(shadowOf(activity).nextStartedActivityForResult.intent.action).isEqualTo(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
    }

    @Test @Config(qualifiers = "en-w320dp-h480dp-xhdpi", fontScale = 2f)
    fun guardDisclosureCanBeReadToTheEndOnASmallScreen() = readToTheEnd("en")

    /** The longest translation. */
    @Test @Config(qualifiers = "de-w320dp-h480dp-xhdpi", fontScale = 2f)
    fun guardDisclosureCanBeReadToTheEndOnASmallScreenGerman() = readToTheEnd("de")

    private fun readToTheEnd(language: String) {
        assertThat(activity.resources.configuration.fontScale).isEqualTo(2f)
        compose.runOnIdle { readyUpTo(LightSetup.Step.GUARD) }
        startChildSetup()
        val body = compose.onNodeWithText(text(R.string.disclosure_guard_body))
        val screen = compose.onNode(hasScrollAction())
        capture("play-disclosure-guard-small-$language-top")
        val range = { screen.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange] }
        assertThat(range().maxValue()).isGreaterThan(0f)
        repeat(40) { if (range().value() < range().maxValue()) screen.performTouchInput { swipeUp() } }
        compose.waitForIdle()
        capture("play-disclosure-guard-small-$language-end")
        // Unclipped, the last line ends inside the part that scrolls, above the buttons.
        val end = body.fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }
        assertThat(end).isAtMost(screen.fetchSemanticsNode().boundsInRoot.bottom)
        compose.onNodeWithText(text(R.string.disclosure_not_now)).assertIsFullyShown()
        compose.onNodeWithText(text(R.string.disclosure_guard_agree)).assertIsFullyShown().performClick()
        compose.runOnIdle {
            assertThat(shadowOf(activity).nextStartedActivityForResult.intent.action).isEqualTo(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
    }

    private fun SemanticsNodeInteraction.assertIsFullyShown() = apply {
        assertIsDisplayed()
        val node = fetchSemanticsNode()
        assertThat(node.boundsInRoot.height).isEqualTo(node.size.height.toFloat())
    }

    @Test fun aYesToTheOldGuardTextIsAskedAgainBeforeSettingsOpen() {
        compose.runOnIdle {
            readyUpTo(LightSetup.Step.GUARD)
            agreedToFirstText()
            assertThat(LightSetup.disclosureAgreed(activity, LightSetup.Step.GUARD)).isFalse()
        }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_guard_body)).assertIsDisplayed()
        compose.runOnIdle { assertThat(shadowOf(activity).nextStartedActivityForResult).isNull() }
    }

    @Test fun aPhoneWithTheGuardOnIsAskedAboutTheNewTextWithoutOpeningSettings() {
        compose.runOnIdle {
            readyUpTo(LightSetup.Step.GUARD)
            guardOn()
            agreedToFirstText()
            assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.GUARD)
        }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_guard_agree)).performClick()
        compose.runOnIdle {
            assertThat(shadowOf(activity).nextStartedActivityForResult).isNull()
            assertThat(LightSetup.disclosureAgreed(activity, LightSetup.Step.GUARD)).isTrue()
            assertThat(LightSetup.next(activity)).isNotEqualTo(LightSetup.Step.GUARD)
        }
    }

    @Test fun notNowOnAPhoneInUseSwitchesTheGuardOffAndLeadsBackToToday() {
        val guard = Robolectric.buildService(GuardService::class.java).create().get()
        compose.runOnIdle {
            phoneInUse()
            runningGuard(guard)
        }
        try {
            ActivityScenario.launch(LightSetupActivity::class.java).use { setup ->
                compose.onNodeWithText(text(R.string.disclosure_guard_body)).assertExists()
                assertThat(disabled(guard)).isEqualTo(0)
                compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
                compose.onNodeWithText(text(R.string.disclosure_guard_declined_off)).assertIsDisplayed()
                compose.onNodeWithText(text(R.string.disclosure_guard_declined)).assertDoesNotExist()
                compose.onNodeWithText(text(R.string.disclosure_read_again)).assertIsDisplayed()
                capture("play-disclosure-guard-declined-off")
                assertThat(disabled(guard)).isEqualTo(1)
                compose.onNodeWithText(text(R.string.disclosure_guard_back)).performClick()
                setup.onActivity {
                    assertThat(shadowOf(it).nextStartedActivity.component?.className).isEqualTo(HomeActivity::class.java.name)
                    assertThat(it.isFinishing).isTrue()
                    assertThat(LightSetup.disclosureAgreed(it, LightSetup.Step.GUARD)).isFalse()
                    // Android has not answered yet, but the parent is told the truth.
                    assertThat(accessibilityReported()).isFalse()
                }
            }
        } finally {
            runningGuard(null)
        }
    }

    @Test fun aYesToTheFirstTextDoesNotKeepTheGuardRunningAfterAnUpdate() {
        compose.runOnIdle {
            phoneInUse()
            assertThat(LightSetup.guardAllowed(activity)).isFalse()
            assertThat(accessibilityReported()).isFalse()
        }
        val afterUpdate = Robolectric.buildService(GuardService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Any?>(afterUpdate, "onServiceConnected")
        assertThat(disabled(afterUpdate)).isEqualTo(1)
        assertThat(GuardService.isConnected).isFalse()
    }

    @Test fun aDeclinedGuardSwitchesItselfOffWhenAndroidStartsItAgain() {
        compose.runOnIdle {
            phoneInUse()
            // Not running at the time of the answer, so it could not switch itself off then.
            LightSetup.declineDisclosure(activity, LightSetup.Step.GUARD)
        }
        val afterRestart = Robolectric.buildService(GuardService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Any?>(afterRestart, "onServiceConnected")
        assertThat(disabled(afterRestart)).isEqualTo(1)
        assertThat(GuardService.isConnected).isFalse()
        compose.runOnIdle {
            assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.GUARD)
            assertThat(accessibilityReported()).isFalse()
        }
    }

    @Test fun onANewPhoneTheGuardStaysOffUntilTheYes() {
        compose.runOnIdle {
            readyUpTo(LightSetup.Step.GUARD)
            assertThat(LightSetup.guardAllowed(activity)).isFalse()
            // Switched on in Android's settings, without having seen the disclosure.
            guardOn()
            assertThat(accessibilityReported()).isFalse()
            assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.GUARD)
        }
        val withoutYes = Robolectric.buildService(GuardService::class.java).create().get()
        ReflectionHelpers.callInstanceMethod<Any?>(withoutYes, "onServiceConnected")
        assertThat(disabled(withoutYes)).isEqualTo(1)
        assertThat(GuardService.isConnected).isFalse()
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_guard_agree)).performClick()
        compose.runOnIdle {
            assertThat(LightSetup.guardAllowed(activity)).isTrue()
            assertThat(accessibilityReported()).isTrue()
        }
    }

    @Test fun aPhoneInUseWithoutAnyYesIsAskedOnToday() {
        compose.runOnIdle {
            phoneInUse()
            // As after moving from the GitHub edition, which never asked.
            activity.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit().remove("disclosure_GUARD").commit()
            assertThat(LightSetup.guardAllowed(activity)).isFalse()
            assertThat(accessibilityReported()).isFalse()
        }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.onNodeWithText(text(R.string.disclosure_guard_updated)).assertExists()
            compose.onNodeWithText(text(R.string.disclosure_guard_off)).assertDoesNotExist()
        }
    }

    @Test fun readItOnTodayOpensTheTextAlsoWhenAnEarlierStepNeedsRepairing() {
        compose.runOnIdle {
            phoneInUse()
            Shadow.extract<ShadowRoleManager>(activity.getSystemService(RoleManager::class.java)).removeHeldRole(RoleManager.ROLE_DIALER)
            assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.PHONE)
        }
        var opened: Intent? = null
        ActivityScenario.launch(HomeActivity::class.java).use { today ->
            compose.onNodeWithText(text(R.string.disclosure_guard_updated_read)).performScrollTo().performClick()
            today.onActivity { opened = shadowOf(it).nextStartedActivity }
        }
        ActivityScenario.launch<LightSetupActivity>(opened!!).use {
            compose.onNodeWithText(text(R.string.disclosure_guard_body)).assertExists()
        }
    }

    @Test fun aLaterYesOpensAndroidsSettingsAndLetsTheGuardRun() {
        compose.runOnIdle {
            phoneInUse()
            LightSetup.declineDisclosure(activity, LightSetup.Step.GUARD)
            guardOff()
        }
        ActivityScenario.launch(HomeActivity::class.java).use { today ->
            compose.onNodeWithText(text(R.string.disclosure_guard_off)).assertExists()
            compose.onNodeWithText(text(R.string.disclosure_guard_updated)).assertDoesNotExist()
            capture("play-today-guard-off")
            compose.onNodeWithText(text(R.string.disclosure_guard_updated_read)).performScrollTo().performClick()
            today.onActivity {
                assertThat(shadowOf(it).nextStartedActivity.component?.className).isEqualTo(LightSetupActivity::class.java.name)
            }
        }
        ActivityScenario.launch(LightSetupActivity::class.java).use { setup ->
            compose.onNodeWithText(text(R.string.disclosure_guard_agree)).performClick()
            compose.waitForIdle()
            setup.onActivity {
                assertThat(shadowOf(it).nextStartedActivityForResult.intent.action).isEqualTo(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                assertThat(LightSetup.disclosureDeclined(it, LightSetup.Step.GUARD)).isFalse()
                assertThat(accessibilityReported()).isFalse()
                guardOn()
                assertThat(accessibilityReported()).isTrue()
                assertThat(LightSetup.next(it)).isNotEqualTo(LightSetup.Step.GUARD)
            }
        }
    }

    @Test fun notNowDuringSetupAlsoSwitchesTheGuardOff() {
        val guard = Robolectric.buildService(GuardService::class.java).create().get()
        compose.runOnIdle {
            readyUpTo(LightSetup.Step.GUARD)
            guardOn()
            runningGuard(guard)
        }
        try {
            startChildSetup()
            compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
            compose.onNodeWithText(text(R.string.disclosure_guard_declined)).assertIsDisplayed()
            compose.onNodeWithText(text(R.string.disclosure_guard_back)).assertDoesNotExist()
            compose.runOnIdle {
                assertThat(disabled(guard)).isEqualTo(1)
                assertThat(LightSetup.next(activity)).isEqualTo(LightSetup.Step.GUARD)
            }
        } finally {
            runningGuard(null)
        }
    }

    /** A phone set up with 0.1.22: the guard is on, with a yes to the first text. */
    private fun phoneInUse() {
        readyUpTo(LightSetup.Step.GUARD)
        guardOn()
        agreedToFirstText()
        LightSetup.saveProfile(activity, "child")
        LightSetup.markComplete(activity)
    }

    private fun accessibilityReported() = Protections.read(activity, null, needsUsageAccess = false).accessibility

    private fun runningGuard(service: GuardService?) {
        ReflectionHelpers.setStaticField(GuardService::class.java, "instance", service?.let { WeakReference(it) })
        ReflectionHelpers.setStaticField(GuardService::class.java, "isConnected", service != null)
    }

    private fun disabled(service: GuardService) = Shadow.extract<GuardShadow>(service).disabled

    @Implements(AccessibilityService::class)
    class GuardShadow : ShadowAccessibilityService() {
        var disabled = 0

        @Implementation fun disableSelf() {
            disabled++
        }
    }

    @Test fun todayPointsToTheNewTextUntilItIsAnswered() {
        compose.runOnIdle { phoneInUse() }
        ActivityScenario.launch(HomeActivity::class.java).use { today ->
            compose.onNodeWithText(text(R.string.disclosure_guard_updated)).assertExists()
            capture("play-today-new-disclosure")
            compose.onNodeWithText(text(R.string.disclosure_guard_updated_read)).performScrollTo().performClick()
            today.onActivity {
                assertThat(shadowOf(it).nextStartedActivity.component?.className).isEqualTo(LightSetupActivity::class.java.name)
            }
        }
        compose.runOnIdle { LightSetup.agreeToDisclosure(activity, LightSetup.Step.GUARD) }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.onNodeWithText(text(R.string.today_title)).assertExists()
            compose.onNodeWithText(text(R.string.disclosure_guard_updated)).assertDoesNotExist()
        }
    }

    /** What 0.1.22 stored for a yes to the first guard text. */
    private fun agreedToFirstText() {
        activity.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE)
            .edit().putBoolean("disclosure_GUARD", true).commit()
    }

    @Test fun appDataIsAskedBeforePairing() = appDataBeforePairing("light")

    @Test @Config(qualifiers = "+night") fun appDataIsAskedBeforePairingDark() = appDataBeforePairing("dark")

    private fun appDataBeforePairing(theme: String) {
        compose.runOnIdle { LightSetup.savePin(activity, "123456") }
        startChildSetup()
        compose.onNodeWithText(text(R.string.app_data_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.app_data_body)).assertExists()
        capture("play-app-data-$theme")
        compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
        // Setup goes on, and the answer stands.
        compose.onNodeWithText(text(R.string.app_data_title)).assertDoesNotExist()
        compose.runOnIdle {
            assertThat(AppDataConsent.shared(activity)).isFalse()
            assertThat(AppDataConsent.unanswered(activity)).isFalse()
        }
    }

    /** Large text on a small screen: the longest translation, with both answers in full. */
    @Test @Config(qualifiers = "de-w320dp-h480dp-xhdpi", fontScale = 2f)
    fun bothAppDataAnswersFitOnASmallScreenGerman() {
        compose.runOnIdle { LightSetup.savePin(activity, "123456") }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_not_now)).assertIsFullyShown()
        compose.onNodeWithText(text(R.string.app_data_agree)).assertIsFullyShown()
        capture("play-app-data-small-de")
    }

    @Test fun aPhoneInUseIsAskedAboutAppDataOnTodayAndCanChangeTheAnswer() {
        compose.runOnIdle {
            phoneInUse()
            // Set up with 0.1.22, which never asked.
            activity.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit()
                .remove("appDataVersion").remove("appDataShared").commit()
        }
        var opened: Intent? = null
        ActivityScenario.launch(HomeActivity::class.java).use { today ->
            compose.onNodeWithText(text(R.string.app_data_notice)).assertExists()
            capture("play-today-app-data")
            compose.onNodeWithText(text(R.string.app_data_read)).performScrollTo().performClick()
            today.onActivity { opened = shadowOf(it).nextStartedActivity }
        }
        ActivityScenario.launch<SharingActivity>(opened!!).use {
            compose.onNodeWithText(text(R.string.app_data_body)).assertExists()
            compose.onNodeWithText(text(R.string.app_data_agree)).performClick()
            compose.onNodeWithText(text(R.string.app_data_on)).assertExists()
            assertThat(AppDataConsent.shared(activity)).isTrue()
            capture("play-sharing-app-data-on")
            compose.onNodeWithText(text(R.string.app_data_stop)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.app_data_off)).assertExists()
            assertThat(AppDataConsent.shared(activity)).isFalse()
            capture("play-sharing-app-data-off")
            compose.onNodeWithText(text(R.string.app_data_read)).performScrollTo().performClick()
            compose.onNodeWithText(text(R.string.app_data_agree)).performClick()
            assertThat(AppDataConsent.shared(activity)).isTrue()
        }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.onNodeWithText(text(R.string.app_data_notice)).assertDoesNotExist()
        }
    }

    @Test fun locationDisclosureComesBeforeThePermissionDialog() = location("light")

    @Test @Config(qualifiers = "+night") fun locationDisclosureComesBeforeThePermissionDialogDark() = location("dark")

    private fun location(theme: String) {
        compose.runOnIdle { readyUpTo(LightSetup.Step.LOCATION) }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_location_body)).assertIsDisplayed()
        capture("play-disclosure-location-$theme")
        compose.runOnIdle { assertThat(shadowOf(activity).lastRequestedPermission).isNull() }
        compose.onNodeWithText(text(R.string.disclosure_location_agree)).performClick()
        compose.runOnIdle {
            assertThat(shadowOf(activity).lastRequestedPermission.requestedPermissions)
                .asList().contains(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    @Test fun notNowSkipsTheOptionalLocationStepWithoutAsking() {
        compose.runOnIdle { readyUpTo(LightSetup.Step.LOCATION) }
        startChildSetup()
        compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
        compose.runOnIdle {
            assertThat(shadowOf(activity).lastRequestedPermission).isNull()
            assertThat(LightSetup.isSkipped(activity, LightSetup.Step.LOCATION)).isTrue()
            assertThat(LightSetup.next(activity)).isNotEqualTo(LightSetup.Step.LOCATION)
        }
    }

    /** Every step before [step] done the way Android reports it, on a paired phone with a PIN. */
    @Suppress("DEPRECATION") // Robolectric exposes role availability separately from role ownership.
    private fun readyUpTo(step: LightSetup.Step) {
        LightSetup.savePin(activity, "123456")
        AppDataConsent.answer(activity, share = true)
        ShadowVpnService.setPrepareResult(null)
        val roles = Shadow.extract<ShadowRoleManager>(activity.getSystemService(RoleManager::class.java))
        roles.addHeldRole(RoleManager.ROLE_DIALER)
        roles.addHeldRole(RoleManager.ROLE_SMS)
        shadowOf(activity.getSystemService(AppOpsManager::class.java))
            .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), activity.packageName, AppOpsManager.MODE_ALLOWED)
        if (step == LightSetup.Step.LOCATION) {
            guardOn()
            LightSetup.agreeToDisclosure(activity, LightSetup.Step.GUARD)
            LightSetup.skip(activity, LightSetup.Step.RUNNING)
        }
    }

    private fun guardOn() {
        Settings.Secure.putString(
            activity.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ComponentName(activity, GuardService::class.java).flattenToString(),
        )
    }

    private fun guardOff() {
        Settings.Secure.putString(activity.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "")
    }

    private fun startChildSetup() {
        compose.onNodeWithText(text(SetupAudience.CHILD.label)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.setup_continue)).performClick()
    }

    private fun capture(name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
