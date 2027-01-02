// SPDX-License-Identifier: Apache-2.0
import Foundation

public enum Pick: Hashable, Codable {
  case app(Data), category(Data), domain(Data)
}

public struct Settings: Codable, Equatable {
  public var setupComplete = false
  public var enabled = false
  public var picks = Set<Pick>()
  public var always = true
  public var windows = [Window()]
  public static let waits = [5, 10, 20, 30]
  public static let durations = [5, 10, 15]
  public var waitSeconds = 10
  public var openMinutes = 5
  public init() {}

  // A shield action can identify an individual member of a selected category.
  func covers(_ token: Pick) -> Bool {
    if picks.contains(token) { return true }
    if case .category = token { return false }
    return picks.contains { if case .category = $0 { return true }; return false }
  }
}

public struct Plan: Equatable {
  public var shields = Set<Pick>()
  public var exceptions = Set<Pick>()
  public var windows = [Interval]()
  public var nextDeadline: Date?
  public static let empty = Plan()
}

public protocol ScreenTimeApplying {
  func apply(_ plan: Plan) throws
}

public struct PauseState: Codable {
  public var settings = Settings()
  public private(set) var unreadable = false
  private var attempts = [Pick: Date]()
  private var deadlines = [Pick: Date]()
  public init() {}

  public enum Response { case waiting, opened, close }
  public enum Failure: Error { case corrupt }

  public static func decode(_ data: Data) throws -> Self {
    let state = try JSONDecoder().decode(Self.self, from: data)
    let settings = state.settings
    guard Settings.waits.contains(settings.waitSeconds),
          Settings.durations.contains(settings.openMinutes),
          Set(settings.windows.map(\.id)).count == settings.windows.count,
          state.attempts.keys.allSatisfy(settings.covers),
          state.deadlines.keys.allSatisfy(settings.covers) else { throw Failure.corrupt }
    _ = try Window.compile(settings.windows)
    return state
  }

  public static func restore(_ data: Data?) -> Self {
    guard let data else { return Self() }
    if let valid = try? decode(data) { return valid }
    var empty = Self()
    empty.unreadable = true
    return empty
  }

  public mutating func update(_ newSettings: Settings) {
    if settings.waitSeconds != newSettings.waitSeconds { attempts.removeAll() }
    settings = newSettings
    unreadable = false
  }

  public var activeTokens: Set<Pick> {
    settings.picks.union(attempts.keys).union(deadlines.keys)
  }

  public func waiting(for pick: Pick) -> Bool { attempts[pick] != nil }
  public mutating func cancel(_ pick: Pick) { attempts[pick] = nil }

  public mutating func press(_ pick: Pick, at now: Date) -> Response {
    guard settings.enabled, settings.covers(pick), !unreadable else { return .close }
    if let end = deadlines[pick], end > now { return .opened }
    guard let first = attempts[pick], first <= now else {
      attempts[pick] = now
      return .waiting
    }
    guard now.timeIntervalSince(first) >= Double(settings.waitSeconds) else { return .waiting }
    cancel(pick)
    deadlines[pick] = now.addingTimeInterval(Double(settings.openMinutes * 60))
    return .opened
  }

  /// Roll back an edit if iOS rejects a replacement schedule. The old plan is also
  /// recomputed against the clock so an expired opening cannot be restored.
  public mutating func applyChange(at now: Date, calendar: Calendar, authorized: Bool,
                                   using api: ScreenTimeApplying, edit: (inout Self) -> Void) throws -> Bool {
    var candidate = self
    edit(&candidate)
    do {
      try candidate.refresh(at: now, calendar: calendar, authorized: authorized, using: api)
      self = candidate
      return true
    } catch {
      try refresh(at: now, calendar: calendar, authorized: authorized, using: api)
      return false
    }
  }

  /// Callbacks are prompts to read the clock, never instructions to flip the shield.
  public mutating func refresh(at now: Date, calendar: Calendar, authorized: Bool,
                               using api: ScreenTimeApplying) throws {
    if !authorized || unreadable || settings.picks.isEmpty { settings.enabled = false }
    guard settings.enabled else {
      attempts.removeAll()
      deadlines.removeAll()
      try api.apply(.empty)
      return
    }

    attempts = attempts.filter { settings.covers($0.key) && $0.value <= now }
    deadlines = deadlines.filter { settings.covers($0.key) && $0.value > now }
    var plan = Plan.empty
    plan.nextDeadline = deadlines.values.min()
    if !settings.always { plan.windows = try Window.compile(settings.windows) }
    if settings.always || settings.windows.contains(where: { $0.contains(now, calendar) }) {
      plan.exceptions = Set(deadlines.keys)
      plan.shields = settings.picks.subtracting(plan.exceptions)
    } else {
      attempts.removeAll()
    }
    try api.apply(plan)
  }
}
