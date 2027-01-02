// SPDX-License-Identifier: Apache-2.0
import Foundation
import ManagedSettings
import PlainphoneMyselfCore

extension Pick {
  // Only the shield configuration extension can see these identifiers.
  var identifier: String? {
    let decoder = JSONDecoder()
    switch self {
    case .app(let data):
      guard let token = try? decoder.decode(ApplicationToken.self, from: data) else { return nil }
      return Application(token: token).bundleIdentifier
    case .domain(let data):
      guard let token = try? decoder.decode(WebDomainToken.self, from: data) else { return nil }
      return WebDomain(token: token).domain
    case .category: return nil
    }
  }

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
