// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import SwiftUI

struct Usage: View {
  @Environment(Model.self) private var model
  @Environment(\.scenePhase) private var phase
  @State private var date = Date()

  private var filter: DeviceActivityFilter {
    let calendar = Calendar.current
    let today = calendar.startOfDay(for: date)
    let week = DateInterval(start: calendar.date(byAdding: .day, value: -6, to: today)!,
                            end: calendar.date(byAdding: .day, value: 1, to: today)!)
    return DeviceActivityFilter(segment: .daily(during: week), devices: .init([.iPhone]))
  }

  var body: some View {
    VStack(alignment: .leading, spacing: 16) {
      Text(words("screenTime")).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
      Note(words("pickupNote"))
      if !model.allowed {
        Permission()
      } else if model.preview != nil {
        Note(words("empty"))
      } else {
        DeviceActivityReport(.init("Summary"), filter: filter)
          .id(date)
          .onChange(of: phase) { if phase == .active { date = Date() } }
      }
      Spacer(minLength: 0)
    }
    .padding(.horizontal, 22)
    .frame(maxWidth: .infinity, alignment: .leading)
    .background(Color(Palette.paper))
    .navigationBarTitleDisplayMode(.inline)
  }
}
