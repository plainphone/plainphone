// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.billing

import android.app.Application
import java.net.HttpURLConnection
import org.plainphone.app.sync.PairPoll
import org.plainphone.app.sync.PlainphoneApi
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.sync.DeviceBilling
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HouseholdPlanTest {
    @Test fun onlyParticipatingDevicesSendStoreHeaderOnQrInvites() {
        for (participates in listOf(true, false)) {
            var header: String? = null
            val api = PlainphoneApi("https://example.org", participates) { url ->
                object : HttpURLConnection(url) {
                    override fun connect() = Unit
                    override fun usingProxy() = false
                    override fun disconnect() = Unit
                    override fun getOutputStream() = java.io.ByteArrayOutputStream()
                    override fun getResponseCode(): Int {
                        header = getRequestProperty("X-Plainphone-Store")
                        return 201
                    }
                    override fun getInputStream() = """{"url":"invite"}""".byteInputStream()
                }
            }
            assertThat(api.trustedInviteUrl("token")).isEqualTo("invite")
            assertThat(header).isEqualTo(if (participates) "revenuecat" else null)
        }
    }

    @Test fun aWaitingPhoneLearnsThatThePlanRefusedIt() {
        fun poll(body: String) = PlainphoneApi("https://example.org", false) { url ->
            object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() = Unit
                override fun getResponseCode() = 202
                override fun getInputStream() = body.byteInputStream()
            }
        }.pollPairing("id", "secret")
        assertThat(poll("""{"status":"waiting"}""")).isEqualTo(PairPoll.Waiting)
        assertThat(poll("""{"status":"waiting","reason":"plan_limit"}""")).isEqualTo(PairPoll.PlanLimit)
    }

    @Test fun missingPlanIsNeverFree() {
        assertThat(DeviceBilling.parse("""{"accountId":"family"}""").plan).isNotEqualTo("free")
    }

    @Test
    fun readsTheFamilyFromTheAuthenticatedPlan() {
        val family = "11111111-0000-4000-8000-000000000001"
        val plan = DeviceBilling.parse("""{"plan":"plus","accountId":"$family","play":null}""")
        assertThat(plan.plan).isEqualTo("plus")
        assertThat(plan.accountId).isEqualTo(family)
        assertThat(DeviceBilling.parse("""{"plan":"free","accountId":null}""").accountId).isNull()
    }

    @Test fun `only a free household above its limit is over it`() {
        fun parse(plan: String, phones: Int, limit: String) = DeviceBilling.parse(
            """{"plan":"$plan","accountId":null,"play":null,"usage":{"phones":$phones},"limits":{"phones":$limit}}""")
        assertThat(parse("free", 3, "1").overPhoneLimit).isEqualTo(3 to 1)
        assertThat(parse("free", 1, "1").overPhoneLimit).isNull()
        assertThat(parse("plus", 3, "null").overPhoneLimit).isNull()
    }
}
