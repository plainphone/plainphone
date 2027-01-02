// SPDX-License-Identifier: Apache-2.0
import Combine
import FamilyControls
import SwiftUI

@main
struct Plainphone: App {
  @Environment(\.scenePhase) private var phase
  @Environment(\.accessibilityReduceMotion) private var reduceMotion
  @State private var model = Model()
  @State private var path: [Route] = []

  var body: some Scene {
    WindowGroup {
      NavigationStack(path: $path) {
        Group {
          if !model.ready { ProgressView() }
          else if model.loadFailed {
            Page("Plainphone") {
              if let notice = model.notice { Note(notice) }
              Button(words("retry")) { model.load() }.buttonStyle(Pill())
              Button(words("turnOff")) { model.stop() }.frame(minHeight: 44)
            }
          }
          else if model.settings.setupComplete { Home() }
          else { Setup() }
        }
        .navigationDestination(for: Route.self) { route in
          switch route {
          case .choices: Choices()
          case .times: Times(settings: model.settings)
          case .pause: PauseOptions()
          case .usage: Usage()
          case .feedback: Feedback()
          case .about: About()
          }
        }
      }
      .environment(model)
      .tint(Color(Palette.ink))
      .transaction { if reduceMotion { $0.disablesAnimations = true } }
      .onReceive(AuthorizationCenter.shared.$authorizationStatus.dropFirst().receive(on: DispatchQueue.main)) { _ in
        if phase == .active { model.load() }
      }
      .onChange(of: phase, initial: true) {
        if phase == .active {
          let first = !model.ready
          model.load()
          if first, let name = model.preview, let route = Route(rawValue: name) { path = [route] }
        }
      }
    }
  }
}

enum Route: String, Hashable { case choices, times, pause, usage, feedback, about }

struct Home: View {
  @Environment(Model.self) private var model
  private var enabled: Binding<Bool> {
    Binding(get: { model.settings.enabled }, set: { value in
      if value { model.save { $0.enabled = true } }
      else { model.stop() }
    })
  }

  var body: some View {
    Page("Plainphone") {
      Card {
        HStack {
          Text(model.settings.enabled ? words("on") : words("off")).font(.title.bold())
            .accessibilityHidden(true)
          Spacer()
          Toggle(words("pauses"), isOn: enabled)
            .labelsHidden()
            .toggleStyle(PillToggle())
            .frame(minHeight: 44)
        }
        .disabled(!model.settings.enabled && (!model.allowed || model.settings.picks.isEmpty))
        .padding(.vertical, 16)
      }
      if let notice = model.notice { Note(notice) }
      if !model.allowed { Permission() }
      Card {
        NavigationLink(value: Route.choices) { Row(title: words("what"), detail: model.summary) }
        Divider()
        NavigationLink(value: Route.times) {
          Row(title: words("when"), detail: model.settings.always ? words("always") : words("times"))
        }
        Divider()
        NavigationLink(value: Route.pause) {
          Row(title: words("pause"), detail: words("summary", model.settings.waitSeconds, model.settings.openMinutes))
        }
      }
      Card {
        NavigationLink(value: Route.usage) { Row(title: words("screenTime")) }
        Divider()
        NavigationLink(value: Route.feedback) { Row(title: words("send")) }
        Divider()
        NavigationLink(value: Route.about) { Row(title: words("about")) }
      }
    }.buttonStyle(.plain)
  }
}

/// The switch from the app icon: dark knob and outline, so it stays readable on the signal colour.
struct PillToggle: ToggleStyle {
  @Environment(\.isEnabled) private var isEnabled
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  func makeBody(configuration: Configuration) -> some View {
    Button {
      withAnimation(reduceMotion ? nil : .snappy(duration: 0.2)) { configuration.isOn.toggle() }
    } label: {
      let dark = Color(white: 0.08)
      Capsule()
        .fill(configuration.isOn ? Palette.signal : Color(Palette.paper))
        .overlay { Capsule().strokeBorder(configuration.isOn ? dark : Color(Palette.ink), lineWidth: 2) }
        .overlay(alignment: configuration.isOn ? .trailing : .leading) {
          Circle().fill(configuration.isOn ? dark : Color(Palette.ink)).padding(5)
        }
        .frame(width: 62, height: 34)
        .contentShape(Rectangle().inset(by: -6))
    }
    .buttonStyle(.plain)
    .opacity(isEnabled ? 1 : 0.4)
    .accessibilityRepresentation {
      Toggle(isOn: configuration.$isOn) { configuration.label }
    }
  }
}

struct About: View {
  var body: some View {
    Page(words("about")) {
      Text("Plainphone \(version)").font(.title2.bold())
      Note(words("license"))
      Link(words("source"), destination: URL(string: "https://github.com/plainphone/plainphone")!)
        .frame(minHeight: 44)
      Text(words("privacy")).font(.title2.bold())
      Note(words("private"))
      Link(words("policy"), destination: URL(string: "https://plainphone.org/privacy/")!)
        .frame(minHeight: 44)
      Text(words("limits")).font(.title2.bold())
      Note(words("freedom"))
    }
  }
}

var version: String {
  let info = Bundle.main.infoDictionary
  let release = info?["CFBundleShortVersionString"] as? String ?? ""
  let build = info?["CFBundleVersion"] as? String ?? ""
  return "\(release) (\(build))"
}
