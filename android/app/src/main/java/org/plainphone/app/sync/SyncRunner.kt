// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 The Plainphone authors
package org.plainphone.app.sync

import android.util.Log
import java.io.IOException
import java.security.MessageDigest
import org.plainphone.app.StepResult
import org.plainphone.app.contacts.DeviceContact
import org.plainphone.app.contacts.DeviceContacts
import org.plainphone.app.light.FilterHealth
import org.plainphone.app.light.FilterMethod
import org.plainphone.app.update.UpdateBatteryExemption

internal const val LOCATION_LOOKUP_BUDGET_MS = 30_000L

/** The phone-side effects a sync needs. The Android version is [AndroidSyncDevice]; tests use a fake. */
interface SyncDevice {
    fun nowMs(): Long
    /** The trusted time (time/TrustedClock.kt), for which day it is. */
    fun trustedNowMs(): Long = nowMs()
    /** The server's clock from its latest answer: keeps the trusted time (time/TrustedClock.kt). */
    fun serverTime(time: ServerTime) {}
    fun canReadContactSuggestions(): Boolean = true
    fun contactSuggestions(): List<DeviceContact>? = null
    fun registerWakeup(api: SyncApi, token: String, reason: String): String? = null
    fun appVersion(): String
    fun androidVersion(): String? = null
    /** Where the app came from (`github` or `play`), so the dashboard knows who updates it. */
    fun distribution(): String? = null
    /** Core packages whose membership can change without a package event. */
    fun dynamicCorePackages(): Set<String> = emptySet()
    /** Launchable apps, including the ones Plainphone hid. */
    fun installedApps(dynamicCore: Set<String>): List<InstalledApp>
    /**
     * Re-applies the lock with the stored rules if the merged config changed or the last
     * run is older than [maxAgeMs]. Never during a maintenance unlock.
     */
    fun applyLockIfNeeded(reason: String, maxAgeMs: Long)
    fun lockState(): LockState
    fun battery(): Pair<Int?, Boolean?>
    /**
     * Switches Plainphone off for good, as the maintenance screen's release does (strong mode:
     * Device Owner given up; light mode: device admin, VPN and guard off), after cancelling any
     * relock. Blocking. Every step that did not hold is in the list as a failure.
     */
    fun release(): List<StepResult>
    fun pendingSetupCompletion(phoneId: String?): SetupCompletion? = null
    fun setupCompletionReported() {}
    fun removeSetupUndoAdmin()
    /** One position, or null if none could be had. [precise] for "Find", coarse for the regular report. */
    fun location(precise: Boolean, notBeforeMs: Long? = null, fresh: Boolean = false): LocationFix?
    fun lastKnownLocation(): LocationFix?
    fun cachedPreciseLocation(notBeforeMs: Long): LocationFix?
    fun cachedCoarseLocation(): LocationFix?
    /** The installed versionCode, for the dashboard's "update available". */
    fun appVersionCode(): Long? = null
    /** The self-update's last outcome (update/SelfUpdater.kt). */
    fun updateReport(): org.plainphone.app.update.UpdateReport? = null
    /** The parent pressed "Update now" at [requestedAtMs]; starts a check once per press. */
    fun requestUpdate(requestedAtMs: Long) = Unit
    /** App update windows (update/AppUpdateWindow.kt): held-back apps, the toggle and "Update apps now". */
    fun onAppUpdateRules() = Unit
    fun appUpdatesReport(): org.plainphone.app.update.AppUpdateLog.Report? = null
    /** The server accepted [report]: a window's close has reached the parents. */
    fun appUpdatesReported(report: org.plainphone.app.update.AppUpdateLog.Report) = Unit
    /** Minutes used today per limited app ("*" = total), or null without time limits. */
    fun timeUsed(): Map<String, Int>? = null
    /** Whether the child has said yes to sending the list of apps and [timeUsed]; null where nobody is asked. */
    fun appDataShared(): Boolean? = null

    // "Ring the phone", "Are you okay?" and the location notices (docs/location.md).
    // Defaults do nothing, so a device without a screen (tests) needs none of it.

