# 0003: The iOS button is a button-sized window

Status: accepted, to be confirmed on a real device in Phase 1. Date: 1 January 2027.

## Decision

Each `UIWindowScene` gets a 56 pt `UIWindow` above the alert level. The panel is a second, full-size window that exists only while it is open. Touches outside the button never reach Inspectra, so there is no pass-through hit testing.

## Evidence

`OverlayTests`, 8 of 8 on an iPhone 17 Pro simulator, Xcode 16.4:
- Compose and SwiftUI hosts both keep working, including typing after the panel closes.
- The button can be used while the keyboard is open, over a Compose dialog, after rotation, and after background and return.
- A native alert is still there, and still works, after the panel opened and closed over it.
- Accessibility finds and presses the button.

## Lessons for Phase 1

- **Draw the circle as an image.** With a corner radius on the button, or on a view behind it, `isHittable` was false. Square, image and filled backgrounds worked (9 variants compared). The cause is unknown, so keep the test.
- **Use a real `UIButton`.** A label with a button's traits failed the same check.
- **The button's window must refuse to become the key window.** The panel does become key, and hands that back to the host on close.
- **Follow the keyboard.** It covers the button otherwise.
- **Set `enforceStrictPlistSanityCheck = false` for the panel.** Otherwise Compose demands an Info.plist key that a SwiftUI host has no reason to set.
- **Measure drags in scene coordinates.** The button's own window moves with the finger.
- **XCUITest closes native alerts by itself** before it taps elsewhere. The alert test therefore opens the panel without a tap.

## Not tested

Real devices, iPad and several scenes, VoiceOver itself, other iOS versions, leaks. If a real device disagrees, the fallback is that the app wraps its root composable, which costs support for native hosts.
