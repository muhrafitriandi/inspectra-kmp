# 0015: Play back a collection in place of the server

Status: accepted. Date: 2 January 2027. Step 6 of [the design](../design/toolbox.md).

## Decision

- **Mocks first, then the collection, then the server.** A mock is for one call and was made on purpose, so it wins.
- **Method and path have to be equal,** ids included: `/menu/2` must not get the answer of `/menu/1`. Among several, the same server, query and body decide, in this order, then the newest. A value that is masked in the saved request fits every other.
- **The best fit decides, also when its answer isn't complete.** Then the server answers. The second best would be an answer that nobody expects.
- **An answer isn't complete** when its body has a hidden value, wasn't kept, or didn't arrive to its end, or when it is a `304`, which has none. Someone can switch that off for a saved call. A masked header is left out instead, as in a mock: a `Set-Cookie` in every answer would keep whole collections from being played.
- **The answer is the text that was saved,** word for word. Headers that describe the original bytes or fill caches are left out.
- **It belongs to Mocking.** Without the mocking tool, nothing is ever played back.
- **Which collection plays is a file of its own.** So the first call of an app waits for the collections only when one is played back.

## Consequences

- Failed calls are played too, as no connection or as a timeout.
- Answers come at once. The time that the server took isn't played back.
- An app that loads a list page by page gets the same page again when only one was saved.
- Neither the switch nor "Play back anyway" is in a shared file: a file must not change what an app gets.
