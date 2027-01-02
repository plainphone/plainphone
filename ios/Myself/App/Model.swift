// SPDX-License-Identifier: Apache-2.0
import FamilyControls
import PlainphoneMyselfCore
import SwiftUI

@MainActor @Observable
final class Model {
  var settings = Settings()
  var allowed = false
  var notice: String?
  var ready = false
  var requesting = false
  var preview: String? {
    #if DEBUG && targetEnvironment(simulator)
    let args = ProcessInfo.processInfo.arguments
    guard let index = args.firstIndex(of: "-Preview") else { return nil }
    return args.dropFirst(index + 1).first
    #else
    return nil
    #endif
  }

  var denied: Bool { AuthorizationCenter.shared.authorizationStatus == .denied }

  func load() {
    #if DEBUG && targetEnvironment(simulator)
    if let preview {
      if !ready && preview != "setup" {
        settings.setupComplete = true
        settings.enabled = true
        settings.picks = [.category(Data([1]))]
        settings.always = false
        settings.windows = [Window(start: 1320, end: 420, days: [2,3,4,5,6])]
        allowed = true
      }
      ready = true
      return
    }
    #endif
    let status = AuthorizationCenter.shared.authorizationStatus
    allowed = status == .approved
    if #available(iOS 26.4, *), status == .approvedWithDataAccess { allowed = true }
    sync(nil)
    ready = true
  }

  func save(_ edit: (inout Settings) -> Void) {
    var next = settings
    edit(&next)
    if !allowed || next.picks.isEmpty { next.enabled = false }
    sync(next)
  }

  private func sync(_ next: Settings?) {
    #if DEBUG && targetEnvironment(simulator)
    if preview != nil {
      if let next { settings = next }
      return
    }
    #endif
    do {
      let state = try Session.change(authorized: allowed) { state, _ in
        if let next { state.update(next) }
      }
      settings = state.settings
      notice = state.unreadable ? words("readError") : nil
    } catch Session.Failure.rejected(let previous) {
      settings = previous
      notice = words("rejected")
    } catch {
      settings.enabled = false
      notice = words("applyError")
    }
  }

  func request() async {
    #if DEBUG && targetEnvironment(simulator)
    if preview != nil { allowed = true; return }
    #endif
    requesting = true
    defer { requesting = false }
    try? await AuthorizationCenter.shared.requestAuthorization(for: .individual)
    load()
  }

  func choose(_ selection: FamilyActivitySelection) {
    do {
      let picks = try Pick.picks(selection)
      save { $0.picks = picks }
    } catch { notice = words("readError") }
  }

  var summary: String {
    if settings.picks.isEmpty { return words("nothing") }
    return words("chosen", settings.picks.count)
  }
}
