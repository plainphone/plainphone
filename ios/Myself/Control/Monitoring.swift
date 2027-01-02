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

    let existing = Set(owned(center))
    var needed = Set(desired.keys)
    let alarm = plan.nextDeadline.map {
      DeviceActivityName(prefix + "return.\(ceil($0.timeIntervalSince1970))")
    }
    if let alarm { needed.insert(alarm) }
    let retired = existing.subtracting(needed)
    if !retired.isEmpty { center.stopMonitoring(Array(retired)) }

    // Starting an ongoing interval can immediately call the monitor.
    for (name, schedule) in desired {
      if !existing.contains(name) || center.schedule(for: name) == nil {
        try center.startMonitoring(name, during: schedule)
      }
    }

    guard let deadline = plan.nextDeadline, let alarm else { return }
    if ReturnAlarm.matches(center.schedule(for: alarm)?.nextInterval?.start,
                           listed: existing.contains(alarm), deadline: deadline) { return }
    do {
      try ReturnAlarm.install(at: deadline) { local in
        let start = ReturnAlarm.start(deadline: deadline, now: Date())
        var utc = Calendar(identifier: .gregorian)
        utc.timeZone = TimeZone(secondsFromGMT: 0)!
        func parts(_ date: Date) -> DateComponents {
          let fields: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute, .second]
          if local { return Calendar.current.dateComponents(fields, from: date) }
          return utc.dateComponents(fields.union([.calendar, .timeZone]), from: date)
        }
        let schedule = DeviceActivitySchedule(intervalStart: parts(start),
                                              intervalEnd: parts(start.addingTimeInterval(16 * 60)),
                                              repeats: false)
        try center.startMonitoring(alarm, during: schedule)
        return (center.schedule(for: alarm)?.nextInterval?.start, center.activities.contains(alarm))
      }
    } catch {
      center.stopMonitoring([alarm])
      throw error
    }
  }
}
