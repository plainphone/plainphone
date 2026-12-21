// SPDX-License-Identifier: Apache-2.0
package org.plainphone.app.billing

import android.app.Application
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.sync.DeviceBilling
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HouseholdPlanTest {
    @Test
    fun readsTheFamilyFromTheAuthenticatedPlan() {
        val family = "11111111-0000-4000-8000-000000000001"
        val plan = DeviceBilling.parse("""{"plan":"plus","accountId":"$family","play":null}""")
        assertThat(plan.plan).isEqualTo("plus")
        assertThat(plan.accountId).isEqualTo(family)
        assertThat(DeviceBilling.parse("""{"plan":"free","accountId":null}""").accountId).isNull()
    }
}
