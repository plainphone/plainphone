// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import ExtensionKit
import FamilyControls
import ManagedSettings
import SwiftUI

@main
struct ReportExtension: DeviceActivityReportExtension {
  var body: some DeviceActivityReportScene {
    Summary { SummaryView(usage: $0) }
  }
}

struct Totals {
  var seconds: TimeInterval = 0
  var pickups = 0
  var empty: Bool { seconds == 0 && pickups == 0 }
}

struct UsageSummary {
  var week = Totals()
  var today = Totals()
  var applications: [Application: TimeInterval] = [:]
}

struct Summary: DeviceActivityReportScene {
  let context = DeviceActivityReport.Context("Summary")
  let content: (UsageSummary) -> SummaryView

  func makeConfiguration(representing data: DeviceActivityResults<DeviceActivityData>) async -> UsageSummary {
    var result = UsageSummary()
    for await device in data {
      for await segment in device.activitySegments {
        let today = Calendar.current.isDateInToday(segment.dateInterval.start)
        var pickups = segment.totalPickupsWithoutApplicationActivity
        for await category in segment.categories {
          for await app in category.applications {
            pickups += app.numberOfPickups
            if today && app.totalActivityDuration > 0 {
              result.applications[app.application, default: 0] += app.totalActivityDuration
            }
          }
        }
        result.week.seconds += segment.totalActivityDuration
        result.week.pickups += pickups
        if today {
          result.today.seconds += segment.totalActivityDuration
          result.today.pickups += pickups
        }
      }
    }
    return result
  }
}

struct SummaryView: View {
  let usage: UsageSummary

  private func duration(_ seconds: TimeInterval) -> String {
    Duration.seconds(seconds).formatted(.units(allowed: [.hours, .minutes, .seconds],
                                                width: .abbreviated, maximumUnitCount: 2))
  }

  private func totals(_ title: String, _ values: Totals) -> some View {
    VStack(alignment: .leading, spacing: 6) {
      Text(title).font(.headline)
      if values.empty {
        Text(words("empty"))
      } else {
        Text(duration(values.seconds)).font(.title.bold()).monospacedDigit()
        Text(words("pickups", values.pickups))
      }
    }
    .padding(16).frame(maxWidth: .infinity, alignment: .leading)
    .background(Color(Palette.sheet), in: RoundedRectangle(cornerRadius: 6))
  }

  var body: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 16) {
        Text(words("screenTime")).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
        Text(words("pickupNote")).foregroundStyle(Color(Palette.pencil))
        totals(words("today"), usage.today)
        totals(words("week"), usage.week)
        if !usage.applications.isEmpty {
          Text(words("top")).font(.headline)
          ForEach(usage.applications.sorted { $0.value > $1.value }.prefix(5), id: \.key) { entry in
            VStack(alignment: .leading, spacing: 4) {
              if let token = entry.key.token { Label(token) }
              else { Text(entry.key.localizedDisplayName ?? words("app")) }
              Text(duration(entry.value)).foregroundStyle(Color(Palette.pencil))
            }.accessibilityElement(children: .combine)
          }
        }
      }
      .foregroundStyle(Color(Palette.ink))
    }
  }
}
