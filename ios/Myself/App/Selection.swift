// SPDX-License-Identifier: Apache-2.0
import FamilyControls
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

extension Pick {
  static func picks(_ selection: FamilyActivitySelection) throws -> Set<Pick> {
    var result = Set<Pick>()
    for token in selection.applicationTokens { result.insert(.app(try encoded(token))) }
    for token in selection.categoryTokens { result.insert(.category(try encoded(token))) }
    for token in selection.webDomainTokens { result.insert(.domain(try encoded(token))) }
    return result
  }

  static func selection(_ picks: Set<Pick>) throws -> FamilyActivitySelection {
    let tokens = try TokenSets(picks)
    var result = FamilyActivitySelection(includeEntireCategory: false)
    result.applicationTokens = tokens.applicationTokens
    result.categoryTokens = tokens.categoryTokens
    result.webDomainTokens = tokens.webDomainTokens
    return result
  }
}
