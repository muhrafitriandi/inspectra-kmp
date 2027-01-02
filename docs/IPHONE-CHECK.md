# Check on a real iPhone

The simulator can't answer these. This uses the app that the iOS UI tests run against. About ten minutes.

1. Run `cd ios-tests && xcodegen generate && open TestHost.xcodeproj`.
2. In Xcode: target TestHost → Signing & Capabilities → choose your team. Connect the iPhone, choose it, press Run.

| # | Do this | Expect |
| --- | --- | --- |
| 1 | Look at the button | Dark rounded square with three lines at the right edge, clear of the home indicator |
| 2 | Drag it slowly, then flick it to the left | It follows your finger without shaking, then sits at the left edge |
| 3 | Tap right beside it, and on "Tap screen" | The app reacts as usual |
| 4 | Type in "Name" | The button moves above the keyboard. Typing still works after you open and close the panel |
| 5 | Show the dialog, then tap the button | The panel opens. After closing it, the dialog is still there |
| 6 | Turn the phone both ways | The button stays at the edge, clear of the notch |
| 7 | Swipe home and come back; close the app and open it again | One button, where you left it |
| 8 | Turn on VoiceOver, touch the button, double-tap | It says "Open Inspectra, button", and the panel opens |
| 9 | Drag the button to the bottom middle | A label says what will happen and turns red. The button is gone until you close the app and open it again |
| 10 | Product → Scheme → Edit Scheme → Arguments: add `-swiftui`, run again, repeat 3 to 5 | The same in an app without Compose |
