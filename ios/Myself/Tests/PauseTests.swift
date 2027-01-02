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
  var rejectAlarm = false
  var prepared = [Plan]()
  var shieldsAtPreparation = [Set<Pick>]()

  func prepare(_ plan: Plan) throws {
    shieldsAtPreparation.append(shields)
    prepared.append(plan)
    if rejectAlarm && plan.nextDeadline != nil { throw ReturnAlarm.Failure.unverified }
  }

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

  func check(_ seconds: Double = 0, permission: PermissionState = .approved) throws {
    try state.refresh(at: monday.addingTimeInterval(seconds), calendar: calendar,
                      permission: permission, using: api)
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
    for end in [14, 1440] {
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
    try check(permission: .denied)
    XCTAssertTrue(api.stopped)
    XCTAssertTrue(state.settings.enabled)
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
    var changed = state.settings
    changed.picks = [site]
    state.update(changed)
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
    let accepted = try state.applyChange(at: now, calendar: calendar, permission: .approved, using: api) {
      XCTAssertEqual($0.press(site, at: now), .opened)
    }
    XCTAssertFalse(accepted)
    XCTAssertEqual(api.shields, [site, category])
    XCTAssertTrue(state.waiting(for: site, at: now))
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
    XCTAssertFalse(state.waiting(for: site, at: monday.addingTimeInterval(12)))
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

  func testAuthorizationChangesNeverChangeTheSwitch() throws {
    _ = state.press(app, at: monday)
    try check()
    let count = api.prepared.count
    try check(5, permission: .unknown)
    XCTAssertEqual(api.prepared.count, count)
    XCTAssertTrue(state.waiting(for: app, at: monday.addingTimeInterval(5)))
    XCTAssertEqual(api.shields, state.settings.picks)
    try check(6)
    XCTAssertEqual(api.shields, state.settings.picks)
    try check(7, permission: .denied)
    XCTAssertTrue(api.stopped)
    XCTAssertTrue(state.settings.enabled)
    try check(8, permission: .unknown)
    XCTAssertTrue(api.stopped)
    try check(9)
    XCTAssertEqual(api.shields, state.settings.picks)
  }

  func testOffMarkerWinsEvenWithUnknownPermissionAndStaleFile() throws {
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(10))
    let stale = try JSONEncoder().encode(state)
    state = try PauseState.decode(stale)
    state.respectOffMarker("current", resuming: "earlier")
    try check(11, permission: .unknown)
    XCTAssertTrue(api.stopped)
    XCTAssertFalse(state.settings.enabled)
    state.settings.enabled = true
    state.respectOffMarker("current", resuming: "current")
    try check(12)
    XCTAssertNil(api.alarm)
    XCTAssertEqual(api.shields, [app, category, site])
  }

  func testExtensionReadingAnOffMarkerCannotReenable() throws {
    let stale = try JSONEncoder().encode(state)
    state = try PauseState.decode(stale)
    state.respectOffMarker("off")
    XCTAssertEqual(state.press(app, at: monday), .close)
    try check()
    XCTAssertTrue(api.stopped)
    XCTAssertEqual(state.settings.picks, [app, category, site])
  }

  func testEmptySelectionDoesNotForgetOn() throws {
    var next = state.settings
    next.picks = []
    state.update(next)
    try check()
    XCTAssertTrue(api.stopped)
    XCTAssertTrue(state.settings.enabled)
    state.settings.picks = [site]
    try check()
    XCTAssertEqual(api.shields, [site])
  }

  func testUnknownAttemptSharedAcrossExtensionsAndCategoryFallback() throws {
    let second = Pick.category(Data([5]))
    state.settings.picks.insert(second)
    let foreign = Pick.category(Data([6]))
    XCTAssertEqual(state.press(foreign, at: monday), .waiting)
    state = try PauseState.decode(JSONEncoder().encode(state))
    XCTAssertTrue(state.waiting(for: .category(Data([7])), at: monday))
    XCTAssertTrue(state.waiting(for: category, at: monday))
    XCTAssertEqual(state.press(.category(Data([8])), at: monday.addingTimeInterval(10)), .opened)
    try check(11)
    XCTAssertEqual(api.shields, [app, site])
    XCTAssertEqual(api.exceptions, [category, second])
    try check(310)
    XCTAssertEqual(api.shields, state.settings.picks)
    _ = state.press(category, at: monday.addingTimeInterval(320))
    _ = state.press(category, at: monday.addingTimeInterval(330))
    try check(331)
    XCTAssertEqual(api.shields, [app, site, second])
  }

  func testUnknownMembersSurviveDecodeAndDoNotRemoveSelectedApps() throws {
    for member in [Pick.app(Data([7])), .domain(Data([8]))] {
      XCTAssertEqual(state.press(member, at: monday), .waiting)
      state.cancel(.app(Data([77])))
      XCTAssertFalse(state.waiting(for: member, at: monday))
      _ = state.press(.domain(Data([77])), at: monday)
      XCTAssertEqual(state.press(member, at: monday.addingTimeInterval(10)), .retry)
      XCTAssertEqual(state.press(member, at: monday.addingTimeInterval(10), individual: false), .opened)
    }
    state = try PauseState.decode(JSONEncoder().encode(state))
    try check(11)
    XCTAssertEqual(api.shields, state.settings.picks)
    XCTAssertEqual(api.exceptions, [.app(Data([7])), .domain(Data([8]))])
    var next = state.settings
    next.picks = [app]
    state.update(next)
    XCTAssertEqual(state.press(site, at: monday), .close)
    XCTAssertEqual(state.press(site, at: monday.addingTimeInterval(10)), .close)
    state = try PauseState.decode(JSONEncoder().encode(state))
    try check(11)
    XCTAssertEqual(api.shields, [app])
  }

  func testForeignIndividualTokensOpenOnlyTheirKindUntilDeadline() throws {
    let otherApp = Pick.app(Data([4])), otherSite = Pick.domain(Data([5]))
    state.settings.picks = [app, otherApp, site, otherSite]
    for token in [Pick.app(Data([7])), .domain(Data([8]))] {
      XCTAssertEqual(state.press(token, at: monday), .waiting)
      XCTAssertEqual(state.press(token, at: monday.addingTimeInterval(10)), .opened)
      state = try PauseState.decode(JSONEncoder().encode(state))
      try check(11)
      XCTAssertEqual(api.shields, token == .app(Data([7])) ? [site, otherSite] : [app, otherApp])
      XCTAssertFalse(api.exceptions.contains(token))
      try check(310)
      XCTAssertEqual(api.shields, state.settings.picks)
    }
  }

  func testSingleSelectionOpensEvenWhenBothPressesUseDifferentTokens() throws {
    state.settings.picks = [app]
    XCTAssertEqual(state.press(.app(Data([7])), at: monday), .waiting)
    XCTAssertEqual(state.press(.app(Data([8])), at: monday.addingTimeInterval(10)), .opened)
    try check(11)
    XCTAssertTrue(api.shields.isEmpty)
    XCTAssertEqual(api.exceptions, [app])
    try check(310)
    XCTAssertEqual(api.shields, [app])
  }

  func testIndividualIdentifierMatchAndMixedSelections() throws {
    let otherApp = Pick.app(Data([4])), otherSite = Pick.domain(Data([5]))
    state.settings.picks.formUnion([otherApp, otherSite])
    let foreign = Pick.app(Data([7]))
    let match = state.settings.matchingPick(for: foreign, identifier: "org.example.app") {
      $0 == otherApp || $0 == site ? "org.example.app" : nil
    }
    XCTAssertEqual(match, otherApp)
    XCTAssertNil(state.settings.matchingPick(for: foreign, identifier: nil) { _ in nil })
    XCTAssertEqual(state.press(foreign, at: monday, individual: true, matched: match), .waiting)
    XCTAssertEqual(state.press(foreign, at: monday.addingTimeInterval(10), individual: true, matched: match), .opened)
    try check(11)
    XCTAssertEqual(api.shields, [app, site, otherSite, category])
    let domain = Pick.domain(Data([8]))
    XCTAssertEqual(state.settings.matchingPick(for: domain, identifier: "EXAMPLE.ORG") {
      $0 == site ? "example.org" : nil
    }, site)
    _ = state.press(domain, at: monday, individual: true)
    XCTAssertEqual(state.press(domain, at: monday.addingTimeInterval(10), individual: true), .opened)
    try check(11)
    XCTAssertEqual(api.shields, [app, category])
  }

  func testAttemptExpiresAtSixtySecondsEvenWithoutRefresh() throws {
    for token in [app, .domain(Data([12]))] {
      _ = state.press(token, at: monday)
      XCTAssertTrue(state.waiting(for: token, at: monday.addingTimeInterval(59)))
      XCTAssertFalse(state.waiting(for: token, at: monday.addingTimeInterval(60)))
      XCTAssertEqual(state.press(token, at: monday.addingTimeInterval(60)), .waiting)
      try check(120)
      XCTAssertFalse(state.waiting(for: token, at: monday.addingTimeInterval(61)))
    }
  }

  func testBackwardClockDiscardsImpossibleDeadline() throws {
    state.settings.openMinutes = 15
    _ = state.press(site, at: monday)
    _ = state.press(site, at: monday.addingTimeInterval(10))
    try check(10)
    XCTAssertNotNil(api.alarm)
    try check(9)
    XCTAssertNil(api.alarm)
    XCTAssertEqual(api.shields, state.settings.picks)
  }

  func testLimitIsIndependentForEachSet() throws {
    var picks = Set<Pick>()
    for n in 0..<50 {
      let data = Data([UInt8(n)])
      picks.formUnion([.app(data), .domain(data), .category(data)])
    }
    XCTAssertTrue(Settings.fits(picks))
    for extra in [Pick.app(Data([50])), .domain(Data([50])), .category(Data([50]))] {
      XCTAssertFalse(Settings.fits(picks.union([extra])))
    }
  }

  func testSaveFailureLeavesShieldAndPreviousMonitoringIntact() throws {
    try check()
    let now = monday.addingTimeInterval(10)
    _ = state.press(site, at: monday)
    XCTAssertThrowsError(try state.applyChange(at: now, calendar: calendar, permission: .approved,
                                               using: api, persist: { _ in throw CocoaError(.fileWriteOutOfSpace) }) {
      _ = $0.press(self.site, at: now)
    })
    XCTAssertEqual(api.shields, [app, site, category])
    XCTAssertNil(api.prepared.last?.nextDeadline)
    XCTAssertTrue(state.waiting(for: site, at: now))
  }

  func testFailedCleanupWriteStillRestoresExpiredShield() throws {
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(10))
    try check(11)
    XCTAssertFalse(api.shields.contains(app))
    XCTAssertThrowsError(try state.applyChange(at: monday.addingTimeInterval(310), calendar: calendar,
                                               permission: .approved, using: api,
                                               persist: { _ in throw CocoaError(.fileWriteOutOfSpace) }) { _ in })
    XCTAssertEqual(api.shields, [app, category, site])
    XCTAssertNil(api.alarm)
  }

  func testExpiredShieldPrecedesFailedScheduleAndRemainingOpeningStaysClosed() throws {
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(10))
    _ = state.press(site, at: monday.addingTimeInterval(20))
    _ = state.press(site, at: monday.addingTimeInterval(30))
    try check(31)
    api.rejectAlarm = true
    var saved: Data?
    let accepted = try state.applyChange(at: monday.addingTimeInterval(310), calendar: calendar,
                                         permission: .approved, using: api,
                                         persist: { saved = try JSONEncoder().encode($0) }) { _ in }
    XCTAssertFalse(accepted)
    XCTAssertEqual(api.shieldsAtPreparation.dropFirst().first, [app, category])
    XCTAssertEqual(api.shields, state.settings.picks)
    XCTAssertTrue(api.exceptions.isEmpty)
    state = try PauseState.decode(XCTUnwrap(saved))
    api.rejectAlarm = false
    try check(311)
    XCTAssertEqual(api.shields, state.settings.picks)
    XCTAssertNil(api.alarm)
  }

  func testUnrelatedSelectionEditKeepsExistingOpening() throws {
    _ = state.press(app, at: monday)
    _ = state.press(app, at: monday.addingTimeInterval(10))
    var next = state.settings
    next.picks.remove(site)
    state.update(next)
    try check(11)
    XCTAssertEqual(api.shields, [category])
    XCTAssertEqual(api.alarm, monday.addingTimeInterval(310))
  }

  func testLiveUnknownAttemptSurvivesExpiredExactAttempt() {
    _ = state.press(app, at: monday)
    _ = state.press(.domain(Data([77])), at: monday.addingTimeInterval(55))
    let now = monday.addingTimeInterval(65)
    XCTAssertTrue(state.waiting(for: nil, at: now))
    XCTAssertTrue(state.waiting(for: app, at: now))
    XCTAssertEqual(state.press(app, at: now), .opened)
    XCTAssertFalse(state.waiting(for: nil, at: now))
  }

  func testUnverifiedAlarmNeverSavesOrOpens() throws {
    try check()
    _ = state.press(app, at: monday)
    api.rejectAlarm = true
    let now = monday.addingTimeInterval(10)
    let accepted = try state.applyChange(at: now, calendar: calendar, permission: .approved,
                                         using: api, persist: { _ in XCTFail("Unverified opening saved") }) {
      XCTAssertEqual($0.press(self.app, at: now), .opened)
    }
    XCTAssertFalse(accepted)
    XCTAssertEqual(api.shields, [app, site, category])
    XCTAssertTrue(state.waiting(for: app, at: now))
    XCTAssertNil(api.prepared.last?.nextDeadline)
  }

  func testOversizedSelectionAndExceptionsPreservePreviousShield() throws {
    state.settings.picks = [category]
    try check()
    let apps = (0...50).map { Pick.app(Data([UInt8($0)])) }
    XCTAssertThrowsError(try state.applyChange(at: monday, calendar: calendar, permission: .approved,
                                               using: api) { $0.settings.picks = Set(apps) })
    XCTAssertEqual(state.settings.picks, [category])
    for member in apps {
      _ = state.press(member, at: monday)
      _ = state.press(member, at: monday.addingTimeInterval(10))
    }
    XCTAssertThrowsError(try check(11))
    XCTAssertEqual(api.shields, [category])
    XCTAssertTrue(api.exceptions.isEmpty)
  }

  func testReturnAlarmStartsAfterDeadlineEvenWhenRegistrationIsLate() {
    XCTAssertEqual(ReturnAlarm.start(deadline: monday, now: monday.addingTimeInterval(-30)),
                   monday.addingTimeInterval(2))
    XCTAssertEqual(ReturnAlarm.start(deadline: monday, now: monday.addingTimeInterval(0.5)),
                   monday.addingTimeInterval(3))
  }

  func testReturnAlarmAcceptsMissingIntervalOnlyWhenListedAfterSuccess() throws {
    var attempts = 0
    try ReturnAlarm.install(at: monday) { _ in
      attempts += 1
      return (nil, true)
    }
    XCTAssertEqual(attempts, 1)
    XCTAssertThrowsError(try ReturnAlarm.install(at: monday) { _ in (nil, false) })
    XCTAssertThrowsError(try ReturnAlarm.install(at: monday) { _ in throw CocoaError(.featureUnsupported) })
  }

  func testReturnAlarmRejectsWrongStartAndRetriesInLocalTime() throws {
    let deadline = monday
    var modes = [Bool]()
    try ReturnAlarm.install(at: deadline) { local in
      modes.append(local)
      return (local ? deadline.addingTimeInterval(60) : nil, local)
    }
    XCTAssertEqual(modes, [false, true])
    XCTAssertThrowsError(try ReturnAlarm.install(at: deadline) { local in
      (deadline.addingTimeInterval(local ? -61 : 3600), true)
    })
    modes.removeAll()
    try ReturnAlarm.install(at: deadline) { local in
      modes.append(local)
      return (deadline, true)
    }
    XCTAssertEqual(modes, [false])
  }

  func testEqualTimesCoverOneDayStartingOnChosenWeekday() throws {
    let day = Window(start: 0, end: 0, days: [2])
    XCTAssertTrue(day.contains(monday, calendar))
    XCTAssertFalse(day.contains(monday.addingTimeInterval(11 * 3600), calendar))
    XCTAssertEqual(try Window.compile([day]), [Interval(start: 1440, end: 2880)])
    XCTAssertEqual(try Window.compile([Window(start: 0, end: 0)]), [])
  }
}