    /** Apply the last saved app locale, or the system default after release. */
    fun refreshPhoneLanguage() {}
    /** Starts or stops the ring, shows or closes the question, and keeps the location notices current. */
    fun onSafetyRules(rules: ServerRules) {}
    /** The family inbox: fetch new replies and send the device receipt (docs/family-inbox.md). */
    fun refreshFamilyInbox(token: String, rules: ServerRules) {}
    /** Extended family contacts: roster changes, conversations, what waits to be sent (docs/extended-family.md). */
    fun refreshExtendedFamily(token: String, rules: ServerRules) {}
    /** Answers and "shown" events the server has not heard yet, oldest first. */
    fun pendingSafetyEvents(): List<SafetyEvent> = emptyList()
    fun safetyEventDone(event: SafetyEvent) {}
    /** The child answered this "Are you okay?" on the phone (the server may not know yet). */
    fun checkInAnswered(id: String): Boolean = false
    /** A single position went to the parent; the phone says so ([why] is "find" or "checkin"). */
    fun positionSent(why: String) {}
}

/** Something the child did with a ring or an "Are you okay?", waiting to be sent. */
data class SafetyEvent(val requestId: String, val event: String)

data class SetupCompletion(val elapsedMs: Long?, val undoMinutes: Int)

data class AppliedRulesReceipt(val etag: String, val atMs: Long)

data class LockState(
    /** "strong" (Device Owner) or "light" (an ordinary app with the guard and the VPN). */
    val mode: String = "strong",
    /** What protects the phone right now (light mode's checklist; also sent in strong mode). */
    val protections: Map<String, Boolean>? = null,
    val deviceOwner: Boolean,
    val maintenance: Boolean,
    val failedPolicies: List<String>,
    val appliedAtMs: Long?,
    val dnsHost: String?,
    /** [org.plainphone.app.ResetProtection.wire]; null before the first lock run that checked it. */
    val resetProtection: String? = null,
    /** Account types on the phone ("com.google"), no names. */
    val accountTypes: List<String>? = null,
    val callRoleActionNeeded: Boolean = false,
    val receipt: AppliedRulesReceipt? = null,
    val webFilterActive: Boolean? = null,
    val filter: FilterHealth? = null,
    /** Steps deliberately lifted for an approved window: the lock stays intact until their deadline. */
    val liftedPolicies: List<LiftedPolicy> = emptyList(),
) {
    /**
     * Every lock policy held and no maintenance unlock is running. In light mode every protection
     * is a lock step, so a missing one is a failed policy. The strong-mode battery exemption
     * gates self-update and can be reported while the lock is intact.
     */
    val intact: Boolean get() = (deviceOwner || mode == "light") && !maintenance && appliedAtMs != null && filter?.working != false &&
        failedPolicies.none { it != UpdateBatteryExemption.FAILED_POLICY }
}

/**
 * One sync with the server: report apps, fetch rules, apply them, answer "Find", report status.
 *
 * Rule of the house: an error never loosens anything. When the server cannot be reached,
 * answers garbage or says the phone was removed, the last good rules stay in force.
 */
