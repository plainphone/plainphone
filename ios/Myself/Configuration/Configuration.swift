// SPDX-License-Identifier: Apache-2.0
import Foundation
import ManagedSettings
import ManagedSettingsUI
import PlainphoneMyselfCore
import UIKit

final class ConfigurationExtension: ShieldConfigurationDataSource {
  override func configuration(shielding application: Application) -> ShieldConfiguration {
    shield(application.localizedDisplayName, application.token.flatMap { try? .app(Pick.encoded($0)) },
           identifier: application.bundleIdentifier, warning: words("allApps"))
  }

  override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
    shield(application.localizedDisplayName, application.token.flatMap { try? .app(Pick.encoded($0)) }, category)
  }

  override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
    shield(webDomain.domain, webDomain.token.flatMap { try? .domain(Pick.encoded($0)) },
           identifier: webDomain.domain, warning: words("allSites"))
  }

  override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
    shield(webDomain.domain, webDomain.token.flatMap { try? .domain(Pick.encoded($0)) }, category)
  }

  private func shield(_ name: String?, _ pick: Pick?, _ category: ActivityCategory? = nil,
                      identifier: String? = nil, warning: String? = nil) -> ShieldConfiguration {
    let state = Session.blocked ? nil : Session.directory.flatMap { try? Session.read($0) }
    let settings = state.flatMap { $0.unreadable || !$0.settings.enabled ? nil : $0.settings }
    let group: Pick? = category?.token.flatMap { try? .category(Pick.encoded($0)) }
    let now = Date()
    let waiting = [pick, group].contains { state?.waiting(for: $0, at: now) == true }
    var message = words("moment")
    if let settings, waiting { message = words("breathe", settings.waitSeconds) }
    let error = Session.openingError
    if error != nil || settings == nil { message = words("openError") }
    if error == .limit { message = words("exceptionLimit") }
    if let warning { message += " " + warning }
    Session.shieldContext = pick.map { token in
      let matched = settings?.matchingPick(for: token, identifier: identifier) { $0.identifier }
      return Session.ShieldContext(token: token, individual: category == nil, matched: matched, shown: now)
    }
    if let settings, category != nil {
      let multiple = settings.categories.count > 1
      let matched = group.map { settings.picks.contains($0) } ?? false
      if multiple && !matched { message += " " + words("allCategories") }
      else if multiple { message += " " + words("categoryFallback") }
      else { message += " " + words("wholeCategory") }
    }
    return ShieldConfiguration(
      backgroundColor: Palette.paper,
      icon: UIImage(systemName: "pause.circle")?.withTintColor(Palette.ink, renderingMode: .alwaysOriginal),
      title: .init(text: name ?? "Plainphone", color: Palette.ink),
      subtitle: .init(text: message, color: Palette.pencil),
      primaryButtonLabel: .init(text: words("later"), color: Palette.paper),
      primaryButtonBackgroundColor: Palette.ink,
      secondaryButtonLabel: .init(text: settings.map { words("openFor", $0.openMinutes) } ?? words("retry"), color: Palette.ink))
  }
}
