// SPDX-License-Identifier: Apache-2.0
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

final class ActionExtension: ShieldActionDelegate {
  override func handle(action: ShieldAction, for application: ApplicationToken,
                       completionHandler: @escaping (ShieldActionResponse) -> Void) {
    completionHandler(respond(action, try? .app(Pick.encoded(application))))
  }

  override func handle(action: ShieldAction, for category: ActivityCategoryToken,
                       completionHandler: @escaping (ShieldActionResponse) -> Void) {
    completionHandler(respond(action, try? .category(Pick.encoded(category))))
  }

  override func handle(action: ShieldAction, for webDomain: WebDomainToken,
                       completionHandler: @escaping (ShieldActionResponse) -> Void) {
    completionHandler(respond(action, try? .domain(Pick.encoded(webDomain))))
  }

  private func respond(_ action: ShieldAction, _ pick: Pick?) -> ShieldActionResponse {
    guard let pick else { return .close }
    do {
      var result = ShieldActionResponse.close
      _ = try Session.change { state, now in
        if action == .secondaryButtonPressed {
          switch state.press(pick, at: now) {
          case .waiting: result = .defer
          case .opened: result = .none
          case .close: result = .close
          }
        } else {
          state.cancel(pick)
        }
      }
      return result
    } catch { return .close }
  }
}
