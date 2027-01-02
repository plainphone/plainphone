// SPDX-License-Identifier: Apache-2.0
import Foundation

public enum Pick: Hashable, Codable {
  case app(Data), category(Data), domain(Data)

  public func sameKind(as other: Pick) -> Bool {
    switch (self, other) {
    case (.app, .app), (.domain, .domain), (.category, .category): return true
    default: return false
    }
  }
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

  public static func fits(_ tokens: Set<Pick>) -> Bool {
    var apps = 0, groups = 0, domains = 0
    for token in tokens {
      switch token {
      case .app: apps += 1
      case .category: groups += 1
      case .domain: domains += 1
      }
    }
    return max(apps, groups, domains) <= 50
  }

  public var categories: Set<Pick> {
    picks.filter { if case .category = $0 { return true }; return false }
  }

  public func matchingPick(for pick: Pick, identifier: String?, lookup: (Pick) -> String?) -> Pick? {
    if picks.contains(pick) { return pick }
    guard let identifier, !identifier.isEmpty else { return nil }
    return picks.first { pick.sameKind(as: $0) && lookup($0)?.lowercased() == identifier.lowercased() }
  }
}

public enum PermissionState { case unknown, approved, denied }

public enum ReturnAlarm {
  public enum Failure: Error { case unverified }

  // Leave room for an early callback and for registering two close deadlines.
  public static func start(deadline: Date, now: Date) -> Date {
    Date(timeIntervalSince1970: ceil(max(deadline, now).timeIntervalSince1970) + 2)
  }

  public static func matches(_ start: Date?, listed: Bool, deadline: Date) -> Bool {
    guard listed else { return false }
    guard let start else { return true }
    return abs(start.timeIntervalSince(deadline)) <= 60
  }

  public static func install(at deadline: Date, register: (Bool) throws -> (start: Date?, listed: Bool)) throws {
    for local in [false, true] {
      if let result = try? register(local),
         matches(result.start, listed: result.listed, deadline: deadline) { return }
    }
    throw Failure.unverified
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
  func prepare(_ plan: Plan) throws
  func apply(_ plan: Plan) throws
}

public struct PauseState: Codable, Equatable {
  public var settings = Settings()
  public private(set) var unreadable = false
  private var attempts = [Pick: Date]()
  private var unknownAttempt: Date?
  private var deadlines = [Pick: Date]()
  public init() {}

  public enum Response { case waiting, opened, close, retry }
  public enum Failure: Error { case corrupt, limit }

  public static func decode(_ data: Data) throws -> Self {
    let state = try JSONDecoder().decode(Self.self, from: data)
    let settings = state.settings
    guard Settings.waits.contains(settings.waitSeconds),
          Settings.durations.contains(settings.openMinutes),
          Set(settings.windows.map(\.id)).count == settings.windows.count else { throw Failure.corrupt }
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
    if settings.picks != newSettings.picks {
      let sameCategories = settings.categories == newSettings.categories && !newSettings.categories.isEmpty
      deadlines = deadlines.filter { token, _ in
        if newSettings.picks.contains(token) { return true }
        return sameCategories && !settings.picks.contains(token)
      }
      clearAttempts()
    } else if settings.waitSeconds != newSettings.waitSeconds {
      clearAttempts()
    }
    settings = newSettings
    unreadable = false
  }

  public var activeTokens: Set<Pick> {
    settings.picks.union(attempts.keys).union(deadlines.keys)
  }

  private func valid(_ first: Date, at now: Date) -> Bool {
    (0..<60).contains(now.timeIntervalSince(first))
  }

  private mutating func clearAttempts() {
    attempts.removeAll()
    unknownAttempt = nil
  }

  public mutating func respectOffMarker(_ marker: String?, resuming: String? = nil) {
    if let marker, marker != resuming { turnOff() }
  }

  public mutating func turnOff() {
    settings.enabled = false
    clearAttempts()
    deadlines.removeAll()
  }

  public func waiting(for pick: Pick?, at now: Date) -> Bool {
    if let pick, let exact = attempts[pick], valid(exact, at: now) { return true }
    return unknownAttempt.map { valid($0, at: now) } ?? false
  }

  public mutating func cancel(_ pick: Pick) {
    if attempts.removeValue(forKey: pick) == nil { unknownAttempt = nil }
  }

