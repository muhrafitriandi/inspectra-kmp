# 0002: The Android button is a view inside each activity

Status: accepted. Date: 1 January 2027.

## Decision

`ActivityLifecycleCallbacks` adds a plain `View` to each activity's `decorView`. The panel is an activity of its own. No permission is needed.

## Evidence

`OverlayTest`, 6 of 6 on an emulator with API 34: the host keeps working, a plain `Activity` without Compose gets the button, its touches aren't marked as obscured, dragging snaps to a side, rotation keeps the button on screen, and the panel returns to the same host state.

## Consequences

- **Dialogs cover the button**, because they are separate windows. A test records this. Phase 1 needs a second way in, such as a launcher shortcut.
- Not tested: other API levels, real devices, split screen, the keyboard, TalkBack, leaks.
