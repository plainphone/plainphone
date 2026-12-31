// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.telephony

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Looper
import android.provider.Settings
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.Compat
import org.plainphone.app.ConfigStore
import org.plainphone.app.Lock
import org.plainphone.app.PlainphoneAdminReceiver
import org.plainphone.app.PolicyConfig
import org.plainphone.app.contacts.Channel
import org.plainphone.app.contacts.ContactPolicySources
import org.plainphone.app.contacts.Direction
import org.plainphone.app.contacts.TelephonyLog
import org.plainphone.app.contacts.contactPolicy
import org.plainphone.app.sos.SosDeliveryTest.SmsPartsShadow
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.sync.rulesJson
import org.plainphone.app.ui.canCompose
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The Android wiring around the contact rule: a blocked SMS is never shown, never sent. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [SmsPartsShadow::class])
class SmsScreeningTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val mum = "+4512345678"
    private val stranger = "+4587654321"

    @Before fun lock() {
        val dpm = shadowOf(context.getSystemService(DevicePolicyManager::class.java))
        dpm.setActiveAdmin(PlainphoneAdminReceiver.component(context))
        assertThat(dpm.setDeviceOwner(PlainphoneAdminReceiver.component(context))).isTrue()
        SyncStore(context).saveRules("test", rulesJson(), System.currentTimeMillis())
    }

    /** A GSM SMS-DELIVER PDU with the text "hi" from an international number, or a short number without "+". */
    private fun pdu(number: String): ByteArray {
        val digits = number.removePrefix("+")
        val type = if (number.startsWith("+")) "91" else "81"
        val semiOctets = (if (digits.length % 2 == 1) "${digits}F" else digits).chunked(2).joinToString("") { it.reversed() }
        val hex = "00" + "04" + "%02X".format(digits.length) + type + semiOctets + "00" + "00" + "62110221000000" + "02" + "E834"
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private fun deliver(from: String) = SmsDeliverReceiver().onReceive(
        context,
        Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION)
            .putExtra("pdus", arrayOf<Any>(pdu(from)))
            .putExtra("format", "3gpp"),
    )

    private fun notifications() = shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications

    @Test fun `an SMS from a number that is not approved is dropped and logged`() {
        deliver(stranger)
        assertThat(notifications()).isEmpty()
        assertThat(TelephonyLog(context).blocked().map { it.number }).contains(stranger)
    }

    @Test fun `an SMS from an approved contact is shown`() {
        deliver(mum)
        assertThat(notifications()).isNotEmpty()
        assertThat(TelephonyLog(context).blocked()).isEmpty()
    }

    @Test fun `an SMS to a number that is not approved is never handed to the carrier`() {
        assertThat(SmsSender.send(context, stranger, "hello").allowed).isFalse()
        assertThat(shadowOf(Compat.smsManager(context)).lastSentMultipartTextMessageParams).isNull()
        assertThat(TelephonyLog(context).blocked().map { it.number }).contains(stranger)
    }

    @Test fun `the emergency call-back window lets anyone call for an hour, then closes`() {
        val policy = context.contactPolicy()
        val rules = ContactPolicySources.get(context).rules()
        fun strangerRings() = policy.decide(rules, Channel.CALL, Direction.INCOMING, stranger).allowed
        assertThat(strangerRings()).isFalse()
        TelephonyLog(context).recordEmergencyCall()
        assertThat(strangerRings()).isTrue()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(61))
        assertThat(strangerRings()).isFalse()
    }

    @Test fun `a reboot ends the emergency call-back window`() {
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 4)
        TelephonyLog(context).recordEmergencyCall()
        assertThat(TelephonyLog(context).sinceLastEmergencyMs()).isNotNull()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 5)
        assertThat(TelephonyLog(context).sinceLastEmergencyMs()).isNull()
    }

    /** Texts an emergency number and lets the network report the result, as Android does. Nothing leaves the test. */
    private fun textEmergency(country: String, result: Int, number: String = "114") {
        ConfigStore(context).save(PolicyConfig(countryCallingCode = country))
        assertThat(ContactPolicySources.get(context).rules().enforced).isTrue()
        assertThat(SmsSender.send(context, number, "Mon ami est blesse").allowed).isTrue()
        val sent = shadowOf(Compat.smsManager(context)).lastSentMultipartTextMessageParams!!
        assertThat(sent.destinationAddress).isEqualTo(number)
        for (receipt in sent.sentIntents) {
            context.sendOrderedBroadcast(shadowOf(receipt).savedIntent, null, null, null, result, null, null)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun storedReplies() = shadowOf(context.contentResolver).insertStatements
        .filter { it.uri == Telephony.Sms.Inbox.CONTENT_URI }.map { it.contentValues.getAsString(Telephony.Sms.BODY) }

    @Test fun `the answer from 114 reaches a child in France who texted it`() {
        textEmergency("33", Activity.RESULT_OK)
        deliver("114")
        assertThat(storedReplies()).containsExactly("hi")
        val shown = notifications().single()
        assertThat(shadowOf(shown).contentText.toString()).isEqualTo("hi")
        assertThat(shown.visibility).isEqualTo(Notification.VISIBILITY_SECRET)
        assertThat(TelephonyLog(context).blocked()).isEmpty()
        deliver(stranger)
        assertThat(notifications()).hasSize(1)
    }

    @Test fun `answers from the emergency numbers in Norway and the UK reach the child, and no other number does`() {
        for ((country, number) in listOf("47" to "110", "47" to "112", "47" to "113", "44" to "999")) {
            deliver(number)
            assertThat(notifications()).isEmpty()
            textEmergency(country, Activity.RESULT_OK, number)
            deliver(stranger)
            assertThat(notifications()).isEmpty()
            deliver(number)
            assertThat(notifications()).hasSize(1)
            context.getSystemService(NotificationManager::class.java).cancelAll()
        }
        assertThat(storedReplies()).hasSize(4)
    }

    @Test fun `at silent bedtime only a fresh answer from an emergency number makes a sound, and never on a muted phone`() {
        val now = java.time.Instant.now()
        val zone = if (now.atOffset(java.time.ZoneOffset.UTC).hour in 6..17) "UTC" else "+12:00"
        val bedtime = """[{"id":"b","kind":"bedtime","days":[1,2,3,4,5,6,7],"start":"05:00","end":"22:00","allowedPackages":[]}]"""
        SyncStore(context).saveRules("bed", rulesJson(schedules = bedtime, timezone = zone), now.toEpochMilli())
        val manager = context.getSystemService(NotificationManager::class.java)
        fun channelOf(sender: String): String {
            manager.cancelAll()
            deliver(sender)
            return notifications().single().channelId
        }
        // Bedtime switches Do Not Disturb on, and then AudioManager says silent whatever the person chose.
        val audio = context.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        fun chosenRinger(mode: Int) = Settings.Global.putInt(context.contentResolver, Settings.Global.MODE_RINGER, mode)
        chosenRinger(AudioManager.RINGER_MODE_NORMAL)
        assertThat(audio.ringerMode).isEqualTo(AudioManager.RINGER_MODE_SILENT)
        textEmergency("47", Activity.RESULT_OK, "113")
        assertThat(ContactPolicySources.get(context).rules().silentBedtime).isTrue()

        assertThat(channelOf("113")).isEqualTo(CallNotifications.CHANNEL_EMERGENCY_REPLY)
        val channel = manager.getNotificationChannel(CallNotifications.CHANNEL_EMERGENCY_REPLY)
        assertThat(channel.sound).isNotNull()
        assertThat(channel.audioAttributes.usage).isEqualTo(AudioAttributes.USAGE_ALARM)
        assertThat(notifications().single().visibility).isEqualTo(Notification.VISIBILITY_SECRET)

        // A parent, and a children's line the child wrote to, stay silent.
        assertThat(channelOf(mum)).isEqualTo(CallNotifications.CHANNEL_QUIET)
        textEmergency("47", Activity.RESULT_OK, "+4741716111")
        assertThat(channelOf("+4741716111")).isEqualTo(CallNotifications.CHANNEL_QUIET)
        // An emergency number the child did not write to does not get through at all.
        manager.cancelAll()
        deliver("110")
        assertThat(notifications()).isEmpty()

        for (muted in listOf(AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE)) {
            chosenRinger(muted)
            assertThat(channelOf("113")).isEqualTo(CallNotifications.CHANNEL_QUIET)
        }
        chosenRinger(AudioManager.RINGER_MODE_NORMAL)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(61))
        assertThat(channelOf("113")).isEqualTo(CallNotifications.CHANNEL_QUIET)
    }

    @Test fun `a registration SMS from an unknown number is dropped on a locked phone, and can be answered while the lock is lifted`() {
        ConfigStore(context).save(PolicyConfig(countryCallingCode = "47"))
        deliver(stranger)
        assertThat(notifications()).isEmpty()
        assertThat(SmsSender.send(context, stranger, "JA").allowed).isFalse()

        val lifted = CountDownLatch(1)
        Lock.liftAsync(context) { lifted.countDown() }
        assertThat(lifted.await(10, TimeUnit.SECONDS)).isTrue()
        val rules = ContactPolicySources.get(context).rules()
        assertThat(rules.enforced).isFalse()
        deliver(stranger)
        assertThat(notifications()).hasSize(1)
        assertThat(SmsThread(stranger).canCompose(rules)).isTrue()
        assertThat(SmsSender.send(context, stranger, "JA").allowed).isTrue()
    }

    @Test fun `114 in France cannot text first, nor after a message that was not sent`() {
        ConfigStore(context).save(PolicyConfig(countryCallingCode = "33"))
        deliver("114")
        textEmergency("33", SmsManager.RESULT_ERROR_NO_SERVICE)
        deliver("114")
        assertThat(notifications()).isEmpty()
        assertThat(storedReplies()).isEmpty()
    }

    @Test fun `114 in Denmark is not a help line, so its SMS stay blocked`() {
        textEmergency("45", Activity.RESULT_OK)
        deliver("114")
        assertThat(notifications()).isEmpty()
        assertThat(storedReplies()).isEmpty()
        assertThat(TelephonyLog(context).blocked().map { it.number }).contains("114")
    }

    @Test fun `an SMS to an approved contact is sent`() {
        assertThat(SmsSender.send(context, mum, "hello").allowed).isTrue()
        assertThat(shadowOf(Compat.smsManager(context)).lastSentMultipartTextMessageParams?.destinationAddress).isEqualTo(mum)
    }
}
