// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import FamilyControls
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

struct ScreenTime: ScreenTimeApplying {
  private let store = ManagedSettingsStore(named: .init("myself"))

  func apply(_ plan: Plan) throws {
    if plan == .empty {
      store.clearAllSettings()
      Monitoring.stop()
      return
    }
    try Monitoring.schedule(plan)
    let chosen = try Pick.selection(plan.shields)
    let open = try Pick.selection(plan.exceptions)
    store.shield.applications = chosen.applicationTokens.isEmpty ? nil : chosen.applicationTokens
    store.shield.webDomains = chosen.webDomainTokens.isEmpty ? nil : chosen.webDomainTokens
    let groups = chosen.categoryTokens
    store.shield.applicationCategories = groups.isEmpty ? nil : .specific(groups, except: open.applicationTokens)
    store.shield.webDomainCategories = groups.isEmpty ? nil : .specific(groups, except: open.webDomainTokens)
  }
}

enum Session {
  enum Failure: Error { case rejected(Settings) }

  private static let group = "group.org.plainphone.app"
  private static let savedKey = "myself.saved"

  static var directory: URL? {
    FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)
  }

  static func read(_ folder: URL) throws -> PauseState {
    let url = folder.appendingPathComponent("myself.json")
    let state: PauseState
    do {
      state = PauseState.restore(try Data(contentsOf: url))
    } catch CocoaError.fileReadNoSuchFile {
      // A missing file after setup is a recovery case, unlike a fresh installation.
      return UserDefaults(suiteName: group)?.bool(forKey: savedKey) == true ? PauseState.restore(Data()) : PauseState()
    }
    guard (try? Pick.selection(state.activeTokens)) != nil else {
      return PauseState.restore(Data())
    }
    return state
  }

  /// Serialize app and extension edits. Always read fresh deadlines under the same lock.
  static func change(authorized: Bool = true,
                     _ edit: (inout PauseState, Date) -> Void = { _, _ in }) throws -> PauseState {
    let api = ScreenTime()
    do {
      guard let folder = directory else { throw PauseState.Failure.corrupt }
      let fd = open(folder.appendingPathComponent("myself.lock").path, O_CREAT | O_RDWR, 0o600)
      guard fd >= 0 else { throw PauseState.Failure.corrupt }
      defer { close(fd) }
      guard flock(fd, LOCK_EX) == 0 else { throw PauseState.Failure.corrupt }
      var state = try read(folder)
      let now = Date()
      let accepted = try state.applyChange(at: now, calendar: .current, authorized: authorized, using: api) {
        edit(&$0, now)
      }
      try JSONEncoder().encode(state).write(to: folder.appendingPathComponent("myself.json"),
                                           options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
      UserDefaults(suiteName: group)?.set(true, forKey: savedKey)
      guard accepted else { throw Failure.rejected(state.settings) }
      return state
    } catch let error as Failure {
      throw error
    } catch {
      try? api.apply(.empty)
      throw error
    }
  }
}
