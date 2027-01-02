# 0014: Compare calls by meaning, and say what it can't tell

Status: accepted. Date: 2 January 2027. Step 5 of [the design](../design/toolbox.md).

## Decision

- **Changes are found in the JSON, not in its text.** The order of fields says nothing. The line by line view is there for people who want to see the text.
- **Items of a list are matched by the first field that every item has and that is different in each:** `id`, something that ends in `_id` or `Id`, `key`, `slug`, `code`, `field`, `name`. Without one, by their place. The same items in another order are one change.
- **What changes with every call is kept apart, not hidden:** dates, lengths, cookies, request and trace ids. The list is fixed. People add to it per endpoint, and only these names are written to the phone.
- **"Named in the error" needs an exact name.** The path of a changed field of the request body stands in the error as a whole text, in one of the usual ways to write a path. Searching in sentences would guess too often.
- **A value that is masked in both calls is reported as unknown.** Masking happens before storage, so nobody can look.
- **The shared text is masked again and never has what looks personal.** There is no list to tick as in sharing calls: nobody would check every change.

## Consequences

- Two texts with more than 2,000 lines between their first and last difference aren't shown line by line. That would take too much memory on a phone. The list of changes still has everything.
- Comparing runs outside the main thread and nothing of it is kept.
