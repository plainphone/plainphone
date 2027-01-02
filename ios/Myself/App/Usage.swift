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
    if !model.allowed || model.preview != nil {
      Page(words("screenTime")) {
        Note(words("pickupNote"))
        if model.allowed { Note(words("empty")) }
        else { Permission() }
      }
    } else {
      DeviceActivityReport(.init("Summary"), filter: filter)
        .id(date)
        .onChange(of: phase) { if phase == .active { date = Date() } }
        .padding(.horizontal, 22)
        .background(Color(Palette.paper))
        .navigationBarTitleDisplayMode(.inline)
    }
  }
}
