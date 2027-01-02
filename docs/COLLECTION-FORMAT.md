# The `.inspectra.json` file

What Inspectra writes when someone shares calls or mocks as a collection, and what "Import" reads. Plain JSON, so Git shows a change line by line, and a script can read or write it.

```json
{
  "format": "inspectra-collection",
  "version": 1,
  "readableSince": 1,
  "name": "Sprint 10",
  "note": "Checkout with a voucher",
  "labels": ["Checkout"],
  "hosts": { "api": "https://api.example.com" },
  "calls": [
    {
      "group": "Orders",
      "method": "POST",
      "host": "api",
      "path": "/v1/orders",
      "query": "dry=1",
      "at": "2027-01-02T08:15:30.120Z",
      "request": {
        "headers": ["Content-Type: application/json"],
        "body": { "item": 7 }
      },
      "response": {
        "status": 422,
        "ms": 214,
        "headers": ["Content-Type: application/json"],
        "body": { "message": "Out of stock" }
      }
    }
  ],
  "mocks": [
    {
      "on": true,
      "method": "GET",
      "url": "/v1/menu",
      "delayMs": 300,
      "status": 500,
      "headers": ["Content-Type: application/json"],
      "body": { "message": "Try again later" }
    }
  ]
}
```

Only `format`, and `method`, `host` and `path` of a call, or `url` of a mock, are needed. Everything else can be left out.

| Field | Meaning |
| --- | --- |
| `version` | Rises only when an older Inspectra would misunderstand the file. A new field that it can ignore is no reason |
| `readableSince` | The oldest version that still understands the file |
| `note`, `labels` | For people. Any text |
| `hosts` | The servers, under short names. Change the address here to use the file with another server |
| `group` | Calls of one group stand together |
| `handmade` | `true` when someone wrote the call, so it never happened |
| `query` | As in the URL. Left out when there is none |
| `status` | Left out when no answer came. Then `failure` says why |
| `ms` | How long the answer took |
| `body` | A JSON body, as JSON. Any other text is in `bodyText`. `bodyNote` says why a body is missing, such as an image |

A mock has the fields of a response, and:

| Field | Meaning |
| --- | --- |
| `on` | Whether it was on. An imported mock is off anyway, unless someone wants it on |
| `method` | Left out when it answers every method |
| `url` | As typed in the editor: a path fits every server, and `*` stands for any text |
| `bodyContains` | Answers only requests with this text in their body |
| `delayMs` | How long the app waits for the answer |
| `failure` | `noConnection` or `timeout`, in place of an answer |

A file that can't be read changes nothing, and the message says what is wrong with it. Every import is masked again, because a file from another tool can hold real tokens. The phone stores its own collections in the same format, with a few more fields that never leave it.

A value of `•••` was masked before Inspectra stored it, or hidden by the person who shared the file.
