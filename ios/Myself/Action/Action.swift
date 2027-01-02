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
    let opening = action == .secondaryButtonPressed
    guard let pick else {
      Session.openingError = opening ? .unavailable : nil
      return opening ? .defer : .close
    }
    do {
      var result = ShieldActionResponse.close
      var error: Session.OpeningError?
      _ = try Session.change { state, now in
        if opening {
          let hint = Session.shieldContext
          let individual = hint?.token.sameKind(as: pick) == true ? hint?.individual : nil
          let matched = hint?.token == pick ? hint?.matched : nil
          switch state.press(pick, at: now, individual: individual, matched: matched) {
          case .waiting: result = .defer
          case .retry:
            error = .unavailable
            result = .defer
          case .opened: result = .none
          case .close: result = .close
          }
        } else {
          state.cancel(pick)
        }
      }
      Session.openingError = error
      return result
    } catch PauseState.Failure.limit {
      Session.openingError = opening ? .limit : nil
      return opening ? .defer : .close
    } catch {
      Session.openingError = opening ? .unavailable : nil
      return opening ? .defer : .close
    }
  }
}
