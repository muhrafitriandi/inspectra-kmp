import XCTest

final class FloatingButtonTests: XCTestCase {
    private let app = XCUIApplication()
    private var bubble: XCUIElement { app.descendants(matching: .any)["Inspectra UAT"] }
    private var panel: XCUIElement { app.staticTexts["About this app"] }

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
        app.buttons["Close"].tap()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20), "button is back")
        XCTAssertFalse(panel.exists, "panel is gone")
    }

    private func hostKeepsWorking(_ host: String) {
        launch(host)
        app.buttons["Tap sample"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10))
        shoot("ios-\(host)")
        openAndClosePanel()
        XCTAssertTrue(app.staticTexts["Taps: 1"].exists, "host state kept")
        // The host's window must be the key window again, or typing goes nowhere.
        app.textFields.firstMatch.exists ? app.textFields.firstMatch.tap() : app.descendants(matching: .any)["sample.field"].tap()
        app.typeText("abc")
        XCTAssertTrue(app.staticTexts["Typed: abc"].waitForExistence(timeout: 10), "typing works")
        shoot("ios-keyboard-\(host)")
        openAndClosePanel()
    }

    func testComposeHostKeepsWorking() { hostKeepsWorking("compose") }
    func testSwiftUIHostKeepsWorking() { hostKeepsWorking("swiftui") }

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
        XCTAssertEqual(bubble.frame.width, 56, accuracy: 1, "size kept: \(bubble.frame)")
        XCTAssertTrue(screen.contains(bubble.frame), "\(bubble.frame) in \(screen)")
        XCTAssertGreaterThan(bubble.frame.maxX, screen.width * 0.85, "at the edge: \(bubble.frame) in \(screen)")
        app.buttons["Tap sample"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10), "host works in landscape")
        openAndClosePanel()
    }

    private func aboveDialog(_ host: String) {
        launch(host)
        app.buttons["Show dialog"].tap()
        XCTAssertTrue(app.staticTexts["Sample dialog"].waitForExistence(timeout: 10))
        shoot("ios-dialog-\(host)")
        openAndClosePanel()
        let still = app.staticTexts["Sample dialog"].waitForExistence(timeout: 10)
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

    /// XCUITest closes a native alert by itself before it taps anything else in the app. Taps through the home screen's app are
    /// the same touches, without that help.
    private func touch(_ element: XCUIElement) {
        let center = CGVector(dx: element.frame.midX, dy: element.frame.midY)
        XCUIApplication(bundleIdentifier: "com.apple.springboard").coordinate(withNormalizedOffset: .zero).withOffset(center).tap()
    }

    func testAboveNativeAlert() {
        launch("swiftui")
        app.buttons["Show dialog"].tap()
        XCTAssertTrue(app.staticTexts["Sample dialog"].waitForExistence(timeout: 10))
        touch(bubble)
        XCTAssertTrue(panel.waitForExistence(timeout: 20), "panel opens")
        shoot("ios-panel-over-alert")
        touch(app.buttons["Close"])
        XCTAssertTrue(panel.waitForNonExistence(timeout: 10), "panel closes")
        XCTAssertTrue(app.staticTexts["Sample dialog"].waitForExistence(timeout: 10), "the alert is still there")
        app.buttons["Close dialog"].tap()
        XCTAssertTrue(app.staticTexts["Sample dialog"].waitForNonExistence(timeout: 5), "and still works")
    }

    /// The same, opened by the app: also the test of Inspectra.open.
    func testOpenedByTheAppOverAnAlert() {
        launch("swiftui", extra: ["-open-later"])
        app.buttons["Show dialog"].tap()
        XCTAssertTrue(app.staticTexts["Sample dialog"].waitForExistence(timeout: 6))
        XCTAssertTrue(panel.waitForExistence(timeout: 20), "panel opens")
        app.buttons["Close"].tap()
        XCTAssertTrue(panel.waitForNonExistence(timeout: 10), "panel closes")
        print("RESULT alert after the panel: \(app.staticTexts["Sample dialog"].waitForExistence(timeout: 5))")
    }

    func testPanelShowsATool() {
        launch("swiftui")
        bubble.tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 20))
        shoot("ios-panel")
        panel.tap()
        XCTAssertTrue(app.staticTexts["Bundle: io.github.muhrafitriandi.sample"].waitForExistence(timeout: 10))
        app.buttons["Back"].tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 10))
        app.buttons["Hide button until restart"].tap()
        XCTAssertTrue(app.buttons["Tap sample"].waitForExistence(timeout: 10))
        XCTAssertTrue(bubble.waitForNonExistence(timeout: 5), "hidden")
    }

    func testClosedPanelsAreReleased() {
        app.launchArguments = atTheRight + ["-diagnostics"]
        app.launch()
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 20)
        for _ in 1...3 { openAndClosePanel() }
        waitForStatus("1 scenes, 1 windows, 1 controllers", timeout: 60)
    }

    private func waitForStatus(_ text: String, timeout: TimeInterval) {
        let status = app.staticTexts.matching(identifier: "sample.status").matching(NSPredicate(format: "label == %@", text)).firstMatch
        XCTAssertTrue(status.waitForExistence(timeout: timeout), "\(text), but: \(app.staticTexts["sample.status"].firstMatch.label)")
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
        print("RESULT buttons on screen: \(app.descendants(matching: .any).matching(identifier: "Inspectra UAT").count)")
        bubble.firstMatch.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        XCTAssertTrue(panel.waitForExistence(timeout: 20))
        XCTAssertEqual(app.staticTexts.matching(identifier: "About this app").count, 1, "one panel")
        shoot("ipad-panel")
        app.buttons["Close"].firstMatch.tap()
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
        XCTAssertEqual(app.descendants(matching: .any).matching(identifier: "Inspectra UAT").count, 1, "one button only")
        openAndClosePanel()
    }
}
