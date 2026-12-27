// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.distribution

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.Executors
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.plainphone.app.light.AppDataConsent
import org.plainphone.app.light.LightSetup
import org.plainphone.app.sync.FakeSecretBox
import org.plainphone.app.sync.FakeSyncDevice
import org.plainphone.app.sync.InstalledApp
import org.plainphone.app.sync.PlainphoneApi
import org.plainphone.app.sync.SyncDevice
import org.plainphone.app.sync.SyncRunner
import org.plainphone.app.sync.SyncStore
import org.plainphone.app.sync.rulesJson
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a local server receives from a whole sync, for every answer to the question about the list of
 * apps and the minutes. `scripts/e2e-play-app-data.py` measures the same on an emulator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayAppDataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fake = FakeSyncDevice(apps = listOf(InstalledApp("com.example.madeup", "Made up", core = false)))
    private val received = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
    private val threads = Executors.newCachedThreadPool()
    private lateinit var server: HttpServer
    private lateinit var store: SyncStore

    @Before fun start() {
        // An answer queues a sync, which stays queued here: it needs a network.
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        store = SyncStore(context, FakeSecretBox())
        store.savePaired("made-up-phone", "not-a-real-token")
        server = HttpServer.create(InetSocketAddress(0), 0)
        server.executor = threads
        server.createContext("/") { exchange ->
            received += exchange.requestURI.path to exchange.requestBody.readBytes().decodeToString()
            exchange.responseHeaders.set("Connection", "close")
            if (exchange.requestURI.path == "/api/device/rules") {
                val rules = rulesJson().toByteArray()
                exchange.responseHeaders.set("ETag", "made-up")
                exchange.sendResponseHeaders(200, rules.size.toLong())
                exchange.responseBody.use { it.write(rules) }
            } else {
                exchange.sendResponseHeaders(204, -1)
            }
            exchange.close()
        }
        server.start()
    }

    @After fun stop() {
        server.stop(0)
        threads.shutdownNow()
    }

    /** [collectedBefore]: the phone still hands over what it read under an earlier yes, as queued work would. */
    private fun sync(collectedBefore: Boolean = false): List<Pair<String, String>> {
        received.clear()
        store.statusHash = null
        val device = object : SyncDevice by fake {
            override fun timeUsed() = mapOf("*" to 34, "com.example.madeup" to 12)
            override fun appDataShared() = if (collectedBefore) true else AppDataConsent.shared(context)
        }
        SyncRunner(store, PlainphoneApi("http://127.0.0.1:${server.address.port}", context), device).run("test")
        assertThat(received.map { it.first }).contains("/api/device/rules")
        return received.toList()
    }

    private fun status(requests: List<Pair<String, String>>) = JSONObject(requests.single { it.first == "/api/device/status" }.second)

    private fun assertNothingShared(what: String) {
        for (collectedBefore in listOf(false, true)) {
            val requests = sync(collectedBefore)
            assertWithMessage("$what: ${requests.map { it.first }}").that(requests.map { it.first }).doesNotContain("/api/device/apps")
            for ((path, body) in requests) {
                assertWithMessage("$what: $path").that(body).doesNotContain("com.example.madeup")
                assertWithMessage("$what: $path").that(body).doesNotContain("timeUsed")
            }
            assertThat(status(requests).getBoolean("appDataShared")).isFalse()
        }
    }

    private fun assertShared() {
        val requests = sync()
        assertThat(requests.single { it.first == "/api/device/apps" }.second).contains("com.example.madeup")
        assertThat(status(requests).getJSONObject("timeUsed").getInt("*")).isEqualTo(34)
        assertThat(status(requests).getBoolean("appDataShared")).isTrue()
    }

    @Test fun `right after pairing nothing is collected or sent without an answer`() {
        assertThat(AppDataConsent.unanswered(context)).isTrue()
        sync()
        assertThat(fake.installedAppsCalls).isEqualTo(0)
        assertNothingShared("no answer")
    }

    @Test fun `Not now sends nothing`() {
        AppDataConsent.answer(context, share = false)
        assertThat(AppDataConsent.unanswered(context)).isFalse()
        assertNothingShared("Not now")
    }

    @Test fun `a yes sends both, taking it back stops both, and a later yes sends the list again`() {
        AppDataConsent.answer(context, share = true)
        assertShared()
        AppDataConsent.answer(context, share = false)
        assertNothingShared("taken back")
        // The apps have not changed since the first yes.
        AppDataConsent.answer(context, share = true)
        assertShared()
    }

    @Test fun `a yes to an older text does not count`() {
        AppDataConsent.answer(context, share = true)
        context.getSharedPreferences("plainphone_light_setup", Context.MODE_PRIVATE).edit()
            .putInt("appDataVersion", checkNotNull(Distribution.APP_DATA).version - 1).commit()
        assertThat(AppDataConsent.unanswered(context)).isTrue()
        assertNothingShared("older text")
    }

    @Test fun `a yes to the guard is not a yes to this`() {
        LightSetup.agreeToDisclosure(context, LightSetup.Step.GUARD)
        assertNothingShared("guard only")
    }

    @Test fun `switching Plainphone off clears the answer`() {
        AppDataConsent.answer(context, share = true)
        LightSetup.clearAfterRelease(context, undoPending = false)
        assertNothingShared("released")
    }

    @Test fun `a phone that was removed does not take its yes along to the next pairing`() {
        AppDataConsent.answer(context, share = true)
        store.markRemoved()
        store.savePaired("another-made-up-phone", "not-a-real-token")
        assertThat(AppDataConsent.unanswered(context)).isTrue()
        assertNothingShared("paired again")
    }

    @Test fun `a new pairing over the old one asks again, the same one does not`() {
        AppDataConsent.answer(context, share = true)
        store.savePaired("made-up-phone", "not-a-real-token")
        assertShared()
        store.savePaired("another-made-up-phone", "not-a-real-token")
        assertNothingShared("paired over")
    }

    @Test fun `an answer given before the next pairing counts for it`() {
        store.markRemoved()
        AppDataConsent.answer(context, share = true)
        store.savePaired("another-made-up-phone", "not-a-real-token")
        assertShared()
        // Released and set up again: setup asks before it pairs.
        store.markReleased()
        LightSetup.clearAfterRelease(context, undoPending = false)
        AppDataConsent.answer(context, share = true)
        store.savePaired("a-third-made-up-phone", "not-a-real-token")
        assertShared()
    }

    @Test fun `a yes taken back while the connection opens stops the request`() {
        val answers = ArrayDeque(listOf(true, false))
        val api = PlainphoneApi({ answers.removeFirstOrNull() ?: false }, "http://127.0.0.1:${server.address.port}")
        assertThat(runCatching { api.reportApps("not-a-real-token", fake.apps) }.isFailure).isTrue()
        assertThat(received.map { it.second }.filter { "com.example.madeup" in it }).isEmpty()
    }

    @Test fun `without a phone to ask nothing is sent`() {
        val api = PlainphoneApi("http://127.0.0.1:${server.address.port}")
        runCatching { api.reportApps("not-a-real-token", fake.apps) }
        assertThat(received).isEmpty()
    }
}
