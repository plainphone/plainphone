// SPDX-License-Identifier: Apache-2.0
import PlainphoneMyselfCore
import SwiftUI
import struct PlainphoneMyselfCore.Window

struct Times: View {
  @Environment(Model.self) private var model
  @Environment(\.dismiss) private var dismiss
  @State private var always: Bool
  @State private var windows: [Window]
  let setup: Bool

  init(settings: Settings, setup: Bool = false) {
    _always = State(initialValue: settings.always)
    _windows = State(initialValue: settings.windows)
    self.setup = setup
  }

  private var error: String? {
    guard !always else { return nil }
    do { _ = try Window.compile(windows); return nil }
    catch Window.Invalid.tooMany { return words("tooMany") }
    catch { return words("invalid") }
  }

  var body: some View {
    Page(words("when")) {
      Card {
        Button { always = true } label: { Row(title: words("always"), selected: always) }
        Divider()
        Button { always = false } label: { Row(title: words("times"), selected: !always) }
      }.buttonStyle(.plain)
      if !always {
        Note(words("overnight"))
        ForEach($windows) { $window in
          Card {
            WindowEditor(window: $window)
            if windows.count > 1 {
              Button(words("remove")) { windows.removeAll { $0.id == window.id } }
                .frame(minHeight: 44)
            }
          }
        }
        Button(words("add")) { windows.append(Window()) }.frame(minHeight: 44)
        if let error { Note(error) }
      }
      if let notice = model.notice { Note(notice) }
      Button(setup ? words("done") : words("save")) {
        model.save {
          $0.always = always
          if !always { $0.windows = windows }
          if setup { $0.enabled = true; $0.setupComplete = true }
        }
        if !setup && model.notice == nil { dismiss() }
      }
      .buttonStyle(Pill()).disabled(error != nil).opacity(error == nil ? 1 : 0.45)
    }
  }
}

private struct WindowEditor: View {
  @Binding var window: Window
  @Environment(\.calendar) private var calendar
  @Environment(\.dynamicTypeSize) private var type

  // Use a fixed day without a clock transition so every local minute can be edited.
  private func time(_ minute: Binding<Int>) -> Binding<Date> {
    let base = calendar.date(from: DateComponents(year: 2026, month: 1, day: 15)) ?? Date()
    return Binding(get: { base.addingTimeInterval(Double(minute.wrappedValue * 60)) }, set: {
      minute.wrappedValue = calendar.component(.hour, from: $0) * 60 + calendar.component(.minute, from: $0)
    })
  }

  var body: some View {
    DatePicker(words("from"), selection: time($window.start), displayedComponents: .hourAndMinute)
      .frame(minHeight: 54)
    Divider()
    DatePicker(words("until"), selection: time($window.end), displayedComponents: .hourAndMinute)
      .frame(minHeight: 54)
    Divider()
    LazyVGrid(columns: [GridItem(.adaptive(minimum: type.isAccessibilitySize ? 100 : 60))]) {
      ForEach(0..<7, id: \.self) { index in
        let day = (calendar.firstWeekday - 1 + index) % 7 + 1
        let selected = window.days.contains(day)
        Button {
          if selected { window.days.remove(day) } else { window.days.insert(day) }
        } label: {
          Text(calendar.shortStandaloneWeekdaySymbols[day - 1])
            .frame(maxWidth: .infinity, minHeight: 44)
            .foregroundStyle(Color(selected ? Palette.paper : Palette.ink))
            .background(Color(selected ? Palette.ink : Palette.paper), in: Capsule())
        }
        .accessibilityLabel(calendar.standaloneWeekdaySymbols[day - 1])
        .accessibilityAddTraits(selected ? .isSelected : [])
      }
    }.padding(.vertical, 12)
  }
}

struct PauseOptions: View {
  @Environment(Model.self) private var model
  var body: some View {
    Page(words("pause")) {
      Note(words("twoSteps"))
      Text(words("wait")).font(.headline)
      Card {
        ForEach(Settings.waits, id: \.self) { seconds in
          Button { model.save { $0.waitSeconds = seconds } } label: {
            Row(title: words("seconds", seconds), selected: model.settings.waitSeconds == seconds)
          }
        }
      }
      Text(words("duration")).font(.headline)
      Card {
        ForEach(Settings.durations, id: \.self) { minutes in
          Button { model.save { $0.openMinutes = minutes } } label: {
            Row(title: words("minutes", minutes), selected: model.settings.openMinutes == minutes)
          }
        }
      }
      if let notice = model.notice { Note(notice) }
    }.buttonStyle(.plain)
  }
}
