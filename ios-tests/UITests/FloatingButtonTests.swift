import XCTest

final class FloatingButtonTests: XCTestCase {
    private let app = XCUIApplication()
    private var bubble: XCUIElement { app.descendants(matching: .any)["Open Inspectra"] }
    /// On every screen of the panel, and only once.
    private var panel: XCUIElement { app.buttons["Close Inspectra"] }
    private var tool: XCUIElement { app.descendants(matching: .any)["Test tool"].firstMatch }

    override func setUp() { continueAfterFailure = false }
    override func tearDown() { XCUIDevice.shared.orientation = .portrait }

    /// The button remembers its place between runs; these arguments stand in for what it has stored.
    private let atTheRight = ["-inspectra.button.onRight", "YES", "-inspectra.button.fraction", "0.7"]

    private func launch(_ host: String, extra: [String] = []) {
        app.launchArguments = atTheRight + (host == "swiftui" ? ["-swiftui"] : []) + extra
        app.launch()
        XCTAssertTrue(app.staticTexts["Taps: 0"].waitForExistence(timeout: 60), "host is up")
        let up = bubble.waitForExistence(timeout: 20)
        if !up { app.debugDescription.split(separator: "\n").forEach { print("TREE \($0)") } }
        XCTAssertTrue(up, "button is up")
    }

