import XCTest

final class OverlayTests: XCTestCase {
    private let app = XCUIApplication()
    private var bubble: XCUIElement { app.descendants(matching: .any)["Inspectra UAT"] }
    private var panel: XCUIElement { app.staticTexts["Inspectra panel"] }

    override func setUp() { continueAfterFailure = false }
    override func tearDown() { XCUIDevice.shared.orientation = .portrait }

    private func launch(_ host: String) {
        app.launchArguments = host == "swiftui" ? ["-swiftui"] : []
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
        app.buttons["Close panel"].tap()
        XCTAssertTrue(bubble.waitForExistence(timeout: 20), "button is back")
        XCTAssertFalse(panel.exists, "panel is gone")
    }

    private func hostKeepsWorking(_ host: String) {
        launch(host)
        app.buttons["Tap host"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10))
        shoot("ios-\(host)")
        openAndClosePanel()
        XCTAssertTrue(app.staticTexts["Taps: 1"].exists, "host state kept")
        // The host's window must be the key window again, or typing goes nowhere.
        app.textFields.firstMatch.exists ? app.textFields.firstMatch.tap() : app.descendants(matching: .any)["host.field"].tap()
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
        app.buttons["Tap host"].tap()
        XCTAssertTrue(app.staticTexts["Taps: 1"].waitForExistence(timeout: 10), "host works in landscape")
        openAndClosePanel()
    }

    private func aboveDialog(_ host: String) {
        launch(host)
        app.buttons["Show dialog"].tap()
        XCTAssertTrue(app.staticTexts["Host dialog"].waitForExistence(timeout: 10))
        shoot("ios-dialog-\(host)")
        openAndClosePanel()
        let still = app.staticTexts["Host dialog"].waitForExistence(timeout: 10)
        if !still { app.debugDescription.split(separator: "\n").forEach { print("TREE \($0)") } }
        XCTAssertTrue(still, "dialog still there")
    }

    func testAboveComposeDialog() { aboveDialog("compose") }
    func testAboveNativeAlert() { aboveDialog("swiftui") }

    /// What VoiceOver and Switch Control rely on: the button can be found and pressed through accessibility.
    func testAccessibility() {
        for host in ["swiftui", "compose"] {
            launch(host)
            XCTAssertTrue(bubble.isHittable, "\(host): \(bubble.frame)")
            bubble.tap()
            XCTAssertTrue(panel.waitForExistence(timeout: 20))
        }
    }

    /// The app opens and closes the panel itself (12 s and 15 s after its start), so that no tap of XCUITest is involved.
    func testAlertExperiment() {
        app.launchArguments = ["-swiftui", "-variant=auto"]
        app.launch()
        app.buttons["Show dialog"].tap()
        let dialog = app.staticTexts["Host dialog"]
        XCTAssertTrue(dialog.waitForExistence(timeout: 6))
        XCTAssertTrue(panel.waitForExistence(timeout: 15), "opened by itself")
        shoot("ios-panel-over-alert")
        XCTAssertTrue(panel.waitForNonExistence(timeout: 10), "closed by itself")
        sleep(2)
        shoot("ios-alert-after-panel")
        XCTAssertTrue(dialog.exists, "the alert is still there")
        app.buttons["Close dialog"].tap()
        XCTAssertTrue(dialog.waitForNonExistence(timeout: 5), "and still works")
    }

    func testAccessibilityExperiment() {
        for variant in ["bare", "bare+pan", "bare+corner", "bare+window", "bare+color", "bare+small", "bare+corner+window+color+small", "bare+pan+corner+window+color", "bare"] {
            for host in ["swiftui"] {
                app.launchArguments = ["-variant=\(variant)"] + (host == "swiftui" ? ["-swiftui"] : [])
                app.launch()
                _ = bubble.waitForExistence(timeout: 20)
                sleep(1)
                print("InspectraSpike: RESULT variant=\(variant) host=\(host) hittable=\(bubble.isHittable)")
            }
        }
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
