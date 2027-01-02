# 0011: A mock editor that allows everything

Status: accepted. Date: 2 January 2027. Step 2 of [the design](../design/toolbox.md).

## Decision

- **Lists suggest, they never limit.** Any method that HTTP allows, any status from 200 to 999 and any delay up to ten minutes can be typed. Tests send the statuses 600 and 999 through Ktor and through OkHttp, because neither documents that it takes them. 1xx stays out: it only announces an answer.
- **A mock can start with a path,** such as `/v1/users`. It then fits every server, so it still works after a switch from staging to production. Mocks made from a call start that way now. Full addresses and `*` work as before, and so do the mocks that are already saved.
- **The text is the only truth about a body.** Fields and JSON are two views of it, so they can't disagree. A change in Fields writes the text again, with every name in its place and every number exactly as it was: `1.50` stays `1.50`, and long ids keep all their digits.
- **Inspectra checks JSON itself** (`JsonCheck`, about 130 lines). The library takes `{"a": oops}` as if it had quotes, keeps one of two fields with the same name, and doesn't say in which line a mistake is. Fields would change such a body without a word.
- **A body with a mistake can be saved.** How the app handles it can be just what someone wants to see.
- **A number never turns into a text by itself.** A typo would change the type that the app gets. The old number comes back, with a message about how to change the type.
- **Nothing asks "are you sure?".** Deleting, removing a field and leaving without saving happen at once and can be undone. Undo in a body only works while nothing has been typed since.
- **A copied mock is switched off and stands below its original.** The upper one answers, so it would never get a turn.

## Consequences

- Above 20,000 characters the JSON view only shows the body, because a text field would lay out all of it at once. Fields can still change it.
- "Used 3 times" counts since the app started. It isn't saved.
- The address of a mock is tried on the recorded calls while someone types it. A mock that fits none of them can be right too, so that is a remark and no mistake.
