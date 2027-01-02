# Decision records

Records 0001 to 0004 answer the questions of Phase 0. All its proofs passed together on commit `d3a5e6c`: [run 53157018879](https://github.com/muhrafitriandi/inspectra-kmp/actions/runs/53157018879).

| Record | Question | Answer |
| --- | --- | --- |
| [0001](0001-ktor-hook.md) | Can Inspectra see and mock every Ktor call, on iOS too? | Yes; the way changed in 0006 |
| [0002](0002-android-button.md) | Does a button inside each activity work? | Yes, but dialogs cover it |
| [0003](0003-ios-button.md) | Does a button-sized iOS window work? | Yes, in the simulator |
| [0004](0004-store-builds.md) | Can store builds leave Inspectra out completely? | Yes, on both platforms. Replaced by 0008 |
| [0005](0005-toolbox.md) | What shape do the toolbox and its tools have? | Two modules and a five-part tool |
| [0006](0006-network-inspector.md) | How does the network inspector record calls? | In Ktor's pipelines, masked before it is stored |
| [0007](0007-mocking.md) | How do mocks work? | They answer in the adapters, are saved on the device, and show on the button |
| [0008](0008-simple-integration.md) | How does an app add Inspectra? | One dependency for debug, a no-op for release, and one `inspect()` |
| [0009](0009-maven-central.md) | How do apps get it? | From Maven Central, published by the Release workflow |
| [0010](0010-hub.md) | What does the panel open on, and when does a hidden button come back? | A hub with live lines. When the app is opened again |
| [0011](0011-mock-editor.md) | What may a mock answer, and how is its body edited? | With anything HTTP allows; as fields or as JSON, which are two views of one text |
| [0012](0012-sharing.md) | How do calls leave the phone? | Through the share sheet of the system, in five formats, without what looks personal |
| [0013](0013-collections.md) | How are calls kept? | In collections that someone saves to, one file each, in the format that is shared |
| [0014](0014-compare.md) | What is different in two calls? | What was added, removed and changed by name, without what changes every time |
| [0015](0015-play-back.md) | How does a collection stand in for the server? | After the mocks and before the server, by method and path, and never with a hidden value |

Nothing ran on a real device yet: [the checklist](../IPHONE-CHECK.md). The throwaway code of Phase 0 is in the history, under [`spikes/` at `d3a5e6c`](https://github.com/muhrafitriandi/inspectra-kmp/tree/d3a5e6c/spikes).
