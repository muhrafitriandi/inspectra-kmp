# The `.inspectra.json` file

What Inspectra writes when someone shares calls as a collection. Plain JSON, so Git shows a change line by line, and a script can read or write it.

```json
{
  "format": "inspectra-collection",
  "version": 1,
  "readableSince": 1,
  "name": "Sprint 10",
  "hosts": { "api": "https://api.example.com" },
  "calls": [
    {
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
  ]
}
```

| Field | Meaning |
| --- | --- |
| `version` | Rises only when an older Inspectra would misunderstand the file. A new field that it can ignore is no reason |
| `readableSince` | The oldest version that still understands the file |
| `hosts` | The servers, under short names. Change the address here to use the file with another server |
| `query` | As in the URL. Left out when there is none |
| `status` | Left out when no answer came. Then `failure` says why |
| `ms` | How long the answer took |
| `body` | A JSON body, as JSON. Any other text is in `bodyText`. `bodyNote` says why a body is missing, such as an image |

A value of `•••` was masked before Inspectra stored it, or hidden by the person who shared the file.
