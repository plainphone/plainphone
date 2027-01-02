// SPDX-License-Identifier: Apache-2.0
import Foundation

/// Local minutes since Sunday midnight. A wrapped end may extend into the next week.
public struct Interval: Equatable {
  public let start: Int
  public let end: Int
  public var daily = false

  public func components(_ minute: Int) -> DateComponents {
    var parts = DateComponents(hour: minute / 60 % 24, minute: minute % 60, second: 0)
    if !daily { parts.weekday = minute / 1440 % 7 + 1 }
    return parts
  }
}

public struct Window: Codable, Equatable, Identifiable {
  public let id: UUID
  public var start: Int
  public var end: Int
  public var days: Set<Int> // Calendar weekday, Sunday = 1

  public init(start: Int = 1320, end: Int = 420, days: Set<Int> = Set(1...7)) {
    id = UUID()
    self.start = start
    self.end = end
    self.days = days
  }

  public func contains(_ date: Date, _ calendar: Calendar) -> Bool {
    let now = calendar.component(.hour, from: date) * 60 + calendar.component(.minute, from: date)
    let day = calendar.component(.weekday, from: date)
    if end > start { return days.contains(day) && (start..<end).contains(now) }
    return (days.contains(day) && now >= start)
      || (days.contains(day == 1 ? 7 : day - 1) && now < end)
  }

  public enum Invalid: Error { case time, tooMany }

  /// Union on a circular week, then replace seven identical occurrences with one daily alarm.
  /// A fully covered week needs no boundary callbacks.
  public static func compile(_ windows: [Window]) throws -> [Interval] {
    guard !windows.isEmpty else { throw Invalid.time }
    let week = 7 * 1440
    var pieces = [Interval]()
    for window in windows {
      guard (0..<1440).contains(window.start), (0..<1440).contains(window.end),
            !window.days.isEmpty, window.days.isSubset(of: 1...7) else { throw Invalid.time }
      let duration = window.end > window.start ? window.end - window.start : 1440 + window.end - window.start
      guard duration >= 15 else { throw Invalid.time }
      for day in window.days {
        let start = (day - 1) * 1440 + window.start
        let end = start + duration
        pieces.append(Interval(start: start, end: min(end, week)))
        if end > week { pieces.append(Interval(start: 0, end: end - week)) }
      }
    }

    var merged = [Interval]()
    for piece in pieces.sorted(by: { $0.start < $1.start }) {
      if let last = merged.last, piece.start <= last.end {
        merged[merged.count - 1] = Interval(start: last.start, end: max(last.end, piece.end))
      } else {
        merged.append(piece)
      }
    }
    if merged.first?.start == 0 && merged.last?.end == week {
      if merged.count == 1 { return [] }
      let first = merged.removeFirst()
      let last = merged.removeLast()
      merged.append(Interval(start: last.start, end: week + first.end))
    }

    var result = [Interval]()
    while !merged.isEmpty {
      let first = merged.removeFirst()
      let matches: (Interval) -> Bool = {
        $0.start % 1440 == first.start % 1440 && $0.end - $0.start == first.end - first.start
      }
      if merged.filter(matches).count == 6 {
        merged.removeAll(where: matches)
        result.append(Interval(start: first.start, end: first.end, daily: true))
      } else {
        result.append(first)
      }
      // Reserve one of the 20 activities for the earliest pending opening deadline.
      guard result.count < 20 else { throw Invalid.tooMany }
    }
    return result
  }
}
