# 0012: Share through the system, and hide what looks personal

Status: accepted. Date: 2 January 2027. Step 3 of [the design](../design/toolbox.md).

## Decision

- **Only the system's share sheet sends anything,** after a tap. Inspectra has no address of its own to send to.
- **Five formats:** Markdown and plain text to read, cURL to run again, HAR for other tools, and [a file of our own](../COLLECTION-FORMAT.md) that Inspectra will be able to open again.
- **The collection file is written by hand, not from a class.** kotlinx.serialization turns a price of `1.50` into `1.5` and rounds long numbers when it writes JSON that is part of a class. A test compares the whole file with a text, so the format can't change by accident.
- **What looks personal is hidden unless someone shows it:** emails, phone numbers, names of people, addresses, locations, birth dates, and numbers of documents and accounts. It is judged by the name of the field, like a password is, so it can miss something. The screen says "looks personal" and lists what it found. Secrets were masked before they were stored, so nothing can show those.
- **A report always hides personal data,** because nobody reads an attached file line by line.
- **Android: the provider that starts Inspectra also hands out the shared files.** It isn't exported, can only be read, and only gives a file to the app that was picked. The `FileProvider` of androidx does the same, but needs an XML resource and one more library.
- **iOS: the share sheet opens from Inspectra's own window,** which is above alerts. An iPad shows it in the middle.
- **Shared files are deleted when the app starts again.** Before that, the other app may still be reading them.

## Consequences

- A message or a copied text can have at most 100,000 characters. Android allows 1 MB for everything that an app sends at once, and crashes beyond it. Larger texts can only be shared as a file.
- An app that is stopped while another one still uploads the file can cut that off at its next start. Share it again then.
- `store-check.py` needs no change: the provider's name is one of the names that it already looks for.
