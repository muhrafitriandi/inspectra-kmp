# 0013: Keep calls in collections, one file each

Status: accepted. Date: 2 January 2027. Step 4 of [the design](../design/toolbox.md).

## Decision

- **Only what someone saves is written to the phone,** or what they let a collection collect. The list of recorded calls stays in memory. Everything was masked before, lies outside of backups, and goes with the app.
- **One file per collection, in [the shared format](../COLLECTION-FORMAT.md).** One code writes and reads both, and an edit rewrites one collection instead of all. A file that can't be read is left alone, and the others still open.
- **An endpoint is a path in which every segment with a digit is an id,** except versions such as `v2`. It decides what "new" means for collecting, saving and importing. It is a rule of thumb, and it is wrong for a path like `/top10`.
- **Editing a saved call keeps its original,** so "edited" can be shown and taken back. The original never leaves the phone: someone may have edited the call to take something out of it.
- **Undo puts back one collection as it was, with the calls that were collected since.** The app keeps running while someone edits.
- **Imports are masked with the names of every client of the app,** and so is what someone typed by hand, when it is shared. Both never went through a client.
- **Imported mocks are off, unless someone switches them on.** A file must not silently change what the app gets.
- **Inspectra's tools read files through `ToolHost.pickFile`,** which opens the picker of the system. It accepts every type, because no app knows what an `.inspectra.json` file is.

## Consequences

- `ToolStorage` holds several named texts instead of one. Nothing that was published used it.
- A collection is kept in memory as a whole. That is fine for some hundred calls with bodies of at most 250,000 characters, and not meant for thousands.
