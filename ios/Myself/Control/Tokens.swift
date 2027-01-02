// SPDX-License-Identifier: Apache-2.0
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

extension Pick {
  static func encoded<T: Encodable>(_ token: T) throws -> Data {
    let encoder = JSONEncoder()
    encoder.outputFormatting = .sortedKeys
    return try encoder.encode(token)
  }
}

struct TokenSets {
  var applicationTokens = Set<ApplicationToken>()
  var categoryTokens = Set<ActivityCategoryToken>()
  var webDomainTokens = Set<WebDomainToken>()

  init(_ picks: Set<Pick>) throws {
    let decoder = JSONDecoder()
    for pick in picks {
      switch pick {
      case .app(let data):
        applicationTokens.insert(try decoder.decode(ApplicationToken.self, from: data))
      case .category(let data):
        categoryTokens.insert(try decoder.decode(ActivityCategoryToken.self, from: data))
      case .domain(let data):
        webDomainTokens.insert(try decoder.decode(WebDomainToken.self, from: data))
      }
    }
  }
}
