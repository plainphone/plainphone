// SPDX-License-Identifier: Apache-2.0
import FamilyControls
import PlainphoneMyselfCore
import SwiftUI

struct Setup: View {
  @Environment(Model.self) private var model
  @State private var step = 0

  var body: some View {
    switch step {
    case 0:
      Page("Plainphone") {
        HStack(spacing: 0) {
          Capsule().fill(Palette.signal).frame(width: 30, height: 60)
            .overlay(Capsule().stroke(Color(white: 0.08), lineWidth: 4))
            .overlay(alignment: .bottom) {
              Circle().fill(Color(white: 0.08)).frame(width: 16).padding(.bottom, 7)
            }
        }.padding(.vertical, 16).accessibilityHidden(true)
        Text(words("welcome")).font(.title.bold())
        Note(words("introduction"))
        Note(words("freedom"))
        if let notice = model.notice { Note(notice) }
        Button(words("begin")) { step = 1 }.buttonStyle(Pill())
      }
    case 1:
      Page(words("screenTime")) {
        Note(words("permissionReason"))
        if model.allowed {
          Button(words("next")) { step = 2 }.buttonStyle(Pill())
        } else {
          Permission()
          Button(words("later")) { model.save { $0.setupComplete = true } }
            .frame(maxWidth: .infinity, minHeight: 44)
        }
      }.onChange(of: model.allowed) { if model.allowed { step = 2 } }
    case 2:
      Choices { step = 3 }
    default:
      Times(settings: model.settings, setup: true)
    }
  }
}

struct Permission: View {
  @Environment(Model.self) private var model
  @Environment(\.openURL) private var openURL

  var body: some View {
    if let error = model.permissionError { Note(error) }
    if model.denied { Note(words("permissionMissing")) }
    if model.denied || model.permissionError != nil {
      Button(words("retry")) { Task { await model.request() } }
        .buttonStyle(Pill()).disabled(model.requesting)
      Button(words("settings")) {
        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
      }.buttonStyle(Pill())
    } else {
      Button(words("allow")) { Task { await model.request() } }
        .buttonStyle(Pill()).disabled(model.requesting)
    }
  }
}

struct Choices: View {
  @Environment(Model.self) private var model
  @State private var selection = FamilyActivitySelection(includeEntireCategory: false)
  @State private var showing = false
  var next: (() -> Void)?

  var body: some View {
    Page(words("what")) {
      Note(words("suggest"))
      Note(words("categoryWarning"))
      if let notice = model.notice { Note(notice) }
      if model.allowed {
        Button(words("choose")) {
          #if DEBUG && targetEnvironment(simulator)
          if model.preview != nil { model.save { $0.picks = [.category(Data([1]))] }; return }
          #endif
          showing = true
        }
        .buttonStyle(Pill())
        .familyActivityPicker(isPresented: $showing, selection: Binding(
          get: { selection },
          set: { value in
            model.choose(value)
            if let saved = try? Pick.selection(model.settings.picks) { selection = saved }
          }))
        .onChange(of: model.settings.picks) {
          if let saved = try? Pick.selection(model.settings.picks) { selection = saved }
        }
        Text(model.summary).font(.headline)
        if next == nil && !model.settings.enabled { Note(words("pausesOff")) }
        ForEach(Array(selection.categoryTokens), id: \.self) { Label($0) }
        ForEach(Array(selection.applicationTokens), id: \.self) { Label($0) }
        ForEach(Array(selection.webDomainTokens), id: \.self) { Label($0) }
        if let next, !model.settings.picks.isEmpty {
          Button(words("next"), action: next).buttonStyle(Pill())
        }
      } else {
        Permission()
      }
      if next != nil {
        Button(words("later")) { model.save { $0.setupComplete = true } }.frame(minHeight: 44)
      }
    }
    .onAppear {
      if let saved = try? Pick.selection(model.settings.picks) { selection = saved }
    }
  }
}