class SyncRunner(
    private val store: SyncStore,
    private val api: SyncApi,
    private val device: SyncDevice,
    private val connectedServer: String? = null,
    private val serverMove: ((String, ServerMoveInstruction) -> Boolean)? = null,
) {
    private data class PendingContactSuggestions(val token: String, val contacts: List<DeviceContact>)

    sealed interface Outcome {
        data object NotPaired : Outcome
        data object Removed : Outcome
        /** The server could not be reached or answered with an error; try again later. */
        data class Failed(val why: String) : Outcome
        data class Synced(val changed: Boolean, val pollSeconds: Int) : Outcome
    }

    fun run(reason: String): Outcome =
        synchronized(LOCK) { runLocked(reason) }.also { outcome -> runObserverForTest?.invoke(reason, outcome) }

    private fun runLocked(reason: String): Outcome {
        val movedServer = store.movedServer()
        if (connectedServer != null && movedServer != null && movedServer != connectedServer) {
            // A worker created before the move may only start its sync after the move commits.
            // Sending the new token to the old server would fail and mark the pairing removed.
            return Outcome.Synced(false, ServerRules.MIN_POLL_SECONDS)
        }
        val token = if (store.removed) null else store.deviceToken()
        if (pendingContactSuggestions?.token != token || store.released) pendingContactSuggestions = null
        if (store.removed) return Outcome.Removed
        if (token == null) return Outcome.NotPaired

        // Released already: Plainphone is off, so the lock is never applied again. Only the
        // server still has to be told (it may have been unreachable the last time).
        if (store.released) acknowledgeRelease(token)?.let { return it }
        if (store.setupUndoPending) return releaseIfAsked(token) ?: Outcome.Failed("pairing changed during setup undo")

        // Apps first: a newly installed app then shows up (hidden) in the rules fetched right after.
        guarded("report apps") { reportApps(token) }

        val result = try {
            api.fetchRules(token, store.etag).also { noteServerTime() }
        } catch (e: IOException) {
            // An error answer still carries the server's clock; no answer at all leaves the last one.
            noteServerTime()
            // A release that did not finish last time is finished offline too.
            releaseIfAsked(token)?.let { return it }
            // Offline or server trouble: keep enforcing the last rules (schedules still advance).
            device.applyLockIfNeeded("sync failed, last rules", APPLY_MAX_AGE_MS)
            return Outcome.Failed(e.message ?: e.javaClass.simpleName)
        }
        val changed = when (result) {
            is RulesResult.Changed -> try {
                store.saveRules(result.etag, result.body, device.nowMs())
                true
            } catch (e: Exception) {
                Log.e(TAG, "rules from the server do not parse; keeping the last good ones", e)
                releaseIfAsked(token)?.let { return it }
                device.applyLockIfNeeded("bad rules, last rules", APPLY_MAX_AGE_MS)
                return Outcome.Failed("rules do not parse: ${e.message}")
            }
            RulesResult.Unchanged -> {
                store.markSynced(device.nowMs())
                false
            }
            RulesResult.Unpaired -> {
                // Removed in the dashboard. The phone stays locked with its last rules; pairing
                // again needs the maintenance PIN (a Self user could otherwise pair as a child phone).
                store.markRemoved()
                pendingContactSuggestions = null
                // Its DNS ClientID is deleted with it: switch back to the QR code's host right away.
                device.applyLockIfNeeded("removed in the dashboard", APPLY_MAX_AGE_MS)
                return Outcome.Removed
            }
        }

        // Before the lock: a released phone must never be locked again.
        releaseIfAsked(token)?.let { return it }

        device.applyLockIfNeeded(if (changed) "new rules ($reason)" else "sync ($reason)", APPLY_MAX_AGE_MS)
        val rules = store.rules()
        guarded("phone language") { device.refreshPhoneLanguage() }
        // Answers first: an "I'm okay" sent now means no position is owed for that check-in.
        guarded("report safety events") { reportSafetyEvents(token) }
        // Saved offline asks for more time go out; answers come in (the bonus itself is in the rules).
        if (rules != null) guarded("asks for more time") {
            val today = java.time.Instant.ofEpochMilli(device.trustedNowMs()).atZone(rules.timezone).toLocalDate()
            // Switched off on this phone: nothing new goes out, but answers to earlier asks still come in.
            if (rules.askMoreTimeEnabled && rules.profile == "child") {
                org.plainphone.app.time.MoreTimeOutbox.send(store.moreTime, api, token, today)
            }
            org.plainphone.app.time.MoreTimeOutbox.refresh(store.moreTime, api, token, today)
        }
        if (rules != null) guarded("ring and check-in") { device.onSafetyRules(rules) }
        if (rules != null) guarded("family inbox") { device.refreshFamilyInbox(token, rules) }
        if (rules != null) guarded("extended family") { device.refreshExtendedFamily(token, rules) }
        if (rules != null) guarded("report location") { reportLocation(token, rules) }
        rules?.updateRequestedAt?.let { at -> guarded("update request") { device.requestUpdate(at.toEpochMilli()) } }
        if (rules != null) guarded("app updates") { device.onAppUpdateRules() }
        guarded("report status") { reportStatus(token, rules, reason) }
        // Before the list is read: an approval entered on the phone must not show as waiting.
        guarded("report approvals on the phone") { reportPhoneApprovals(token) }
        // The phone is the authority for what it did: every opening it granted itself is reported, also
        // after the feature was switched off. A failure only leaves them queued for the next sync.
        guarded("report emergency openings") {
            org.plainphone.app.light.EmergencyOpenings.reportPending(store.emergencyOpenings, api, token)
        }
        guarded("requests") { refreshOpenRequests(token, rules) }
        if (rules?.profile == "child" && rules.suggestDeviceContacts) {
            guarded("report contact suggestions") { reportContactSuggestions(token) }
        } else {
            pendingContactSuggestions = null
            if (store.contactSuggestionsReadAt != null) store.contactSuggestionsReadAt = null
        }
        guarded("report setup completion") { reportSetupCompletion(token) }
        val instruction = rules?.serverMove
        val attemptMove = serverMove
        if (rules?.allowServerMove == true && instruction != null && attemptMove != null) {
            // Require a current response from the old server on each attempt. Its rules have
            // already been enforced, and only a successful handoff can replace the connection.
            val moved = runCatching { attemptMove(token, instruction) }.getOrDefault(false)
            if (moved) {
                device.applyLockIfNeeded("server move", 0)
                return Outcome.Synced(true, ServerRules.MIN_POLL_SECONDS)
            }
        }
        val pollSeconds = rules?.pollSeconds ?: ServerRules.DEFAULT_POLL_SECONDS
        return Outcome.Synced(changed, minOf(pollSeconds, checkInClockWaitSeconds(rules) ?: pollSeconds))
    }

    /** Hands the server's clock to the trusted time before the lock is applied with it. */
    private fun noteServerTime() {
        guarded("server time") { api.lastServerTime()?.let(device::serverTime) }
    }

    /**
     * The server says a check-in's position is due, but this phone's clock has not reached the deadline
     * (it runs a little behind). A fix recorded now would be refused as taken before the deadline, so
     * look again when the local clock gets there instead of at the next normal poll.
     */
    private fun checkInClockWaitSeconds(rules: ServerRules?): Int? {
        val checkIn = rules?.checkIn ?: return null
        if (!rules.locationEnabled || rules.locationMode == ServerRules.LOCATION_OFF) return null
        if (!checkIn.sendLocation || checkIn.locationDue != true) return null
        if (checkIn.id == store.locatedCheckInId || device.checkInAnswered(checkIn.id)) return null
        val waitMs = checkIn.deadline.toEpochMilli() - device.nowMs()
        if (waitMs <= 0 || waitMs > CLOCK_SLACK_MS) return null
        return maxOf(ServerRules.MIN_POLL_SECONDS, ((waitMs + 999) / 1000).toInt() + 1)
    }

    /** Approvals a parent gave on the phone with the PIN. The server answers a repeat with the same result. */
    private fun reportPhoneApprovals(token: String) {
        for (id in store.pendingPhoneApprovals()) {
            api.reportApprovedOnPhone(token, id)
            store.phoneApprovalReported(id)
        }
    }

    /** How many requests wait for a parent, for the link on the home screen. Only while approval on the phone is on. */
    private fun refreshOpenRequests(token: String, rules: ServerRules?) {
        if (rules?.pinApproval != true) {
            if (store.openRequests != 0) store.openRequests = 0
            return
        }
        val waiting = store.pendingPhoneApprovals()
        store.openRequests = api.phoneRequests(token).count { it.pending && it.id !in waiting }
    }

    private fun reportContactSuggestions(token: String) {
        if (!device.canReadContactSuggestions()) {
            pendingContactSuggestions = null
            return
        }
        val now = device.nowMs()
        val last = store.contactSuggestionsReadAt
        if (last == null || now - last !in 0 until CONTACT_SUGGESTIONS_INTERVAL_MS) {
            pendingContactSuggestions = null
            readContactSuggestions(now)?.let { pendingContactSuggestions = PendingContactSuggestions(token, it) }
        }
        val pending = pendingContactSuggestions ?: return
        try {
            api.reportContactSuggestions(token, pending.contacts)
        } catch (e: HttpError) {
            // A rejection that repeats (400 and the like) would resend up to 4 MiB at every sync;
            // 408, 429 and server trouble are temporary, so those keep the list for the next try.
            if (e.status in 400..499 && e.status != 408 && e.status != 429) pendingContactSuggestions = null
            throw e
        }
        pendingContactSuggestions = null
    }

    private fun readContactSuggestions(now: Long): List<DeviceContact>? {
        store.contactSuggestionsReadAt = now
        val contacts = device.contactSuggestions() ?: return null
        // Bound number count as well, so even many numbers per contact fit the 4 MiB body limit.
        var numbersLeft = 100_000
        return contacts.take(DeviceContacts.SUGGESTION_LIMIT).mapNotNull { contact ->
            val numbers = contact.numbers.distinct().take(numbersLeft)
            numbersLeft -= numbers.size
            numbers.takeIf { it.isNotEmpty() }?.let { contact.copy(numbers = it) }
        }
    }

    /**
     * The parents released the phone (`release` in the rules). Switches Plainphone off, remembers it,
     * and tells the server. Returns null when no release was asked for. A release that did not hold
     * is not acknowledged (the parent keeps seeing "Releasing") and is tried again at the next sync;
     * nothing is reported to the parent meanwhile, since they asked for the protection to go.
     */
    private fun releaseIfAsked(token: String): Outcome? {
        if (!store.releaseAsked && !store.setupUndoPending) return null
        pendingContactSuggestions = null
        val results = try {
            device.release()
        } catch (e: Exception) {
            Log.e(TAG, "release crashed", e)
            listOf(StepResult("release", false, "${e.javaClass.simpleName}: ${e.message}"))
        }
        val failed = results.filterNot { it.ok }
        if (failed.isNotEmpty()) {
            Log.w(TAG, "release did not hold, trying again at the next sync: ${failed.joinToString()}")
            if (store.releaseAsked && store.rules()?.releaseWarningsEnabled != false) {
                guarded("report release failure") { reportStatus(token, null, "release", releaseFailed = true) }
            }
            return Outcome.Failed("release did not hold: ${failed.joinToString { it.name }}")
        }
        store.markReleased()
        guarded("reset phone language") { device.refreshPhoneLanguage() }
        return acknowledgeRelease(token) ?: Outcome.Failed("the server says nobody asked for a release")
    }

    private fun reportSetupCompletion(token: String) {
        val completion = device.pendingSetupCompletion(store.phoneId) ?: return
        api.reportSetupCompletion(token, completion)
        device.setupCompletionReported()
    }

    /**
     * Tells the server Plainphone is off. Done, or a phone the server no longer knows, ends the sync
     * as [Outcome.Removed]. A network error keeps the release for the next sync. Null means the server
     * says nobody asked for a release: the release is forgotten and the sync goes on with the real rules.
     */
    private fun acknowledgeRelease(token: String): Outcome? {
        val done = try {
            if (store.setupUndoPending) {
                guarded("report setup completion") { reportSetupCompletion(token) }
                if (!api.reportSetupUndo(token)) return Outcome.Failed("setup undo not acknowledged yet")
                device.removeSetupUndoAdmin()
                true
            } else api.ackReleased(token)
        } catch (e: IOException) {
            return Outcome.Failed("release not acknowledged yet: ${e.message ?: e.javaClass.simpleName}")
        }
        if (done) {
            store.markRemoved()
            return Outcome.Removed
        }
        store.clearReleased()
        return null
    }

    private fun reportApps(token: String) {
        // Not collected either. PlainphoneApi is what keeps it from being sent.
        if (device.appDataShared() == false) return
        val at = device.nowMs()
        val dynamicCore = device.dynamicCorePackages()
        val generation = store.appScanGeneration(at, dynamicCore) ?: return
        val apps = device.installedApps(dynamicCore).sortedBy { it.packageName }
        val hash = sha256(apps.joinToString("\n") { "${it.packageName}\t${it.label}\t${it.core}" })
        if (hash != store.appsHash) api.reportApps(token, apps)
        store.finishAppScan(generation, hash, at, dynamicCore)
    }

    private fun reportSafetyEvents(token: String) {
        for (e in device.pendingSafetyEvents()) {
            // Sent, or refused for good (unknown request): either way it is done. Network errors throw and retry later.
            api.reportSafety(token, e.requestId, e.event)
            device.safetyEventDone(e)
        }
    }

    private fun reportLocation(token: String, rules: ServerRules) {
        val locationEnabled = rules.locationEnabled && rules.locationMode != ServerRules.LOCATION_OFF
        val checkIn = rules.checkIn
        val checkInRequest = checkIn?.let { LocationRequest("checkin:${it.id}", it.deadline.toEpochMilli(), it.id) }
        val checkInActive = locationEnabled && checkIn?.sendLocation == true && checkIn.locationDue != false
        val savedCheckIn = pendingFor(checkInRequest, checkIn = true, active = checkInActive)
        if (!locationEnabled) {
            store.clearPendingLocation(checkIn = false)
            return
        }
        val now = device.nowMs()
        val requested = rules.locateRequestedAt?.toEpochMilli()?.takeIf {
            it != store.answeredLocateMs && now - it in -CLOCK_SLACK_MS until (FIND_RETRY_MS + CLOCK_SLACK_MS)
        }
        val find = requested?.let { LocationRequest("find:$it", it) }
        val savedFind = pendingFor(find, checkIn = false)
        val openCheckIn = checkInRequest?.takeIf {
            checkInActive && checkIn.id != store.locatedCheckInId && !device.checkInAnswered(checkIn.id)
        }
        if (savedCheckIn != null && openCheckIn != null) guarded("upload saved check-in location") {
            uploadRequestedLocation(token, openCheckIn, savedCheckIn)
        }

        // Once an older position has been shared, give later retry slots to fresh lookups.
        val cachedFind = if (find != null && savedFind == null && now < find.expiresAt) {
            val recent = device.cachedPreciseLocation(find.start)?.takeUnless(store::isLocationRejected)
            val older = if (recent == null && store.shownLocateMs != find.start) {
                device.lastKnownLocation()?.takeIf {
                    it.recordedAtMs < find.start && !store.isLocationRejected(it)
                }
            } else null
            (recent ?: older)?.let { PendingLocation(it, find.purpose, now) }
        } else null
        val readyFind = savedFind ?: cachedFind
        var findNeedsLookup = readyFind == null
        var attemptedFind = readyFind != null
        if (find != null && readyFind != null) guarded("upload saved or cached Find location") {
            if (savedFind == null) savePendingLocation(readyFind)
            val uploaded = uploadRequestedLocation(token, find, readyFind)
            findNeedsLookup = uploaded && readyFind.fix.recordedAtMs < find.start
        }

        val lookups = listOfNotNull(
            openCheckIn.takeIf { savedCheckIn == null },
            find.takeIf { findNeedsLookup },
        ).sortedBy { it.expiresAt }
        var lookedUp: LocationFix? = null
        for (request in lookups) guarded("look up ${request.purpose.substringBefore(':')} location") {
            val attemptAt = device.nowMs()
            val checkInId = request.checkInId
            if (checkInId != null && device.checkInAnswered(checkInId)) return@guarded
            val lastAttempt = if (checkInId == null) store.lastFindAttempt(request.start)
                else store.lastCheckInAttempt(checkInId)
            // A previous lookup must not make a check-in that was due at the start ineligible.
            val retryAt = if (checkInId == null) maxOf(attemptAt, request.start) else now
            if (!locationAttemptDue(request.start, retryAt, lastAttempt)) return@guarded
            if (checkInId == null) attemptedFind = true
            // A precise lookup earlier in this sync serves the other request too when it is new enough for it.
            val fix = if (checkInId == null) {
                lookedUp?.takeIf { it.recordedAtMs >= request.start && !store.isLocationRejected(it) }
                    ?: device.location(precise = true, notBeforeMs = request.start)?.takeUnless(store::isLocationRejected)
                        ?.also { lookedUp = it }
                    ?: device.lastKnownLocation()?.takeUnless {
                        store.isLocationRejected(it) || it.recordedAtMs == readyFind?.fix?.recordedAtMs
                    }
            } else {
                val createdAt = checkIn?.createdAt?.toEpochMilli()
                val fresh = { it: LocationFix ->
                    it.recordedAtMs >= request.start && (createdAt == null || it.recordedAtMs > createdAt) &&
                        !store.isLocationRejected(it)
                }
                lookedUp?.takeIf(fresh)
                    ?: device.location(precise = true, fresh = true)?.takeIf(fresh)?.also { lookedUp = it }
            }
            if (fix == null) {
                recordAttempt(request, attemptAt)
                Log.w(TAG, "no position available")
            } else {
                // An older Find fix does not consume a slot on upload, but this lookup does.
                if (checkInId == null && fix.recordedAtMs < request.start) recordAttempt(request, attemptAt)
                val pending = PendingLocation(fix, request.purpose, attemptAt)
                savePendingLocation(pending)
                uploadRequestedLocation(token, request, pending)
            }
        }

        val checkInDue = openCheckIn != null &&
            (savedCheckIn != null || now in openCheckIn.start until openCheckIn.expiresAt)
        if (checkInDue || attemptedFind) return
        val alwaysDue = rules.locationMode == ServerRules.LOCATION_ALWAYS &&
            (rules.locationAlwaysUntil == null || now < rules.locationAlwaysUntil.toEpochMilli()) &&
            now - store.locationAtMs >= rules.locationIntervalMinutes * 60_000L
        if (!alwaysDue) return
        // A scheduled report can use the cache during Find backoff without waking GPS.
        val fix = if (find != null) {
            device.cachedCoarseLocation()?.takeUnless(store::isLocationRejected)
        } else {
            device.location(precise = false)?.takeUnless(store::isLocationRejected)
                ?: device.lastKnownLocation()?.takeUnless(store::isLocationRejected)
        } ?: return
        val stored = try {
            api.reportLocation(token, fix, "always")
        } catch (e: HttpError) {
            if (e.status == 400 && !store.recordLocationAttempts(null, null, now, fix.recordedAtMs)) {
                Log.w(TAG, "could not record rejected scheduled position")
            }
            throw e
        }
        store.locationAtMs = now
        if (stored) device.positionSent("always")
    }

    private data class LocationRequest(val purpose: String, val start: Long, val checkInId: String? = null) {
        // The server currently uses the same window length for Find and check-in locations.
        val expiresAt: Long get() = start + FIND_RETRY_MS
    }

    private fun pendingFor(request: LocationRequest?, checkIn: Boolean, active: Boolean = true): PendingLocation? {
        val pending = store.pendingLocation(checkIn) ?: return null
        if (pending.purpose == request?.purpose && !store.isLocationRejected(pending.fix) &&
            (active || !pending.conflict)
        ) return pending
        store.clearPendingLocation(checkIn)
        return null
    }

    private fun savePendingLocation(pending: PendingLocation) {
        if (!runCatching { store.savePendingLocation(pending) }.getOrDefault(false)) {
            Log.w(TAG, "could not save pending position")
        }
    }

    private fun recordAttempt(request: LocationRequest, at: Long, rejectedAtMs: Long? = null) {
        val find = request.start.takeIf { request.checkInId == null }
        if (!store.recordLocationAttempts(find, request.checkInId, at, rejectedAtMs)) {
            Log.w(TAG, "could not record location attempt")
        }
    }

    private fun uploadRequestedLocation(token: String, request: LocationRequest, pending: PendingLocation): Boolean {
        val checkInId = request.checkInId
        // A local answer suppresses upload until the server confirms the check-in is closed.
        if (checkInId != null && device.checkInAnswered(checkInId)) return false
        if (store.isLocationRejected(pending.fix)) {
            recordAttempt(request, device.nowMs(), pending.fix.recordedAtMs)
            return false
        }
        val now = device.nowMs()
        val stored = try {
            api.reportLocation(token, pending.fix, pending.purpose)
        } catch (e: HttpError) {
            if (e.status == 400) recordAttempt(request, now, pending.fix.recordedAtMs)
            throw e
        } catch (e: IOException) {
            // The answer may have been lost after the server stored the fix: a 409 on the retry is then success.
            if (!pending.uncertain && !neverReachedServer(e)) savePendingLocation(pending.copy(uncertain = true))
            throw e
        }
        // A 409 leaves the fix pending until the next rules show the request is inactive,
        // unless an earlier attempt of this same fix may have been the one that answered it.
        if (!stored && !pending.uncertain) {
            if (checkInId != null && !pending.conflict) savePendingLocation(pending.copy(conflict = true))
            return false
        }
        store.locationAtMs = now
        if (checkInId == null && pending.fix.recordedAtMs < request.start) {
            store.clearPendingLocation(checkIn = false)
        } else {
            recordAttempt(request, pending.attemptedAtMs)
        }
        if (checkInId != null) {
            store.locatedCheckInId = checkInId
            device.positionSent("checkin")
        } else {
            // An older position is useful to the parent, but leaves Find open.
            if (pending.fix.recordedAtMs >= request.start) store.answeredLocateMs = request.start
            if (store.shownLocateMs != request.start) {
                store.shownLocateMs = request.start
                device.positionSent("find")
            }
        }
        return true
    }

    /**
     * A new Private DNS filter is only confirmed once the phone has seen it work: applying the
     * rules is not enough, because Android keeps the old DNS when the new host does not answer.
     * Other rule changes are not held back by a filter that broke later; the health card shows that.
     */
    private fun filterVerified(rules: ServerRules, filter: FilterHealth?): Boolean {
        val method = rules.filterMethod
        if (store.filterMethodSeen != method.wire) {
            store.filterMethodSeen = method.wire
            store.filterVerified = false
        }
        if (filter?.working == true && filter.method == method && !store.filterVerified) store.filterVerified = true
        return method != FilterMethod.PRIVATE_DNS || store.filterVerified
    }

    private fun reportStatus(token: String, rules: ServerRules?, reason: String, releaseFailed: Boolean = false) {
        val lock = device.lockState()
        val awaitingFilter = rules != null && lock.mode == "light" && !filterVerified(rules, lock.filter)
        val receipt = lock.receipt?.takeIf {
            rules?.changeReceiptsEnabled == true && it.etag == store.etag && !awaitingFilter
        }
        val now = device.nowMs()
        val overrun = if (lock.mode == "strong") store.installWindowOverrun(now) else null
        val failedPolicies = buildList {
            if (releaseFailed) add("remote release")
            if (overrun != null) add("install window overran: ${overrun.seconds}s")
            addAll(lock.failedPolicies)
        }
        val notices = store.statusNotices
        val parallelAppsRemoved = notices.pending(StatusNotices.PARALLEL_APPS_REMOVED)
        val lateGoogleAccount = notices.pending(StatusNotices.LATE_GOOGLE_ACCOUNT)
        val clockMoved = notices.pending(StatusNotices.CLOCK_MOVED)
        val (battery, charging) = device.battery()
        val status = DeviceStatus(
            appVersion = device.appVersion(),
            androidVersion = device.androidVersion().takeIf { store.rules()?.supportEnabled != false },
            distribution = device.distribution(),
            batteryPct = battery,
            charging = charging,
            deviceOwner = lock.deviceOwner,
            lockIntact = lock.intact,
            maintenance = lock.maintenance,
            failedPolicies = failedPolicies,
            rulesEtag = receipt?.etag,
            rulesAppliedAtMs = receipt?.atMs,
            rulesReceiptConfirmed = (receipt != null).takeIf { rules?.changeReceiptsEnabled == true },
            webFilterActive = lock.webFilterActive.takeIf { rules?.healthBoardEnabled == true },
            dnsHost = lock.dnsHost,
            resetProtection = lock.resetProtection,
            accountTypes = lock.accountTypes,
            callRoleActionNeeded = lock.callRoleActionNeeded,
            parallelAppsRemovedId = parallelAppsRemoved,
            lateGoogleAccountId = lateGoogleAccount,
            clockMovedId = clockMoved,
            appVersionCode = device.appVersionCode(),
            update = device.updateReport(),
            appUpdates = device.appUpdatesReport(),
            mode = lock.mode,
            protections = lock.protections?.let {
                if (rules?.healthBoardEnabled == true) it else it - "usageAccessGranted"
            },
            filter = lock.filter,
            liftedPolicies = lock.liftedPolicies,
            timeUsed = if (device.appDataShared() == false) null else device.timeUsed(),
            appDataShared = device.appDataShared(),
            installOverrunSequence = overrun?.sequence,
            pushProvider = runCatching { device.registerWakeup(api, token, reason) }.getOrNull(),
        )
        // Battery changes all the time: send at once when something about the lock changed, else every 15 min.
        // Minutes used change every minute too: they ride along, but do not force a report.
        val comparable = status.copy(batteryPct = null, charging = null, timeUsed = null)
        val hash = sha256(comparable.toString())
        if (hash == store.statusHash && now - store.statusAtMs < STATUS_EVERY_MS) return
        // A local undo can switch protection off while this sync is collecting status.
        // Its release report supplies the notice.
        if (store.setupUndoPending) return
        api.reportStatus(token, status)
        status.appUpdates?.let { device.appUpdatesReported(it) }
        overrun?.let { store.acknowledgeInstallOverrun(it.sequence) }
        parallelAppsRemoved?.let { notices.acknowledge(StatusNotices.PARALLEL_APPS_REMOVED, it) }
        lateGoogleAccount?.let { notices.acknowledge(StatusNotices.LATE_GOOGLE_ACCOUNT, it) }
        clockMoved?.let { notices.acknowledge(StatusNotices.CLOCK_MOVED, it) }
        store.statusHash = hash
        store.statusAtMs = now
    }

    private inline fun guarded(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "$what failed: ${e.message}")
        }
    }

    companion object {
        private const val CONTACT_SUGGESTIONS_INTERVAL_MS = 6 * 60 * 60_000L
        private const val TAG = "Plainphone"
        private val LOCK = Any()
        // Workers create new runners. Share the pending snapshot under LOCK and keep it off disk.
        private var pendingContactSuggestions: PendingContactSuggestions? = null
        /** Emulator tests only: told the reason and outcome of every finished run. */
        @Volatile
        internal var runObserverForTest: ((reason: String, outcome: Outcome) -> Unit)? = null
        /** The lock is re-applied at least this often, so a change on the phone heals itself. */
        const val APPLY_MAX_AGE_MS = 15 * 60_000L
        const val STATUS_EVERY_MS = 15 * 60_000L
        private const val CLOCK_SLACK_MS = 2 * 60_000L
        const val FIND_RETRY_MS = 30 * 60_000L
        private val LOCATION_RETRY_OFFSETS_MS = longArrayOf(0, 2 * 60_000, 5 * 60_000, 10 * 60_000, 15 * 60_000)

        internal fun locationAttemptDue(startMs: Long, nowMs: Long, lastAttemptMs: Long?): Boolean {
            val age = nowMs - startMs
            if (age !in 0 until FIND_RETRY_MS) return false
            // A late sync uses the latest due slot. Earlier slots are not replayed.
            val offset = LOCATION_RETRY_OFFSETS_MS.last { it <= age }
            return lastAttemptMs == null || maxOf(lastAttemptMs, startMs) < startMs + offset
        }

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
