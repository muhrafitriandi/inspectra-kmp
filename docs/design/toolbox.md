# Design: the hub, collections and a better mock editor

Status: **approved**, with the recommended answers. Date: 2 January 2027. [Section 10](#10-order-of-work) is the order in which it is built.

The look and the flows were explored in a clickable prototype, whose direction is approved. This document says what gets built, how, and in which order. The prototype isn't specification: where the two differ, this document wins, and [section 11](#11-where-this-differs-from-the-prototype) lists every difference.

## 1. What changes for an app

**Nothing.** `inspect(redact)` stays the only public function, the no-op stays one empty function, and no setup step is added. Everything here lives behind `InternalInspectraApi`, in the debug library.

## 2. Decisions for you

| # | Question | Recommendation |
| --- | --- | --- |
| 1 | Collections are the first recorded network data that Inspectra writes to the phone. Is that fine? | **Yes, but only what someone saves.** Masked before it is stored, kept out of backups, gone with the app. The list of recorded calls stays in memory |
| 2 | What should play back do with an answer that has hidden values? | **Let the server answer it,** and say so in the collection. A hidden value is the text `•••`: the app would store it as its token, or crash because it expected a number. A switch on the saved call plays it back anyway |
| 3 | The prototype has eight share formats. Build all now? | **Five first:** collection, Markdown, plain text, cURL and HAR. HTML, HTTP file and Postman follow when someone asks |
| 4 | One big version, or several? | **Six steps, each with its own pull request** ([section 10](#10-order-of-work)). Each leaves something usable, and you decide after each whether to publish it |

## 3. What gets built

### The hub and the button

- The button opens a full screen with one line per tool: icon, name and live status ("15 calls, 4 with problems"). Tools that change what the app gets stand in a group of their own.
- **It shows only tools that exist,** so two lines at first: Network and Mocking. The other ten in the prototype show that the shape holds, and aren't part of this design. The search field appears from nine tools on.
- On a wide window (from 680 dp) the hub is a side column, next to the list and the detail.
- Hiding the button: for 10 seconds, until the app is opened again, or (Android) until it is turned on again. Dragging it to the bottom is the second choice. iOS has no third choice, because nothing else there could open Inspectra.

### Network

- **List:** method, path, status, duration and the time of the request. Search looks in URLs, headers and bodies, and says where it found something. Method and status filters can each be removed, or all at once.
- **Call:** headers sorted by name, bodies as a tree or as JSON, copy and share for each part.
- **Select:** hold a call, then tick more. Share, save, compare or mock them.
- **Problem report:** what happened, what was expected, the calls before it, app and phone.
- **Compare** ([section 7](#7-compare)) and **collections** ([section 5](#5-collections)).

### Mocking

- **List:** mocks and collections. Hold an item to duplicate, rename, share or delete it. Deleting can be undone for 5 seconds.
- **Collections open here too,** down to one call. It is the same screen as in Network, with the same data.
- **Editor:** pick or type any method, a status from 200 to 999, and a delay up to 600,000 ms. Shortcuts for common situations: empty list, server error, signed out, no connection, timeout.
- **Body:** Fields and JSON edit the same text ([section 6](#6-editing-a-body)).

### Look

- One look, and it is dark, whatever the phone is set to. Colours, type and sizes come from the approved prototype and stand in `InspectraTheme`; controls in `core/ui` are used by every screen.
- Movement comes from `InspectraMotion`: 150 ms for a part that changes in its place, 200 ms for what comes onto the screen, always with the same easing.

## 4. Structure

No new module. `inspectra` keeps the shell, `inspectra-network` gets collections, compare and the editors, and `inspectra-core` gets three small additions and the parts that all screens share (`core/ui`).

### Changes to the tool contract

```kotlin
interface InspectraTool {
    // as today: id, title, risk, buttonNote, start(storage), Content(), clear()
    val icon: ImageVector
    /** One line for the hub. Null inside when there is nothing to say. */
    val status: StateFlow<ToolStatus?>
}

/** What the shell offers to a tool's screens. Replaces LocalToolBack. */
class ToolHost {
    /** The hub stands beside the tool. */
    val isWide: Boolean
    fun open(toolId: String)
    fun message(text: String, undo: (() -> Unit)? = null)
    suspend fun share(content: SharedContent)
    /** Null when the person chose nothing. */
    suspend fun pickFile(): PickedFile?
}

interface ToolStorage {
    fun names(): List<String>
    fun read(name: String): String?
    fun write(name: String, text: String)
    fun delete(name: String)
}
```

- `risk` already says which group a tool belongs to, so groups need nothing new.
- Storage changes from one text to several named ones. Otherwise every small edit would rewrite all collections.
- Mocks made with `0.1.0-alpha01` aren't carried over: the file moves, and converting it isn't worth code that stays forever.
- Tools still don't know the shell. Tests pass in a fake `ToolHost`.

### Inside `inspectra-network`

| Part | Job | Compose? |
| --- | --- | --- |
| `Collections` | Holds and saves collections, like `MockingTool` does for mocks | No |
| `CollectionFile` | Reads and writes the file format | No |
| `BodyDocument` | One body as text, with edits by path | No |
| `Comparison` | Differences between two calls | No |
| `ShareFormats` | Calls to text, one function per format | No |
| `PrivateData` | Finds what looks personal | No |
| Screens | Show the above | Yes |

Everything with rules is plain Kotlin in `commonMain`, so most tests run on the computer in seconds.

**Order in which a call is answered:** first a single mock that is on, then the collection that is played back, then the server.

## 5. Collections

### What is kept

A name, a note, labels and saved calls. Each saved call has a group, the masked request and response, and the date. An edited call also keeps its original, which makes "edited" and "undo my edit" possible.

- **Collect while I use the app:** one collection at a time can collect. It adds a finished call when its method, path pattern and status are new. Mocked and played back calls are never added.
- **Path pattern:** a path segment with a digit counts as an id, except versions such as `v2`. So `/menu/101` and `/menu/102` are one endpoint. This is a rule of thumb, and it will sometimes be wrong.

### The file

`sprint-10.inspectra.json`: plain JSON that Git can compare line by line.

```json
{
  "format": "inspectra-collection",
  "version": 1,
  "readableSince": 1,
  "name": "Sprint 10",
  "labels": ["Checkout"],
  "hosts": { "api": "https://api.example.com" },
  "calls": [
    {
      "group": "Checkout", "method": "POST", "host": "api", "path": "/v2/orders",
      "request": { "headers": ["Content-Type: application/json"], "body": { "voucher": "NGOPIHEMAT" } },
      "response": { "status": 422, "ms": 214, "headers": [], "body": { "code": "ORDER_INVALID" } }
    }
  ],
  "mocks": []
}
```

- Mocks use the same file under `mocks`, so there is one import, whatever is inside.
- A body that isn't JSON stands under `bodyText`.
- `version` rises only when an older Inspectra would misunderstand the file. One below `readableSince` says "update first" and changes nothing.
- One example file of every version stays in the tests for good.

### Import

- The file picker accepts a collection or a HAR file, up to 20 MB.
- **Every import is masked again with the default names.** A HAR file from another tool can hold real tokens.
- Calls that exist already are marked. When the answers differ: keep mine, take the file's, or keep both.
- Imported mocks arrive switched off, unless you choose otherwise. A file must not silently change what the app gets.
- A file that can't be read changes nothing, and the message says what is wrong.

### Play back

1. A saved call fits when method and path are the same.
2. Among several that fit, the one with the same host, query and body wins, in that order of importance. After that, the newest.
3. Answers with hidden values go to the server (decision 2). The collection shows which calls these are.
4. A call that isn't in the collection goes to the server.

The button says `PLAY` meanwhile, as it says `MOCK` for mocks. Play back stays on after a restart, as mocks do.

## 6. Editing a body

**One text is the truth.** Fields and JSON are two views of it, and neither has a copy of its own. That is what keeps them in step.

| Rule | Why |
| --- | --- |
| A change in Fields rewrites the text with its order kept | A renamed field stays in place, and Git shows one changed line |
| Numbers keep their exact text | `1.50` must not become `1.5`, and long ids must not lose digits. Reading them as numbers would do both |
| `25` is suggested as a number, `0812` as text | A phone number keeps its zero. The type can always be chosen |
| A number field never turns into text by itself | Otherwise a typo changes the type, and the app fails for a reason nobody sees |
| The same name twice in an object is refused | The app would read only one of them |
| JSON with a mistake: Fields names the place, the text stays | Nothing typed is lost |
| Undo works only while the body is unchanged since | It must not throw away newer typing |

Large bodies get better: today nothing above 20,000 characters can be edited, because a text field would freeze the app. Fields draws only the visible rows, so it has no such limit. The JSON view stays read-only above it.

## 7. Compare

Compares address, query, headers and bodies of both calls, plus status, time and size. Each difference is added, removed or changed, with a sign and a word, never by colour alone.

- **List items are matched by a key,** not by position: the first of `id`, `*_id`, `key`, `slug`, `code`, `field` or `name` that every item has and that is unique in both lists. Without one, position decides.
- **What changes with every call is kept apart,** such as `Date`, request ids and trace ids. Any field can be added to it, for that endpoint, and the choice is saved.
- **"Named in the error":** if the error answer contains the exact path of a field that was sent and changed, the field is marked. It is a hint, and the screen calls it that.
- **Hidden in both** means that Inspectra can't tell whether the value changed. The screen says so.
- The line-by-line view first skips equal lines at both ends, and compares at most 2,000 lines in between. Beyond that, only the list of changes is shown.
- For a failed call, the suggested partner is the newest one to the same endpoint that worked.

## 8. Privacy and safety

| Place | What can be there |
| --- | --- |
| Memory | The last 200 calls, masked. As today |
| Phone storage | Mocks and saved calls. Recorded ones are masked; what someone types is kept as typed |
| Shared files and copied text | Masked again on the way out, with the default names and every name given to `inspect(redact)` |

- **Personal data:** before sharing, values in fields such as `email`, `phone`, `address`, `lat` and `birthdate` are hidden and counted, with a switch to show them. It judges by name, so it helps but guarantees nothing, and the text on the screen doesn't claim more.
- **Typed secrets:** a token typed into a mock stays on that phone. It is masked when shared.
- **iOS backups:** Android's folder is already excluded from backups, **iOS's isn't today.** It matters more with saved calls, so step 1 fixes it.
- **Nothing is sent by itself.** Every file leaves through the system's share sheet, after a tap.
- **Release builds:** the no-op doesn't change. `store-check.py` also fails on the new file provider, whose name it already looks for.

## 9. Platforms

| | Android | iOS |
| --- | --- | --- |
| Share | System share sheet. Inspectra's own provider hands out the file, so it can't clash with the app's ([ADR 0012](../adr/0012-sharing.md)) | `UIActivityViewController`, from Inspectra's own window. An iPad needs an anchor for it |
| Choose a file | System file picker, no permission | `UIDocumentPickerViewController`, no setup |
| Shared file is deleted | At the next start, from the cache folder | The same |
| Button returns "when the app is opened again" | When the first screen is created without saved state and no other screen is alive | When the app starts again |
| Hold | Long press, and the same actions for TalkBack | Long press, and the same actions for VoiceOver |

**About the hide button bug:** "Hide button until restart" lives in memory, and Android usually keeps the process after the app is swiped away. That explains why the button stayed hidden, but it was only read in the code, not confirmed on a phone. The Android rule above doesn't depend on the process, and a test opens the app twice in one process.

### To prove before building on it

| Question | Where | If the answer is no |
| --- | --- | --- |
| Do the share sheet and the file picker open above Inspectra's own window on iOS? | Step 3 | Lower the window while they are open |
| Do statuses from 600 to 999 reach the app? OkHttp 4.12 and Ktor 3.3.3 accept them in their source, but it was never run | Step 2 | Allow up to 599, as today |
| Does the JSON reader accept words without quotes as values? Its source suggests so for single words | Step 2 | Check them separately, or Fields would show broken JSON as valid |
| Do WhatsApp, Slack and mail pass on `.inspectra.json` unchanged? | Step 4, by hand on real phones | Share it as `.json` |

## 10. Order of work

| Step | Content | Depends on |
| --- | --- | --- |
| 1 | **Hub and Network:** hub, hiding the button, list with time, search and filters, call with sorted headers and JSON view, iOS backup fix | |
| 2 | **Mock editor:** list with hold and undo, free method, status and delay, situations, Fields and JSON | 1 |
| 3 | **Select and share:** selecting, five formats, personal data check, problem report | 1 |
| 4 | **Collections:** save, collect, edit, group, file format, import, mocks in a file, collections inside Mocking | 2, 3 |
| 5 | **Compare** | 1, and 4 for saved calls |
| 6 | **Play back** | 4 |

**How each step is checked**
- **On the computer, for every push:** rules and file formats, including random input: edits by path followed by reading give the same value, applying a comparison to the first body gives the second, and writing and reading a file changes nothing.
- **On the Android emulator, for every pull request:** screens, button, share and file picker.
- **On the iOS simulator:** only when you ask for it, and needed once per step before publishing.
- **On your phone:** a short list of things to try, per step.

**Done** means: these checks pass, the README and `SETUP.md` fit the new screens, and a decision record exists for what is hard to change later (the file format, storage, play back).

## 11. Where this differs from the prototype

| Prototype | Here | Why |
| --- | --- | --- |
| Twelve inspectors | Two | The others don't exist yet. Each needs a design of its own |
| Eight formats | Five | Decision 3 |
| Every saved answer is played back | Not those with hidden values | Decision 2 |
| Fields unknown to this version survive in a file | They are dropped | Keeping them needs extra code in every edit, and `readableSince` already protects against real damage |
| Check a collection against today, Problems tab | Later | Both are only useful once collections have been used for a while |
| The file example says version 2 | Version 1 | It was an example |
| Opening a file straight from a chat | Later | It needs an `Info.plist` entry on iOS. Import works without it |

Also later: sending a call again, one field over time, and tests from a collection.
