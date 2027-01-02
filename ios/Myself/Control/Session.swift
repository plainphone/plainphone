// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

final class ScreenTime: ScreenTimeApplying {
  private let store = ManagedSettingsStore(named: .init("myself"))
  private(set) var matchesStore: () -> Bool = { true }

  func prepare(_ plan: Plan) throws {
    try Monitoring.schedule(plan)
  }

  func clear() {
    store.clearAllSettings()
    Monitoring.stop()
  }

  func apply(_ plan: Plan) throws {
    if plan == .empty {
      store.clearAllSettings()
      matchesStore = { true }
      return
    }
    let chosen = try TokenSets(plan.shields)
    let open = try TokenSets(plan.exceptions)
    let apps = chosen.applicationTokens.isEmpty ? nil : chosen.applicationTokens
    let domains = chosen.webDomainTokens.isEmpty ? nil : chosen.webDomainTokens
    let groups = chosen.categoryTokens
    let appPolicy: ShieldSettings.ActivityCategoryPolicy<Application>? =
      groups.isEmpty ? nil : .specific(groups, except: open.applicationTokens)
    let webPolicy: ShieldSettings.ActivityCategoryPolicy<WebDomain>? =
      groups.isEmpty ? nil : .specific(groups, except: open.webDomainTokens)
    store.shield.applications = apps
    store.shield.webDomains = domains
    store.shield.applicationCategories = appPolicy
    store.shield.webDomainCategories = webPolicy
    matchesStore = { [store] in
      store.shield.applications == apps && store.shield.webDomains == domains &&
        store.shield.applicationCategories == appPolicy && store.shield.webDomainCategories == webPolicy
    }
  }
}

enum Session {
  enum Failure: Error { case rejected(Settings), overLimit(Settings), unavailable, busy, marker }

  private static let group = "group.org.plainphone.app"
  private static let savedKey = "myself.saved"
  private static let offKey = "myself.off"
  private static let deniedKey = "myself.denied"
  private static let failedKey = "myself.openFailed"
  private static let limitKey = "myself.exceptionLimit"
  private static let contextKey = "myself.shieldContext"
  private static let markerLock = NSLock()
  private static let defaults = UserDefaults(suiteName: group)

  static var directory: URL? {
    FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)
  }

  static var offMarker: String? { defaults?.string(forKey: offKey) }
  static var blocked: Bool { offMarker != nil || defaults?.bool(forKey: deniedKey) != false }

  // Pass only opaque tokens to the action extension, never a bundle ID or domain.
  struct ShieldContext: Codable {
    let token: Pick
    let individual: Bool
    let matched: Pick?
    let shown: Date
  }

  static var shieldContext: ShieldContext? {
    get {
      guard let data = defaults?.data(forKey: contextKey),
            let hint = try? JSONDecoder().decode(ShieldContext.self, from: data),
            (0..<60).contains(Date().timeIntervalSince(hint.shown)) else { return nil }
      return hint
    }
    set {
      if let newValue { defaults?.set(try? JSONEncoder().encode(newValue), forKey: contextKey) }
      else { defaults?.removeObject(forKey: contextKey) }
    }
  }

  enum OpeningError { case unavailable, limit }

  static var openingError: OpeningError? {
    get {
      guard let date = defaults?.object(forKey: failedKey) as? Date,
            (0..<60).contains(Date().timeIntervalSince(date)) else { return nil }
      return defaults?.bool(forKey: limitKey) == true ? .limit : .unavailable
    }
    set {
      if let newValue {
        defaults?.set(newValue == .limit, forKey: limitKey)
        defaults?.set(Date(), forKey: failedKey)
      } else {
        defaults?.removeObject(forKey: failedKey)
      }
    }
  }

  // Never wait behind a file transaction to honour Off. Only a later explicit On
  // may remove this specific marker, even if an earlier On is still in flight.
  static func markOff() -> String {
    let id = UUID().uuidString
    markerLock.lock()
    defaults?.set(id, forKey: offKey)
    markerLock.unlock()
    return id
  }

  static func confirmOff(_ id: String) -> Bool {
    defaults?.synchronize() == true && offMarker == id
  }

  private static func resume(_ marker: String) throws {
    markerLock.lock()
    guard offMarker == marker else {
      markerLock.unlock()
      throw Failure.marker
    }
    defaults?.removeObject(forKey: offKey)
    markerLock.unlock()
    guard defaults?.synchronize() == true, offMarker == nil else {
      markerLock.lock()
      if offMarker == nil { defaults?.set(marker, forKey: offKey) }
      markerLock.unlock()
      throw Failure.marker
    }
  }

  static func read(_ folder: URL) throws -> PauseState {
    guard let defaults else { throw Failure.unavailable }
    let url = folder.appendingPathComponent("myself.json")
    var state: PauseState
    do {
      state = PauseState.restore(try Data(contentsOf: url))
    } catch CocoaError.fileReadNoSuchFile {
      guard !defaults.bool(forKey: savedKey) else { throw Failure.unavailable }
      return PauseState()
    }
    state.respectOffMarker(offMarker)
    guard (try? TokenSets(state.activeTokens)) != nil else { return PauseState.restore(Data()) }
    return state
  }

  private static func lock(_ folder: URL, seconds: TimeInterval) throws -> Int32 {
    let fd = open(folder.appendingPathComponent("myself.lock").path, O_CREAT | O_RDWR, 0o600)
    guard fd >= 0 else { throw Failure.unavailable }
    let end = DispatchTime.now() + seconds
    while flock(fd, LOCK_EX | LOCK_NB) != 0 {
      guard (errno == EWOULDBLOCK || errno == EINTR), DispatchTime.now() < end else {
        close(fd)
        throw Failure.busy
      }
      usleep(10_000)
    }
    return fd
  }

  // Extensions rely on the app's last definite authorization decision.
  static func change(permission: PermissionState? = nil, resumeMarker: String? = nil,
                     editing: Bool = false, using api: ScreenTime = ScreenTime(),
                     _ edit: (inout PauseState, Date) -> Void = { _, _ in }) throws -> PauseState {
    guard let defaults else { throw Failure.unavailable }
    if let permission, permission != .unknown {
      defaults.set(permission == .denied, forKey: deniedKey)
      if permission == .denied { api.clear() }
    }
    if permission == nil && blocked { throw Failure.unavailable }
    guard let folder = directory else { throw Failure.unavailable }
    if permission == .unknown && !editing { return try read(folder) }

    let fd = try lock(folder, seconds: permission == nil ? 0.15 : 0.95)
    defer { close(fd) }
    defer { if blocked { api.clear() } }
    if permission == nil && blocked { throw Failure.unavailable }
    var state = try read(folder)
    if !editing && permission == .approved && state.settings.enabled && !Settings.fits(state.settings.picks) {
      throw Failure.overLimit(state.settings)
    }
    let now = Date()
    let accepted = try state.applyChange(at: now, calendar: .current, permission: permission ?? .approved,
                                         using: api, persist: { candidate in
      try JSONEncoder().encode(candidate).write(to: folder.appendingPathComponent("myself.json"),
                                               options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
      defaults.set(true, forKey: savedKey)
    }) { candidate in
      edit(&candidate, now)
      candidate.respectOffMarker(offMarker, resuming: resumeMarker)
    }
    guard accepted else { throw Failure.rejected(state.settings) }
    if let resumeMarker, state.settings.enabled { try resume(resumeMarker) }
    state.respectOffMarker(offMarker)
    return state
  }
}
