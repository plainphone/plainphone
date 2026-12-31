// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.R
import org.plainphone.app.light.LightRelease
import org.plainphone.app.light.LightSetup
import org.plainphone.app.light.Protections
import org.plainphone.app.light.SetupAudience
import org.plainphone.app.sync.AndroidSyncDevice
import org.plainphone.app.sync.PlainphoneApiReleaseTest.PairedStore
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.update.PrefsUpdateStateStore
import org.plainphone.app.update.SelfUpdate
import org.plainphone.app.update.SelfUpdater
import org.plainphone.app.update.UpdateReport
import org.plainphone.app.update.UpdateWorker
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the Play edition leaves out and adds (docs/play/play-edition.md), checked on the merged play manifest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayEditionTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pm get() = context.packageManager

    @Before fun workManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test fun `there is no self-updater`() {
        PrefsUpdateStateStore(context).report = UpdateReport(SelfUpdater.STATE_PROMPTED, null, 1L, "9.9.9", promptedVersionCode = 999)
        // A prompt left by a GitHub build is never shown, and the dashboard's "Update now" starts nothing.
        assertThat(SelfUpdate.report(context)).isNull()
        SelfUpdate.request(context, 1234L)
        assertThat(WorkManager.getInstance(context).getWorkInfosForUniqueWork("plainphone-update-now-1234").get()).isEmpty()
        assertThat(requested()).doesNotContain(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    }

    @Test fun `update checks left behind by a GitHub build are cancelled and do nothing`() {
        val work = WorkManager.getInstance(context)
        val inherited = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS).build()
        work.enqueueUniquePeriodicWork("plainphone-update-periodic", ExistingPeriodicWorkPolicy.UPDATE, inherited).result.get()
        SelfUpdate.onStart(context)
        assertThat(work.getWorkInfoById(inherited.id).get()!!.state).isEqualTo(WorkInfo.State.CANCELLED)
        val worker = TestWorkerBuilder<UpdateWorker>(context, Executors.newSingleThreadExecutor()).build()
        assertThat(worker.doWork()).isEqualTo(ListenableWorker.Result.success())
        assertThat(PrefsUpdateStateStore(context).report).isNull()
    }

    @Test fun `the Play build offers no Device Owner setup`() {
        for (action in listOf(DevicePolicyManager.ACTION_GET_PROVISIONING_MODE, DevicePolicyManager.ACTION_ADMIN_POLICY_COMPLIANCE)) {
            assertThat(pm.queryIntentActivities(Intent(action).setPackage(context.packageName), 0)).isEmpty()
        }
        assertThat(pm.queryIntentActivities(Intent(DevicePolicyManager.ACTION_PROVISIONING_SUCCESSFUL).setPackage(context.packageName), 0))
            .isEmpty()
        assertThat(requested()).doesNotContain(Manifest.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED)
    }

    @Test fun `the Play build declares no device admin and never asks for one`() {
        val receivers = pm.getPackageInfo(context.packageName, PackageManager.GET_RECEIVERS).receivers.orEmpty()
        assertThat(receivers.filter { it.permission == Manifest.permission.BIND_DEVICE_ADMIN }.map { it.name }).isEmpty()
        assertThat(pm.queryBroadcastReceivers(Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_ENABLED).setPackage(context.packageName), 0))
            .isEmpty()
        assertThat(LightSetup.steps()).doesNotContain(LightSetup.Step.ADMIN)
        assertThat(LightSetup.isDone(context, LightSetup.Step.ADMIN)).isTrue()
        assertThat(LightSetup.intent(context, LightSetup.Step.ADMIN)).isNull()
        // Switching Plainphone off has no device admin step to take.
        LightRelease.removeAdmin(context)
    }

    @Test fun `the lock counts without a device admin and the status says play`() {
        val protections = Protections(
            deviceOwner = false, deviceAdmin = false, accessibility = true, usageAccess = true, vpn = true,
            alwaysOnVpn = true, phoneRole = true, smsRole = true, notifications = true,
            batteryUnrestricted = true, privateDnsOk = true,
        )
        assertThat(protections.missingForLight()).isEmpty()
        assertThat(protections.toMap()).doesNotContainKey("deviceAdmin")
        assertThat(Protections.read(context, null, needsUsageAccess = false).toMap()).doesNotContainKey("deviceAdmin")
        assertThat(AndroidSyncDevice(context).distribution()).isEqualTo("play")
    }

    @Test fun `only the Child profile is offered`() {
        assertThat(SetupAudience.offered()).containsExactly(SetupAudience.CHILD, SetupAudience.PARENT).inOrder()
        assertThat(Distribution.MYSELF_PROFILE).isFalse()
    }

    @Test fun `the manifest declares a child monitoring tool and no broad package visibility`() {
        val meta = pm.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA).metaData
        assertThat(meta.getString("isMonitoringTool")).isEqualTo("child_monitoring")
        assertThat(requested()).doesNotContain(Manifest.permission.QUERY_ALL_PACKAGES)
    }

    @Test fun `the Play edition does not ask to set the wallpaper`() {
        assertThat(requested()).doesNotContain(Manifest.permission.SET_WALLPAPER)
    }

    @Test
    @Config(shadows = [PairedStore::class], instrumentedPackages = ["org.plainphone.app.sync"])
    fun `a paired phone shows a quiet notice that cannot be dismissed for good`() {
        val nm = context.getSystemService(NotificationManager::class.java)
        MonitoringNotice.update(context)
        val notice = shadowOf(nm).getNotification(MonitoringNotice.ID)
        assertThat(notice.channelId).isEqualTo(MonitoringNotice.CHANNEL)
        assertThat(notice.flags and android.app.Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(nm.getNotificationChannel(MonitoringNotice.CHANNEL).importance).isEqualTo(NotificationManager.IMPORTANCE_LOW)
        assertThat(notice.contentIntent).isNotNull()

        // Swiped away: the delete intent puts it straight back.
        nm.cancel(MonitoringNotice.ID)
        MonitoringNoticeReceiver().onReceive(context, Intent())
        assertThat(shadowOf(nm).getNotification(MonitoringNotice.ID)).isNotNull()

        // Released: Plainphone no longer looks after the phone, so the notice goes.
        SyncStore(context).markReleased()
        Distribution.onStateChanged(context)
        assertThat(shadowOf(nm).getNotification(MonitoringNotice.ID)).isNull()
    }

    @Test fun `an unpaired phone shows no notice`() {
        Distribution.onStateChanged(context)
        assertThat(shadowOf(context.getSystemService(NotificationManager::class.java)).getNotification(MonitoringNotice.ID)).isNull()
    }

    /** Google Play rejected 0.1.22 for a guard disclosure that named neither the API nor "Other actions". */
    @Test fun `the guard disclosure names the API, each feature and both data types`() {
        val parts = context.getString(R.string.disclosure_guard_body).split("\n\n")
        assertThat(parts).hasSize(3)
        val (why, collected, local) = parts
        assertThat(why).contains("AccessibilityService API")
        assertThat(why).contains("close apps your parent has not allowed")
        assertThat(why).contains("close apps when their time is up")
        assertThat(why).contains("switched off or uninstalled")
        assertThat(collected).contains("Plainphone collects")
        assertThat(collected).contains("your parent can see")
        // Sent only after the separate yes (disclosure below), never because of this one.
        assertThat(collected).contains("if you say yes to that on a screen of its own")
        assertThat(collected).contains("• Installed apps:")
        assertThat(collected).contains("• Other actions: how many minutes you use apps")
        assertThat(collected).contains("so it can close it when time is up")
        assertThat(collected).contains("follow your screen time, for example in a weekly summary")
        assertThat(local).contains("stays on this phone")
        assertThat(local).contains("• Which app is open")
        assertThat(local).contains("• Text on Android’s settings")
    }

    @Test fun `the guard disclosure is complete in every language`() {
        val dataTypes = mapOf(
            "en" to listOf("Installed apps", "Other actions"),
            "da" to listOf("Installerede apps", "Andre handlinger"),
            "sv" to listOf("Installerade appar", "Andra åtgärder"),
            "nb" to listOf("Installerte apper", "Andre handlinger"),
            "de" to listOf("Installierte Apps", "Andere Aktionen"),
            "fr" to listOf("Applis installées", "Autres actions"),
        )
        for ((language, names) in dataTypes) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
            val body = context.createConfigurationContext(config).getString(R.string.disclosure_guard_body)
            assertWithMessage(language).that(body).contains("AccessibilityService API")
            for (name in names) assertWithMessage(language).that(body).contains("• $name:")
            // Three features, two data types, two things that stay on the phone.
            assertWithMessage(language).that(body.split("\n\n").map { part -> part.count { it == '•' } })
                .containsExactly(3, 2, 2).inOrder()
        }
    }

    @Test fun `the question about app data names both data types and the way to change the answer in every language`() {
        val dataTypes = mapOf(
            "en" to listOf("Installed apps", "Other actions"),
            "da" to listOf("Installerede apps", "Andre handlinger"),
            "sv" to listOf("Installerade appar", "Andra åtgärder"),
            "nb" to listOf("Installerte apper", "Andre handlinger"),
            "de" to listOf("Installierte Apps", "Andere Aktionen"),
            "fr" to listOf("Applis installées", "Autres actions"),
        )
        val question = checkNotNull(Distribution.APP_DATA)
        val texts = mutableSetOf<String>()
        for ((language, names) in dataTypes) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
            val localized = context.createConfigurationContext(config)
            val body = localized.getString(question.body)
            for (name in names) assertWithMessage(language).that(body).contains("• $name:")
            assertWithMessage(language).that(body).contains(localized.getString(R.string.sharing_title))
            assertWithMessage(language).that(body).contains(localized.getString(question.decline))
            // Two data types, three things that follow from Not now.
            assertWithMessage(language).that(body.split("\n\n").map { part -> part.count { it == '•' } }).containsExactly(2, 3, 0).inOrder()
            texts += listOf(question.title, question.agree, question.notice, question.on, question.stop, question.off, question.moreTimeBody, question.moreTimeAgree)
                .map(localized::getString)
        }
        assertThat(texts).hasSize(6 * 8)
    }

    /** The text sent to Google with the declaration is the text on the screen. */
    @Test fun `the declaration quotes the guard disclosure word for word`() {
        val quote = File("../../docs/play/permission-declarations.md").readText()
            .substringAfter("## Accessibility service").substringAfter("**In-app disclosure").substringBefore("**Video:**")
            .lines().filter { it.startsWith(">") }.map { it.removePrefix(">").trim() }
        val shown = listOf(
            "**${context.getString(R.string.disclosure_guard_title)}**",
            context.getString(R.string.disclosure_guard_body).replace("• ", "- "),
            "[${context.getString(R.string.disclosure_guard_agree)}] [${context.getString(R.string.disclosure_not_now)}]",
        )
        assertThat(words(quote.joinToString(" "))).isEqualTo(words(shown.joinToString(" ")))
    }

    private fun words(text: String) = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    private fun requested(): List<String> =
        pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
}
