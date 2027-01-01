# 0002: The Android button is a view inside each activity

Status: accepted. Date: 1 January 2027.

## Decision

`ActivityLifecycleCallbacks` adds a plain `View` to each activity's `decorView`. The panel is an activity of its own. No permission is needed.

## Evidence

`OverlayTest`, 6 of 6 on an emulator with API 34: the host keeps working, a plain `Activity` without Compose gets the button, its touches aren't marked as obscured, dragging snaps to a side, rotation keeps the button on screen, and the panel returns to the same host state.

## Consequences

- **Dialogs cover the button**, because they are separate windows. A test records this. The second way in is an "Inspectra" shortcut on the app's icon, which opens the panel over the dialog (Phase 1).
- **Phase 1 added:** the button follows the keyboard, remembers its place, and closed activities are released. `FloatingButtonTest` runs on API 24 and 34; the keyboard test needs API 30, the shortcut test API 25.
- Not tested: real devices, split screen, TalkBack.
