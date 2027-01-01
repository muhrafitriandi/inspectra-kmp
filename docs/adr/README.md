# Decision records

One record per Phase 0 question. All proofs passed together on commit `d3a5e6c`: [run 53157018879](https://github.com/muhrafitriandi/inspectra-kmp/actions/runs/53157018879).

| Record | Question | Answer |
| --- | --- | --- |
| [0001](0001-ktor-hook.md) | Can Inspectra see and mock every Ktor call, on iOS too? | Yes, by wrapping the engine |
| [0002](0002-android-button.md) | Does a button inside each activity work? | Yes, but dialogs cover it |
| [0003](0003-ios-button.md) | Does a button-sized iOS window work? | Yes, in the simulator |
| [0004](0004-store-builds.md) | Can store builds leave Inspectra out completely? | Yes, on both platforms |

Nothing ran on a real device. The code in `spikes/` is throwaway: Phase 1 starts clean and takes over the tests and the lessons.
