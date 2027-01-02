// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import Foundation
import PlainphoneMyselfCore

enum Monitoring {
  private static let prefix = "myself."

  private static func owned(_ center: DeviceActivityCenter) -> [DeviceActivityName] {
    center.activities.filter { $0.rawValue.hasPrefix(prefix) }
  }

  static func stop() {
    let center = DeviceActivityCenter()
    let names = owned(center)
    if !names.isEmpty { center.stopMonitoring(names) }
  }

  static func schedule(_ plan: Plan) throws {
    let center = DeviceActivityCenter()
    var desired = [DeviceActivityName: DeviceActivitySchedule]()
    for window in plan.windows {
      let key = "window.\(window.start).\(window.end).\(window.daily)"
      desired[DeviceActivityName(prefix + key)] = DeviceActivitySchedule(
        intervalStart: window.components(window.start),
        intervalEnd: window.components(window.end),
        repeats: true)
    }

    // Only the earliest expiry needs a slot. Its callback schedules the next one.
    if let deadline = plan.nextDeadline {
      let second = ceil(deadline.timeIntervalSince1970)
      let start = Date(timeIntervalSince1970: second)
      var calendar = Calendar(identifier: .gregorian)
      calendar.timeZone = TimeZone(secondsFromGMT: 0)!
      func absolute(_ date: Date) -> DateComponents {
        calendar.dateComponents([.calendar, .timeZone, .year, .month, .day, .hour, .minute, .second], from: date)
      }
      desired[DeviceActivityName(prefix + "return.\(second)")] = DeviceActivitySchedule(
        intervalStart: absolute(start), intervalEnd: absolute(start.addingTimeInterval(16 * 60)), repeats: false)
    }

    // Starting a schedule can immediately call the monitor. Keep unchanged schedules alive.
    let existing = Set(owned(center))
    let retired = existing.subtracting(desired.keys)
    if !retired.isEmpty { center.stopMonitoring(Array(retired)) }
    for (name, schedule) in desired where !existing.contains(name) {
      try center.startMonitoring(name, during: schedule)
    }
  }
}