    private func shoot(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func openAndClosePanel() {
        // A real touch at the button's place. tap() asks accessibility first: testAccessibility covers that.
        bubble.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 20), "panel opens")
        panel.tap()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20), "button is back")
        XCTAssertFalse(panel.exists, "panel is gone")
    }

    private func hostKeepsWorking(_ host: String) {
        launch(host)
        app.buttons["Tap screen"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10))
        shoot("ios-\(host)")
        openAndClosePanel()
        XCTAssertTrue(app.staticTexts["Taps: 1"].exists, "host state kept")
        // The host's window must be the key window again, or typing goes nowhere.
        app.textFields.firstMatch.exists ? app.textFields.firstMatch.tap() : app.descendants(matching: .any)["test.field"].tap()
        app.typeText("abc")
        XCTAssertTrue(app.staticTexts["Typed: abc"].waitForExistence(timeout: 10), "typing works")
        shoot("ios-keyboard-\(host)")
        openAndClosePanel()
    }

    func testComposeHostKeepsWorking() { hostKeepsWorking("compose") }
    func testSwiftUIHostKeepsWorking() { hostKeepsWorking("swiftui") }

    func testButtonShowsThatAToolSimulates() {
        launch("swiftui")
        bubble.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        XCTAssertTrue(tool.waitForExistence(timeout: 20))
        tool.tap()
        app.buttons["Simulate"].tap()
        panel.tap()
        XCTAssertTrue(app.descendants(matching: .any)["Open Inspectra, MOCK, 2 problems"].waitForExistence(timeout: 20))
        shoot("ios-note")
    }

    func testDragSnaps() {
        launch("compose")
        let screen = app.frame
        XCTAssertGreaterThan(bubble.frame.maxX, screen.width * 0.9)
        let target = app.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.5))
        bubble.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.1, thenDragTo: target, withVelocity: .slow, thenHoldForDuration: 0.2)
        XCTAssertLessThan(bubble.frame.minX, screen.width * 0.05, "\(bubble.frame)")
        XCTAssertEqual(bubble.frame.midY, screen.height * 0.5, accuracy: 40)
        openAndClosePanel()
        app.launchArguments = []
        app.launch()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20))
        XCTAssertLessThan(bubble.frame.minX, screen.width * 0.05, "still there in the next run: \(bubble.frame)")
    }

    func testRotation() {
        launch("compose")
        XCUIDevice.shared.orientation = .landscapeLeft
        sleep(3)
        let screen = app.frame
        shoot("ios-landscape")
        XCTAssertGreaterThan(screen.width, screen.height, "rotated")
        XCTAssertEqual(bubble.frame.width, 66, accuracy: 1, "size kept: \(bubble.frame)")
        XCTAssertTrue(screen.contains(bubble.frame), "\(bubble.frame) in \(screen)")
        XCTAssertGreaterThan(bubble.frame.maxX, screen.width * 0.85, "at the edge: \(bubble.frame) in \(screen)")
        app.buttons["Tap screen"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10), "host works in landscape")
        openAndClosePanel()
    }

    private func aboveDialog(_ host: String) {
        launch(host)
        app.buttons["Show dialog"].tap()
        XCTAssertTrue(app.staticTexts["Test dialog"].waitForExistence(timeout: 10))
        shoot("ios-dialog-\(host)")
        openAndClosePanel()
        let still = app.staticTexts["Test dialog"].waitForExistence(timeout: 10)
        if !still { app.debugDescription.split(separator: "\n").forEach { print("TREE \($0)") } }
        XCTAssertTrue(still, "dialog still there")
    }

    func testAboveComposeDialog() { aboveDialog("compose") }

    /// What VoiceOver and Switch Control rely on: the button can be found and pressed through accessibility.
    func testAccessibility() {
        for host in ["swiftui", "compose"] {
            launch(host)
            XCTAssertTrue(bubble.isHittable, "\(host): \(bubble.frame)")
            bubble.tap()
            XCTAssertTrue(panel.waitForExistence(timeout: 20))
        }
    }

    /// The app opens the panel (Inspectra.open), not a tap on the button: XCUITest closes a native alert by itself before it taps
    /// anything that the alert could block. The button itself is above the alert too, which docs/IPHONE-CHECK.md checks by hand.
    func testPanelAboveNativeAlert() {
        launch("swiftui", extra: ["-open-later"])
        app.buttons["Show dialog"].tap()
        let dialog = app.staticTexts["Test dialog"]
        XCTAssertTrue(dialog.waitForExistence(timeout: 6))
        XCTAssertTrue(panel.waitForExistence(timeout: 20), "panel opens")
        panel.tap()
        XCTAssertTrue(panel.waitForNonExistence(timeout: 10), "panel closes")
        XCTAssertTrue(dialog.waitForExistence(timeout: 5), "the alert is still there")
        app.buttons["Close dialog"].tap()
        XCTAssertTrue(dialog.waitForNonExistence(timeout: 5), "and still works")
    }

    func testPanelShowsATool() {
        launch("swiftui")
        bubble.tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 20))
        shoot("ios-panel")
        XCTAssertFalse(app.staticTexts["Tool content"].exists, "the hub comes first")
        tool.tap()
        XCTAssertTrue(app.staticTexts["Tool content"].waitForExistence(timeout: 10))
        app.buttons["Back"].tap()
        app.buttons["Settings"].tap()
        let hide = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Hide: until the app is opened again'")).firstMatch
        XCTAssertTrue(hide.waitForExistence(timeout: 10))
        shoot("ios-settings")
        hide.tap()
        XCTAssertTrue(app.buttons["Tap screen"].waitForExistence(timeout: 10))
        XCTAssertTrue(bubble.waitForNonExistence(timeout: 5), "hidden")
        launch("swiftui")
    }

    /// Inspectra's window is above alerts. The share sheet has to open above that, and give the panel back.
    func testShareSheetOpensAboveThePanel() {
        launch("swiftui")
        bubble.tap()
        XCTAssertTrue(tool.waitForExistence(timeout: 20))
        tool.tap()
        app.buttons["Share a file"].tap()
        let file = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'inspectra-test'")).firstMatch
        let up = file.waitForExistence(timeout: 30)
        shoot("ios-share")
        if !up { app.debugDescription.split(separator: "\n").forEach { print("TREE \($0)") } }
        XCTAssertTrue(up, "the share sheet shows the file")
        // A phone has a cross for it, an iPad closes its bubble on a tap beside it.
        let close = app.buttons["header.closeButton"].exists ? app.buttons["header.closeButton"] : app.buttons["Close"]
        if close.exists { close.tap() } else { app.coordinate(withNormalizedOffset: CGVector(dx: 0.05, dy: 0.05)).tap() }
        XCTAssertTrue(file.waitForNonExistence(timeout: 10), "closed")
        panel.tap()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20), "button is back")
    }

    /// The same for the screen of the Files app, which the system runs in a process of its own.
    func testFilePickerOpensAboveThePanel() {
        launch("swiftui")
        bubble.tap()
        XCTAssertTrue(tool.waitForExistence(timeout: 20))
        tool.tap()
        app.buttons["Pick a file"].tap()
        let cancel = app.buttons["Cancel"].firstMatch
        let up = cancel.waitForExistence(timeout: 30)
        shoot("ios-pick")
        if !up { app.debugDescription.split(separator: "\n").forEach { print("TREE \($0)") } }
        XCTAssertTrue(up, "the files show")
        cancel.tap()
        XCTAssertTrue(cancel.waitForNonExistence(timeout: 10), "closed")
        panel.tap()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20), "button is back")
    }

    func testDragToTheBottomHides() {
        launch("swiftui")
        let target = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.92))
        bubble.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.1, thenDragTo: target, withVelocity: .slow, thenHoldForDuration: 0.5)
        XCTAssertTrue(bubble.waitForNonExistence(timeout: 5), "hidden")
        XCTAssertFalse(app.staticTexts["Hide until the app is opened again"].exists, "the place to drop it is gone too")
        app.buttons["Tap screen"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10), "nothing invisible blocks the app")
        launch("swiftui")
    }

    func testClosedPanelsAreReleased() {
        app.launchArguments = atTheRight + ["-diagnostics"]
        app.launch()
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 20)
        for _ in 1...3 { openAndClosePanel() }
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 60)
    }

    private func waitForStatus(_ text: String, timeout: TimeInterval) {
        let status = app.staticTexts.matching(identifier: "test.status").matching(NSPredicate(format: "label == %@", text)).firstMatch
        XCTAssertTrue(status.waitForExistence(timeout: timeout), "\(text), but: \(app.staticTexts["test.status"].firstMatch.label)")
    }

    /// iPad: a second window gets a button and a panel of its own, and leaves nothing behind when it is closed.
    func testSeveralWindows() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "iPad only")
        app.launchArguments = atTheRight + ["-diagnostics"]
        app.launch()
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 20)
        app.buttons["New window"].firstMatch.tap()
        waitForStatus("2 scenes, 2 windows, 2 controllers", timeout: 20)
        shoot("ipad-windows")
        print("RESULT buttons on screen: \(app.descendants(matching: .any).matching(identifier: "Open Inspectra").count)")
        bubble.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 20))
        XCTAssertEqual(app.buttons.matching(identifier: "Close Inspectra").count, 1, "one panel")
        shoot("ipad-panel")
        panel.tap()
        app.buttons["Close other windows"].firstMatch.tap()
        sleep(3)
        app.activate()
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 60)
    }

    func testBackgroundAndReturn() {
        launch("compose")
        XCUIDevice.shared.press(.home)
        sleep(2)
        app.activate()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20))
        XCTAssertEqual(app.descendants(matching: .any).matching(identifier: "Open Inspectra").count, 1, "one button only")
        openAndClosePanel()
    }
}
