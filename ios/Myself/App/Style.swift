// SPDX-License-Identifier: Apache-2.0
import SwiftUI

struct Page<Content: View>: View {
  let title: String
  @ViewBuilder var content: () -> Content

  init(_ title: String, @ViewBuilder content: @escaping () -> Content) {
    self.title = title
    self.content = content
  }

  var body: some View {
    ScrollView {
      VStack(alignment: .leading, spacing: 22) {
        Text(title).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
        content()
      }
      .fixedSize(horizontal: false, vertical: true)
      .frame(maxWidth: .infinity, alignment: .leading)
      .padding(.horizontal, 22).padding(.vertical, 16)
    }
    .background(Color(Palette.paper))
    .foregroundStyle(Color(Palette.ink))
    .navigationBarTitleDisplayMode(.inline)
    .toolbarRole(.editor)
  }
}

struct Card<Content: View>: View {
  @ViewBuilder var content: () -> Content
  var body: some View {
    VStack(alignment: .leading, spacing: 0) { content() }
      .padding(.horizontal, 16).padding(.vertical, 4)
      .frame(maxWidth: .infinity, alignment: .leading)
      .background(Color(Palette.sheet), in: RoundedRectangle(cornerRadius: 6))
  }
}

struct Pill: ButtonStyle {
  func makeBody(configuration: Configuration) -> some View {
    configuration.label.font(.headline)
      .multilineTextAlignment(.center)
      .padding(.horizontal, 20).padding(.vertical, 12)
      .frame(maxWidth: .infinity, minHeight: 52)
      .foregroundStyle(Color(Palette.paper))
      .background(Color(Palette.ink), in: Capsule())
      .opacity(configuration.isPressed ? 0.75 : 1)
  }
}

struct Note: View {
  let text: String
  init(_ text: String) { self.text = text }
  var body: some View {
    Text(text).foregroundStyle(Color(Palette.pencil)).fixedSize(horizontal: false, vertical: true)
  }
}

struct Row: View {
  let title: String
  var detail: String?
  var selected: Bool?
  var body: some View {
    HStack {
      VStack(alignment: .leading, spacing: 4) {
        Text(title).font(.headline)
        if let detail { Note(detail) }
      }
      Spacer(minLength: 4)
      if let selected {
        if selected { Image(systemName: "checkmark").accessibilityHidden(true) }
      } else {
        Image(systemName: "chevron.right").font(.footnote.bold()).accessibilityHidden(true)
      }
    }
    .padding(.vertical, 10).frame(minHeight: 50)
    .contentShape(Rectangle())
    .accessibilityElement(children: .combine)
    .accessibilityAddTraits(selected == true ? .isSelected : [])
  }
}
