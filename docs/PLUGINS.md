# JessicaWA Plugin Development Guide

JessicaWA includes a sandboxed JavaScript plugin engine for extending WhatsApp behavior without rebuilding the module APK. Plugins are distributed as `.jwaplugin` ZIP archives and managed from **Plugin Engine** in the JessicaWA Manager app.

---

## Archive Structure (`.jwaplugin`)

A `.jwaplugin` file is a standard ZIP archive containing a manifest and an entry script:

```text
my-plugin.jwaplugin
├── manifest.json
└── index.js
```

### `manifest.json` Schema

```json
{
  "id": "org.example.plugin.quicktools",
  "name": "Quick Slash Tools",
  "version": "1.0.0",
  "author": "yourname",
  "entry": "index.js",
  "permissions": [
    "chat.modify_outgoing",
    "storage.local",
    "ui.toast"
  ],
  "allowed_domains": []
}
```

| Field | Required | Description |
| :--- | :--- | :--- |
| `id` | Yes | Unique reverse-DNS identifier for the plugin. |
| `name` | Yes | Human-readable display name shown in Plugin Manager. |
| `version` | No | Semantic version string (default: `1.0.0`). |
| `author` | No | Author handle or name. |
| `entry` | No | Entry JavaScript filename inside the archive (default: `index.js`). |
| `permissions` | No | Explicit list of runtime permissions required by the script. |
| `allowed_domains` | Conditional | Hostname allowlist; **required** when `network.http` is declared. Subdomains of listed entries are permitted. |

---

## Permissions

All sensitive host capabilities are denied by default unless declared in `manifest.json`:

| Permission | Scope |
| :--- | :--- |
| `chat.modify_outgoing` | Register `jwa.onSlashCommand` and `jwa.onBeforeSend` hooks to rewrite or cancel outgoing text. |
| `chat.read` | Receive `onMessageReceived`, `onMessageRevoked`, `onStatusViewed`, and `onChatOpened` event payloads. |
| `chat.send` | Send messages via `jwa.reply(chatId, text)` (subject to a 5 messages/minute rate limit). |
| `storage.local` | Read and write isolated per-plugin key-value storage (`jwa.storage.get` / `set`). |
| `ui.toast` | Display short toast notifications (`jwa.toast`). |
| `network.http` | Perform HTTP requests via `jwa.http.fetch(url, opts)` routed through the Manager Bridge. Requests to hosts outside `allowed_domains` are rejected with HTTP 403. |

---

## Event & Helper API (`jwa.*`)

### Events

| Method | Mode | Payload / Signature | Return Value |
| :--- | :--- | :--- | :--- |
| `jwa.onSlashCommand(cmd, fn)` | Sync | `fn(args, { chatId })` | `{ text: "..." }` to rewrite, or `{ cancel: true }` to abort send |
| `jwa.onBeforeSend(fn)` | Sync | `fn({ text, chatId })` | `{ text: "..." }` to rewrite, or `{ cancel: true }` to abort send |
| `jwa.onMessageReceived(fn)` | Async | `fn({ sender, chatId, text, isGroup })` | Ignored |
| `jwa.onMessageRevoked(fn)` | Async | `fn({ chatId, messageId, sender })` | Ignored |
| `jwa.onStatusViewed(fn)` | Async | `fn({ sender, isMedia, caption })` | Ignored |
| `jwa.onChatOpened(fn)` | Async | `fn({ chatId })` | Ignored |

### Helpers

- `jwa.toast(text)` — Displays a short toast notification.
- `jwa.storage.get(key)` / `jwa.storage.set(key, value)` — Isolated key-value storage persisted in the JessicaWA Manager process.
- `jwa.http.fetch(url, opts)` — Executes an HTTP request inside the JessicaWA Manager process (never inside WhatsApp). `opts` accepts `{ method, headers, body, contentType }`. Returns `{ ok, status, body }` or `{ ok: false, status, error }`.
- `jwa.reply(chatId, text)` — Sends a reply message through WhatsApp (rate-limited to 5 replies per minute).

---

## Sandbox Limits & Process Isolation

To prevent buggy or malicious scripts from crashing or freezing WhatsApp, the runtime enforces:

- **Dedicated Worker Thread**: Scripts run on a single-threaded sandbox executor (`JWA-PluginSandbox`), isolated from the WhatsApp UI thread.
- **500 ms Watchdog**: Every invocation has a hard 500 ms execution deadline enforced via instruction-count interruption (`while (true) {}` is terminated automatically).
- **16 MB Memory Cap**: Script invocations exceeding the 16 MB allocation delta threshold are aborted.
- **3-Strike Circuit Breaker**: A plugin that throws or times out 3 consecutive times is automatically disabled until reset.
- **Zero Java Reflection**: Host Java/Android classes (`java.*`, `Packages.*`) are blocked at the engine level (`ClassShutter`). Only plain JSON DTOs cross the boundary.
- **Two-Process Network Isolation**: `jwa.http.fetch` and persistent storage are proxied over ContentProvider IPC (`JessicaWABridgeProvider`) to the JessicaWA Manager process.

---

## Example Plugin

`index.js`:

```javascript
jwa.onSlashCommand("calc", function (args, ctx) {
  var expr = String(args || "").trim();
  if (!/^[0-9+\-*\/().\s]+$/.test(expr)) {
    jwa.toast("Invalid expression");
    return { cancel: true };
  }
  try {
    var result = Function('"use strict"; return (' + expr + ')')();
    return { text: expr + " = *" + String(result) + "*" };
  } catch (e) {
    jwa.toast("Evaluation failed");
    return { cancel: true };
  }
});
```

---

## Plugin Store Registry (`plugins.json`)

The Plugin Manager can fetch remote registries formatted as a JSON array:

```json
[
  {
    "id": "org.example.plugin.quicktools",
    "name": "Quick Slash Tools",
    "version": "1.0.0",
    "author": "yourname",
    "description": "Slash commands for inline calculations and text templates.",
    "download_url": "https://example.com/quicktools-1.0.0.jwaplugin"
  }
]
```
