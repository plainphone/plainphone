// SPDX-License-Identifier: Apache-2.0
import ManagedSettings
import ManagedSettingsUI
import PlainphoneMyselfCore
import UIKit

final class ConfigurationExtension: ShieldConfigurationDataSource {
  override func configuration(shielding application: Application) -> ShieldConfiguration {
    shield(application.localizedDisplayName, application.token.flatMap { try? .app(Pick.encoded($0)) })
  }

  override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
    shield(application.localizedDisplayName, application.token.flatMap { try? .app(Pick.encoded($0)) }, category)
  }

  override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
    shield(webDomain.domain, webDomain.token.flatMap { try? .domain(Pick.encoded($0)) })
  }

  override func configuration(shielding webDomain: WebDomain, in category: ActivityCategory) -> ShieldConfiguration {
    shield(webDomain.domain, webDomain.token.flatMap { try? .domain(Pick.encoded($0)) }, category)
  }

  private func shield(_ name: String?, _ pick: Pick?, _ category: ActivityCategory? = nil) -> ShieldConfiguration {
    let state = Session.directory.flatMap { try? Session.read($0) } ?? PauseState()
    let group: Pick? = category?.token.flatMap { try? .category(Pick.encoded($0)) }
    let waiting = [pick, group].compactMap { $0 }.contains(where: state.waiting)
    var message = waiting ? words("breathe", state.settings.waitSeconds) : words("moment")
    if category != nil { message += " " + words("wholeCategory") }
    return ShieldConfiguration(
      backgroundColor: Palette.paper,
      icon: UIImage(systemName: "pause.circle")?.withTintColor(Palette.ink, renderingMode: .alwaysOriginal),
      title: .init(text: name ?? "Plainphone", color: Palette.ink),
      subtitle: .init(text: message, color: Palette.pencil),
      primaryButtonLabel: .init(text: words("later"), color: Palette.paper),
      primaryButtonBackgroundColor: Palette.ink,
      secondaryButtonLabel: .init(text: words("openFor", state.settings.openMinutes), color: Palette.ink))
  }
}
