// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.billing

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.plainphone.app.R
import org.plainphone.app.sync.DeviceBilling

class PlayCheckoutTest {
    @Test fun onlyMatchingBasePlansAreOffered() {
        assertThat(offerLabel("\$rc_monthly", "familie:monthly")).isEqualTo(R.string.plus_monthly)
        assertThat(offerLabel("\$rc_annual", "familie:yearly")).isEqualTo(R.string.plus_yearly)
        assertThat(offerLabel("\$rc_annual", "familie:monthly")).isNull()
        assertThat(offerLabel("\$rc_monthly", "other:monthly")).isNull()
    }

    @Test fun logsIntoTheDisplayedFamilyAndChecksAgainAfterLogin() = runBlocking {
        val calls = mutableListOf<String>()
        val free = DeviceBilling("free", null, "family")
        var latest = free
        val checkout = PlayCheckout(free, { calls.add("login $it") }, { calls.add("plan"); latest })
        suspend fun buy() = checkout.purchase { calls.add("purchase") }
        buy()
        assertThat(calls).containsExactly("login family", "plan", "purchase").inOrder()
        for (blocked in listOf(free.copy(plan = "plus"), free.copy(plan = "grandfathered"),
            free.copy(accountId = "other"), free.copy(accountId = null), free.copy(plan = ""))) {
            calls.clear()
            latest = blocked
            runCatching { buy() }
            assertThat(calls).containsExactly("login family", "plan").inOrder()
        }
    }

    @Test fun aRefusedPhoneIsPointedToTheParentApp() {
        assertThat(Stores.pairingLimitText).isEqualTo(R.string.familie_pairing_limit)
    }

    @Test fun networkFailureCannotStartCheckout() = runBlocking {
        var purchased = false
        val checkout = PlayCheckout(DeviceBilling("free", null, "family"), {}, { throw java.io.IOException() })
        val result = runCatching { checkout.purchase { purchased = true } }
        assertThat(result.exceptionOrNull()).isInstanceOf(java.io.IOException::class.java)
        assertThat(purchased).isFalse()
    }

    @Test fun onlyNewHostedPlayInstallationsWithAKeyParticipate() {
        val hosted = org.plainphone.app.PolicyConfig.DEFAULT_SERVER_URL
        assertThat(Stores.participates(hosted, "key", false)).isTrue()
        assertThat(Stores.participates(hosted, "", false)).isFalse()
        assertThat(Stores.participates(hosted, "key", true)).isFalse()
        assertThat(Stores.participates("https://example.org", "key", false)).isFalse()
    }
}
