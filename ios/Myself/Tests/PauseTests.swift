// SPDX-License-Identifier: Apache-2.0
import Foundation
import XCTest
@testable import PlainphoneMyselfCore

private final class FakeScreenTime: ScreenTimeApplying {
  var shields = Set<Pick>()
  var exceptions = Set<Pick>()
  var windows = [Interval]()
  var alarm: Date?
  var stopped = false
  var rejectNext = false

  func apply(_ plan: Plan) throws {
    if rejectNext {
      rejectNext = false
      throw CocoaError(.featureUnsupported)
    }
    shields = plan.shields
    exceptions = plan.exceptions
    windows = plan.windows
    alarm = plan.nextDeadline
    stopped = plan == .empty
  }
}

final class PauseTests: XCTestCase {
  let monday = Date(timeIntervalSince1970: 1_767_614_400) // Jan 5, 2026 at noon UTC
  let app = Pick.app(Data([1]))
  let category = Pick.category(Data([2]))
  let site = Pick.domain(Data([3]))
  let calendar: Calendar = {
    var cal = Calendar(identifier: .gregorian)
    cal.timeZone = TimeZone(identifier: "Europe/Copenhagen")!
    return cal
  }()
  var state = PauseState()
  private let api = FakeScreenTime()

  override func setUp() {
    state.settings.enabled = true
    state.settings.picks = [app, category, site]
  }

  func check(_ seconds: Double = 0, authorized: Bool = true) throws {
    try state.refresh(at: monday.addingTimeInterval(seconds), calendar: calendar,
                      authorized: authorized, using: api)
  }

  func testMidnightUsesStartingWeekdayAndExclusiveEnd() throws {
    let w = Window(start: 1320, end: 90, days: [2])
    XCTAssertFalse(w.contains(monday, calendar))
    XCTAssertTrue(w.contains(monday.addingTimeInterval(9*3600), calendar))
    XCTAssertTrue(w.contains(monday.addingTimeInterval(12*3600), calendar))
    XCTAssertFalse(w.contains(monday.addingTimeInterval(12.5*3600), calendar))
    XCTAssertFalse(w.contains(monday.addingTimeInterval(33*3600), calendar))
  }

  func testDSTUsesWallTime() {
    let w = Window(start: 90, end: 195, days: [1])
    let iso = ISO8601DateFormatter()
    for instant in ["2026-03-29T01:10:00Z", "2026-10-25T00:45:00Z", "2026-10-25T01:45:00Z"] {
      XCTAssertTrue(w.contains(iso.date(from: instant)!, calendar))
    }
    XCTAssertFalse(w.contains(iso.date(from: "2026-03-29T01:15:00Z")!, calendar))
  }

  func testMergeAcrossWeekBoundaryTouchingAndNested() throws {
    let windows = [Window(start: 1320, end: 30, days: [7]),
                   Window(start: 30, end: 90, days: [1]),
                   Window(start: 45, end: 75, days: [1])]
    let merged = try Window.compile(windows)
    XCTAssertEqual(merged, [Interval(start: 9960, end: 10170)])
    XCTAssertEqual(try Window.compile(windows + windows), merged)
    XCTAssertEqual(try Window.compile([Window(start: 60, end: 90)]).count, 1)
  }

  func testMinimumAndReserveOneActivityForReclosing() throws {
    for end in [0, 14, 1440] {
      XCTAssertThrowsError(try Window.compile([Window(start: 0, end: end)]))
    }
    XCTAssertThrowsError(try Window.compile([Window(start: 0, end: 60, days: [])]))
    XCTAssertThrowsError(try Window.compile([]))
    let windows = (0..<20).map { Window(start: $0 * 30, end: $0 * 30 + 15, days: [2]) }
    XCTAssertEqual(try Window.compile(Array(windows.dropLast())).count, 19)
    XCTAssertThrowsError(try Window.compile(windows)) { XCTAssertEqual($0 as? Window.Invalid, .tooMany) }
    XCTAssertEqual(try Window.compile(windows + [Window(start: 0, end: 60, days: [2])]).count, 18)
  }

  func testAlwaysScheduledOutsideInsideEmptyAndRevoked() throws {
    try check()
    XCTAssertEqual(api.shields, [app, category, site])
    XCTAssertTrue(api.windows.isEmpty)
    state.settings.always = false
    state.settings.windows = [Window(start: 780, end: 840, days: [2])]
    try check(-1)
    XCTAssertTrue(api.shields.isEmpty)
    XCTAssertEqual(api.windows.count, 1)
    try check()
    XCTAssertEqual(api.shields, state.settings.picks)
    try check(3600)
    XCTAssertTrue(api.shields.isEmpty)
    try check(authorized: false)
    XCTAssertTrue(api.stopped)
    XCTAssertFalse(state.settings.enabled)
    state.settings.enabled = true
    state.settings.picks = []
    try check()
    XCTAssertTrue(api.stopped)
  }