  public mutating func press(_ pick: Pick, at now: Date, individual: Bool? = nil, matched: Pick? = nil) -> Response {
    guard settings.enabled, !unreadable else { return .close }
    let exact = settings.picks.contains(pick)
    let targets: Set<Pick>
    if exact {
      targets = [pick]
    } else if case .category = pick {
      targets = settings.categories
    } else if individual == true || settings.categories.isEmpty {
      let candidates = settings.picks.filter { pick.sameKind(as: $0) }
      if let matched, candidates.contains(matched) { targets = [matched] }
      else { targets = candidates }
    } else if individual == nil && settings.picks.contains(where: { pick.sameKind(as: $0) }) {
      // With mixed selections, ask iOS to redraw before guessing the shield's scope.
      if waiting(for: pick, at: now) { return .retry }
      unknownAttempt = now
      return .waiting
    } else {
      // An individual callback for a category member needs only an exception.
      targets = [pick]
    }
    guard !targets.isEmpty else { return .close }
    if targets.allSatisfy({ token in
      guard let end = deadlines[token] else { return false }
      return end > now && end.timeIntervalSince(now) <= 900
    }) { return .opened }
    if let first = attempts[pick], !valid(first, at: now) { attempts[pick] = nil }
    guard let first = attempts[pick] ?? unknownAttempt, valid(first, at: now) else {
      if exact { attempts[pick] = now } else { unknownAttempt = now }
      return .waiting
    }
    guard now.timeIntervalSince(first) >= Double(settings.waitSeconds) else { return .waiting }
    cancel(pick)
    let end = now.addingTimeInterval(Double(settings.openMinutes * 60))
    for token in targets { deadlines[token] = end }
    return .opened
  }

  /// Verify monitoring before committing an opening. A failed save must never lift a shield.
  public mutating func applyChange(at now: Date, calendar: Calendar, permission: PermissionState,
                                   using api: ScreenTimeApplying, persist: (Self) throws -> Void = { _ in },
                                   edit: (inout Self) -> Void) throws -> Bool {
    var candidate = self
    edit(&candidate)
    let plan = try candidate.plan(at: now, calendar: calendar, permission: permission)
    guard let plan else {
      try persist(candidate)
      self = candidate
      return true
    }
    var previous = self
    let fallback = try? previous.plan(at: now, calendar: calendar, permission: permission)
    // Restore expired shields before scheduling can retire the old alarm.
    if let fallback, previous.deadlines != deadlines || fallback == plan {
      try api.apply(fallback)
    }
    do {
      try api.prepare(plan)
    } catch {
      if let fallback {
        try previous.restoreMonitoring(fallback, failed: plan, using: api, persist: persist)
        self = previous
      }
      return false
    }
    do {
      try persist(candidate)
    } catch {
      if let fallback, fallback != plan {
        try previous.restoreMonitoring(fallback, using: api, persist: persist)
        self = previous
      }
      throw error
    }
    do {
      if fallback != plan { try api.apply(plan) }
      self = candidate
      return true
    } catch {
      let rollback = Result { try persist(previous) }
      if let fallback {
        try previous.restoreMonitoring(fallback, using: api, persist: persist)
        self = previous
      }
      try rollback.get()
      return false
    }
  }

  private mutating func restoreMonitoring(_ fallback: Plan, failed: Plan? = nil,
                                          using api: ScreenTimeApplying, persist: (Self) throws -> Void) throws {
    if fallback != failed, (try? api.prepare(fallback)) != nil {
      try api.apply(fallback)
      return
    }
    // A surviving opening without a return alarm could last indefinitely.
    var closed = fallback
    if !closed.exceptions.isEmpty { closed.shields = settings.picks }
    closed.exceptions.removeAll()
    closed.nextDeadline = nil
    try api.apply(closed)
    if !deadlines.isEmpty {
      deadlines.removeAll()
      try persist(self)
      try? api.prepare(closed)
    }
  }

  public mutating func refresh(at now: Date, calendar: Calendar, permission: PermissionState,
                               using api: ScreenTimeApplying) throws {
    let accepted = try applyChange(at: now, calendar: calendar, permission: permission, using: api) { _ in }
    if !accepted { throw ReturnAlarm.Failure.unverified }
  }

  /// Callbacks are prompts to read the clock, never instructions to flip the shield.
  private mutating func plan(at now: Date, calendar: Calendar, permission: PermissionState) throws -> Plan? {
    guard settings.enabled, !unreadable, !settings.picks.isEmpty, permission != .denied else {
      clearAttempts()
      deadlines.removeAll()
      return .empty
    }
    guard permission == .approved else { return nil }
    guard Settings.fits(settings.picks) else { throw Failure.limit }
    attempts = attempts.filter { valid($0.value, at: now) }
    if let first = unknownAttempt, !valid(first, at: now) { unknownAttempt = nil }
    deadlines = deadlines.filter { $0.value > now && $0.value.timeIntervalSince(now) <= 900 }
    var plan = Plan.empty
    plan.nextDeadline = deadlines.values.min()
    if !settings.always { plan.windows = try Window.compile(settings.windows) }
    if settings.always || settings.windows.contains(where: { $0.contains(now, calendar) }) {
      plan.exceptions = Set(deadlines.keys)
      guard Settings.fits(plan.exceptions) else { throw Failure.limit }
      plan.shields = settings.picks.subtracting(plan.exceptions)
    } else {
      clearAttempts()
    }
    return plan
  }
}
