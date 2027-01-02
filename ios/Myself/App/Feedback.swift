// SPDX-License-Identifier: Apache-2.0
import SwiftUI

struct Feedback: View {
  @Environment(\.openURL) private var openURL
  @State private var bug = true
  @State private var message = ""
  @State private var sharing = false

  private var subject: String { "Plainphone iPhone: " + (bug ? "bug" : "idea") }
  private let address = "support@plainphone.org"

  private var details: String {
    var system = utsname()
    uname(&system)
    let model = withUnsafeBytes(of: system.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    return "Plainphone \(version)\niOS \(UIDevice.current.systemVersion) · \(model)"
  }

  private var bodyText: String { message + "\n\n" + details }

  private func compose() {
    var mail = URLComponents()
    mail.scheme = "mailto"
    mail.path = address
    mail.queryItems = [URLQueryItem(name: "subject", value: subject), URLQueryItem(name: "body", value: bodyText)]
    mail.percentEncodedQuery = mail.percentEncodedQuery?.replacingOccurrences(of: "+", with: "%2B")
    guard let url = mail.url else { sharing = true; return }
    openURL(url) { if !$0 { sharing = true } }
  }

  var body: some View {
    Page(words("send")) {
      Card {
        Button { bug = true } label: { Row(title: words("bug"), selected: bug) }
        Divider()
        Button { bug = false } label: { Row(title: words("idea"), selected: !bug) }
      }.buttonStyle(.plain)
      TextField(words("message"), text: $message, axis: .vertical)
        .lineLimit(4...).padding(14)
        .background(Color(Palette.sheet), in: RoundedRectangle(cornerRadius: 6))
      Text(words("preview")).font(.headline)
      Text(verbatim: address + "\n" + subject + "\n\n" + bodyText).textSelection(.enabled)
      Note(words("review"))
      Button(words("mail"), action: compose).buttonStyle(Pill())
        .disabled(message.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
    }
    .sheet(isPresented: $sharing) {
      ShareSheet(text: address + "\n" + subject + "\n\n" + bodyText)
    }
  }
}

private struct ShareSheet: UIViewControllerRepresentable {
  let text: String
  func makeUIViewController(context: Context) -> UIActivityViewController {
    UIActivityViewController(activityItems: [text], applicationActivities: nil)
  }
  func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}