  func testTwoStepsAndIndependentDeadlinesSurviveRestartAndEarlyCallbacks() throws {
    XCTAssertEqual(state.press(app, at: monday), .waiting)
    XCTAssertEqual(state.press(app, at: monday.addingTimeInterval(9)), .waiting)
    XCTAssertEqual(state.press(site, at: monday.addingTimeInterval(9)), .waiting)
    XCTAssertEqual(state.press(app, at: monday.addingTimeInterval(10)), .opened)
    XCTAssertEqual(state.press(site, at: monday.addingTimeInterval(25)), .opened)
    state = try PauseState.decode(JSONEncoder().encode(state))
    for offset in [-60.0, 26, 309] {
      try check(offset)
      XCTAssertEqual(api.shields, [category])
      XCTAssertEqual(api.exceptions, [app, site])
      XCTAssertEqual(api.alarm, monday.addingTimeInterval(310))
    }
    try check(310)
    XCTAssertEqual(api.shields, [app, category])
    XCTAssertEqual(api.alarm, monday.addingTimeInterval(325))
    try check(5000)
    XCTAssertEqual(api.shields, state.settings.picks)
    XCTAssertNil(api.alarm)
  }

  func testIndividualCallbackInsideCategoryOnlyExceptsThatApp() throws {
    state.settings.picks = [category]
    XCTAssertEqual(state.press(app, at: monday), .waiting)
    XCTAssertEqual(state.press(app, at: monday.addingTimeInterval(11)), .opened)
    state = try PauseState.decode(JSONEncoder().encode(state))
    try check(20)
    XCTAssertEqual(api.exceptions, [app])
    XCTAssertEqual(api.shields, [category])
    state.settings.picks = [site]
    try check(21)
    XCTAssertNil(api.alarm)
    XCTAssertEqual(state.press(app, at: monday), .close)
  }

  func testChangeWindowDoesNotCancelOpening() throws {
    _ = state.press(category, at: monday)
    _ = state.press(category, at: monday.addingTimeInterval(10))
    state.settings.always = false
    state.settings.windows = [Window(start: 781, end: 850)]
    try check(20)
    XCTAssertTrue(api.shields.isEmpty)
    try check(60)
    XCTAssertEqual(api.shields, [app, site])
    try check(310)
    XCTAssertEqual(api.shields, state.settings.picks)
  }

  func testWaitResetsOnBackwardClockAndCancel() {
    _ = state.press(site, at: monday)
    XCTAssertEqual(state.press(site, at: monday.addingTimeInterval(-30)), .waiting)
    state.cancel(site)
    XCTAssertEqual(state.press(site, at: monday), .waiting)
  }

  func testRejectedOpeningKeepsPreviousShieldsAndDeadline() throws {
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(10))
    _ = state.press(site, at: monday.addingTimeInterval(11))
    try check(11)
    api.rejectNext = true
    let now = monday.addingTimeInterval(30)
    let accepted = try state.applyChange(at: now, calendar: calendar, authorized: true, using: api) {
      XCTAssertEqual($0.press(site, at: now), .opened)
    }
    XCTAssertFalse(accepted)
    XCTAssertEqual(api.shields, [site, category])
    XCTAssertTrue(state.waiting(for: site))
    XCTAssertEqual(api.alarm, monday.addingTimeInterval(310))
  }

  func testFullCoverageRequiresNoRepeatingSchedules() throws {
    let windows = [Window(start: 0, end: 720), Window(start: 720, end: 0)]
    XCTAssertEqual(try Window.compile(windows), [])
    state.settings.always = false
    state.settings.windows = windows
    try check()
    XCTAssertEqual(api.shields, state.settings.picks)
  }

  func testOffClearsPendingAndMonitoringAndRestoresChoices() throws {
    state.settings.always = false
    state.settings.windows = [Window(start: 760, end: 800)]
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(11))
    _ = state.press(site, at: monday)
    state.settings.enabled = false
    try check(12)
    XCTAssertTrue(api.stopped)
    XCTAssertFalse(state.waiting(for: site))
    state.settings.enabled = true
    try check(13)
    XCTAssertEqual(api.shields, [app, site, category])
    XCTAssertNil(api.alarm)
  }

  func testCorruptionFailsOpenWithNotice() throws {
    try check()
    state.settings.waitSeconds = -1
    for data in [Data([0xff]), try JSONEncoder().encode(state)] {
      state = PauseState.restore(data)
      try check()
      XCTAssertTrue(state.unreadable)
      XCTAssertTrue(api.stopped)
    }
    XCTAssertFalse(PauseState.restore(nil).unreadable)
  }
}
