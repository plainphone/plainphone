// SPDX-License-Identifier: Apache-2.0
import FamilyControls
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

extension Pick {
  static func encoded<T: Encodable>(_ token: T) throws -> Data {
    let encoder = JSONEncoder()
    encoder.outputFormatting = .sortedKeys
    return try encoder.encode(token)
  }

  static func picks(_ selection: FamilyActivitySelection) throws -> Set<Pick> {
    var result = Set<Pick>()
    for token in selection.applicationTokens { result.insert(.app(try encoded(token))) }
    for token in selection.categoryTokens { result.insert(.category(try encoded(token))) }
    for token in selection.webDomainTokens { result.insert(.domain(try encoded(token))) }
    return result
  }

  static func selection(_ picks: Set<Pick>) throws -> FamilyActivitySelection {
    var result = FamilyActivitySelection(includeEntireCategory: false)
    let decoder = JSONDecoder()
    for pick in picks {
      switch pick {
      case .app(let data):
        result.applicationTokens.insert(try decoder.decode(ApplicationToken.self, from: data))
      case .category(let data):
        result.categoryTokens.insert(try decoder.decode(ActivityCategoryToken.self, from: data))
      case .domain(let data):
        result.webDomainTokens.insert(try decoder.decode(WebDomainToken.self, from: data))
      }
    }
    return result
  }
}
