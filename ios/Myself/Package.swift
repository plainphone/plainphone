// swift-tools-version: 5.9
// SPDX-License-Identifier: Apache-2.0
import PackageDescription

let package = Package(
  name: "PlainphoneMyselfCore",
  platforms: [.macOS(.v13), .iOS("26.0")],
  targets: [
    .target(name: "PlainphoneMyselfCore", path: "Core"),
    .testTarget(name: "MyselfTests", dependencies: ["PlainphoneMyselfCore"], path: "Tests")
  ]
)
