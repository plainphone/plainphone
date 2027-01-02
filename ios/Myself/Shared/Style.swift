// SPDX-License-Identifier: Apache-2.0
import SwiftUI

enum Palette {
  private static func pair(_ light: Int, _ dark: Int) -> UIColor {
    UIColor { traits in
      let value = traits.userInterfaceStyle == .dark ? dark : light
      return UIColor(red: CGFloat(value >> 16) / 255, green: CGFloat(value >> 8 & 255) / 255,
                     blue: CGFloat(value & 255) / 255, alpha: 1)
    }
  }

  static let paper = pair(0xf5f5f3, 0x0f0f0f)
  static let sheet = pair(0xffffff, 0x1b1b1b)
  static let ink = pair(0x141414, 0xf2f2ef)
  static let pencil = pair(0x525252, 0xb3b3ae)
  static let signal = Color(red: 197/255, green: 240/255, blue: 74/255)
}

func words(_ key: String, _ arguments: CVarArg...) -> String {
  let format = Bundle.main.localizedString(forKey: key, value: nil, table: nil)
  return String(format: format, locale: Locale.current, arguments: arguments)
}
