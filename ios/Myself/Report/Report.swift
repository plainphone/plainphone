// SPDX-License-Identifier: Apache-2.0
import DeviceActivity
import ExtensionKit
import SwiftUI

@main
struct ReportExtension: DeviceActivityReportExtension {
  var body: some DeviceActivityReportScene { Summary { Text(verbatim: $0) } }
}

struct Summary: DeviceActivityReportScene {
  let context = DeviceActivityReport.Context("Summary")
  let content: (String) -> Text

  func makeConfiguration(representing data: DeviceActivityResults<DeviceActivityData>) async -> String {
    "Plainphone"
  }
}
