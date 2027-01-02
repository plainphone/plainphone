// SPDX-License-Identifier: Apache-2.0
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
    Binding(get: { model.settings.enabled }, set: { value in model.save { $0.enabled = value } })
  }

  var body: some View {
    Page("Plainphone") {
      Card {
        Toggle(isOn: enabled) {
          Text(model.settings.enabled ? words("on") : words("off")).font(.title.bold())
        }
        .toggleStyle(SwitchToggleStyle(tint: Palette.signal))
        .accessibilityLabel(words("pauses"))
        .disabled(!model.allowed || model.settings.picks.isEmpty)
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

struct About: View {
  var body: some View {
    Page(words("about")) {
      Text("Plainphone \(version)").font(.title2.bold())
      Note(words("license"))
      Text(words("privacy")).font(.title2.bold())
      Note(words("private"))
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
