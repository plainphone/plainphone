// SPDX-License-Identifier: Apache-2.0
import FamilyControls
import PlainphoneMyselfCore
import SwiftUI

@MainActor @Observable
final class Model {
  var settings = Settings()
  private var permission = PermissionState.unknown
  private let queue = DispatchQueue(label: "org.plainphone.app.session", qos: .userInitiated)
  private var revision = 0
  var allowed: Bool { permission == .approved }
  var denied: Bool { permission == .denied }
  var permissionError: String?
  var loadFailed = false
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

  func load() {
    #if DEBUG && targetEnvironment(simulator)
    if let preview {
      if !ready && preview != "setup" {
        settings.setupComplete = true
        settings.enabled = true
        settings.picks = [.category(Data([1]))]
        settings.always = false
        settings.windows = [Window(start: 1320, end: 420, days: [2,3,4,5,6])]
        permission = .approved
      }
      ready = true
      return
    }
    #endif
    let status = AuthorizationCenter.shared.authorizationStatus
    switch status {
    case .approved: permission = .approved
    case .denied: permission = .denied
    default:
      if #available(iOS 26.4, *), status == .approvedWithDataAccess { permission = .approved }
      else { permission = .unknown }
    }
    if allowed { permissionError = nil }
    sync(nil)
  }

  func save(completion: (() -> Void)? = nil, _ edit: (inout Settings) -> Void) {
    var next = settings
    edit(&next)
    sync(next, completion: completion)
  }

  func stop() {
    if preview != nil { settings.enabled = false; return }
    settings.enabled = false
    let marker = Session.markOff()
    let clear = DispatchWorkItem { ScreenTime().clear() }
    DispatchQueue.global(qos: .userInitiated).async(execute: clear)
    sync(nil, stop: (marker, clear))
  }

  private func sync(_ next: Settings?, stop: (String, DispatchWorkItem)? = nil,
                    completion: (() -> Void)? = nil) {
    #if DEBUG && targetEnvironment(simulator)
    if preview != nil {
      if let next { settings = next }
      completion?()
      return
    }
    #endif
    revision += 1
    let ticket = revision
    let status = permission
    let resume = next?.enabled == true && !settings.enabled ? Session.offMarker : nil
    let previous = settings
    if let next, next.setupComplete == settings.setupComplete { settings = next }
    queue.async { [queue] in
      // Clear independently of older work, then serialize the file update.
      stop?.1.wait()
      let markerFailed = stop.map { !Session.confirmOff($0.0) } ?? false
      let api = ScreenTime()
      let result = Result {
        try Session.change(permission: status, resumeMarker: resume, editing: next != nil || stop != nil,
                           using: api) { state, _ in
          if stop != nil { state.turnOff() }
          else if let next { state.update(next) }
        }
      }
      DispatchQueue.main.async {
        guard self.revision == ticket else { return }
        switch result {
        case .success(let state):
          self.settings = state.settings
          self.loadFailed = false
          self.notice = state.unreadable ? words("readError") : nil
          if !state.unreadable { completion?() }
        case .failure(let error):
          self.settings = previous
          switch error {
          case Session.Failure.rejected(let saved):
            self.settings = saved
            self.notice = words("rejected")
          case Session.Failure.overLimit(let saved):
            self.settings = saved
            self.notice = words("limit")
          case PauseState.Failure.limit:
            self.notice = words("limit")
          default:
            self.notice = words("applyError")
            if !self.ready { self.loadFailed = true }
          }
        }
        if markerFailed { self.notice = words("offError") }
        self.ready = true
      }
      // The store can lag behind a successful write. Never delay the UI or an extension.
      if case .success(let state) = result, !api.matchesStore() {
        queue.asyncAfter(deadline: .now() + 0.5) {
          guard !api.matchesStore(), !Session.blocked, let folder = Session.directory,
                (try? Session.read(folder)) == state else { return }
          DispatchQueue.main.async {
            guard self.revision == ticket, self.notice == nil else { return }
            self.notice = words("storeNotice")
          }
        }
      }
    }
  }

  func request() async {
    #if DEBUG && targetEnvironment(simulator)
    if preview != nil { permission = .approved; return }
    #endif
    requesting = true
    permissionError = nil
    defer { requesting = false }
    do {
      try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
    } catch FamilyControlsError.authenticationMethodUnavailable {
      permissionError = words("passcode")
    } catch FamilyControlsError.invalidAccountType {
      permissionError = words("account")
    } catch FamilyControlsError.networkError {
      permissionError = words("network")
    } catch FamilyControlsError.authorizationConflict {
      permissionError = words("conflict")
    } catch FamilyControlsError.restricted {
      permissionError = words("restricted")
    } catch FamilyControlsError.authorizationCanceled {
      permissionError = words("canceled")
    } catch {
      permissionError = words("authError")
    }
    load()
  }

  func choose(_ selection: FamilyActivitySelection) {
    do {
      let picks = try Pick.picks(selection)
      guard Settings.fits(picks) else { notice = words("limit"); return }
      if picks != settings.picks { save { $0.picks = picks } }
    } catch { notice = words("applyError") }
  }

  var summary: String {
    if settings.picks.isEmpty { return words("nothing") }
    return words("chosen", settings.picks.count)
  }
}
