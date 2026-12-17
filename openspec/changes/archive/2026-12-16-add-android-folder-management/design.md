# Design

## Context

See `proposal.md` for motivation. Current constraints found in the repository and upstream protocol:

- Android's folder browser is `android/feature/session/.../FolderBrowserFeature.kt` (reducer/state) and `FolderBrowserView` in `DraftProjects.kt`. It keeps `routes` plus `listings: Map<Route, Listing>` (`Loading`, `Loaded(OpenCodeDirectoryListing)`, `Failed`), lazily calls `listDirectory` (`GET /api/fs/list`, no `location`) when a route appears, and delegates a selected directory to the session's draft project. `OpenCodeDirectoryListing` contains only folder paths, not files.
- The Android server client is a `data class` of suspend lambdas in `:server` (`OpenCodeClient.kt`), implemented in `live/LiveFiles.kt`, with one request path through `NetworkRetry`. `OpenCodeClientError` already has `isUnsupported` for routes older servers lack (uploads use this); `NetworkRetry` treats POST/DELETE as `Unsafe` unless a call opts in, so they are retried only when provably never sent.
- In `anomalyco/opencode` dev, `/api/fs` exposes only `read`, `list`, `find`, `write` (experimental) and file `watch`/`unwatch`. `/api/info` already has an optional `capabilities` object (`persistentPty`), and effect-based API errors return tagged JSON bodies (e.g. `FileNotFoundError` HTTP 404, `ConflictError` HTTP 409, `InvalidRequestError` HTTP 400).
- Android rules: reducers own state/navigation/cancellable I/O; composables get immutable values and action lambdas; UI copy lives in string resources; use `OpenCodeIcons`/`OpenCodeSurfaces`/`OpenCodeAlertDialog`/`OpenCodeTextField`; update `android/docs/parity/session.md`; run translation scripts after changing English strings.

## Goals / Non-Goals

**Goals:**
- Native create, rename and delete of folders from Android's Choose Folder… browser, with validation, confirmation, in-flight safety and listing refresh.
- A concrete, small server contract (`mkdir`, `rename`, `delete`) plus a capability flag so old servers stay browse/select-only without errors.
- Testable reducer and wire-client behavior following existing `TestStore` and server fixture patterns.

**Non-Goals:**
- iOS changes (user selected Android only; iOS remains the spec reference but gets no edits here).
- Implementing the server routes in this repository; that is a companion change in `anomalyco/opencode`.
- Managing files, moving folders between parents, editing the currently browsed folder itself, or managing the Project list/Home projects.
- Optimistic UI mutations, offline queuing, or background refresh/SSE subscriptions for folder changes.
- Changing lazy location rules: no prefetch, no non-default location boot for browsing.

## Decisions

### 1. Server contract and capability advertisement

Extend `GET /api/info` with optional `capabilities.fsManagement: boolean` (true only when the routes below exist). Add three folder-only routes alongside the existing fs endpoints, using the same `location[directory]` query convention as `/api/fs/list` (folder browser omits it, so the server's default location resolves absolute paths; `path`/`name` may also be relative to the requested location):

| Route | Query | Behaviour / response |
| --- | --- | --- |
| `POST /api/fs/mkdir` | `path` | Creates one folder; parent must exist; `409 ConflictError` if path already exists; returns location-wrapped `data.path` (resolved absolute path), matching `fs.write`'s `{ path }` result shape. |
| `POST /api/fs/rename` | `path`, `name` | Renames the folder at `path` to sibling `name` (single path segment; no `/`, `\`, `.`, `..`, NUL); `404 FileNotFoundError` when missing; `409 ConflictError` when target exists; returns location-wrapped `data.path`. |
| `DELETE /api/fs/delete` | `path`, `recursive` | Deletes a folder; `recursive` defaults `false` and a non-empty folder without `recursive=true` answers `409 ConflictError`; `404 FileNotFoundError` when missing; `204` on success; filesystem root and location root are refused (`400 InvalidRequestError`). |

Malformed paths/names answer `400 InvalidRequestError`; unavailable execution plane answers `503 ServiceUnavailableError` like other fs routes. The client only sends absolute folder paths obtained from listings and sends `recursive=true` only after the destructive confirmation.

Why this over alternatives:
- Separate capability field in `/api/info` reuses the existing server-info capabilities object and needs no extra route; probing via a mutating call would risk side effects.
- `rename` takes `path` + single-segment `name` instead of arbitrary `from`/`to` because the UI only renames a sibling; it keeps validation and path-confusion risk smaller.
- A recursive delete flag with server-side refusal protects misconfigured clients from accidentally wiping non-empty folders.

### 2. Android server client

Add to `OpenCodeClient` (and `LiveFiles.kt`/`Payloads.kt`):
- `folderManagementSupported(server): Boolean` — `GET /api/info`, reads `capabilities.fsManagement == true`; missing/false/undecodable/error returns `false` (a failed probe must never block browsing).
- `createFolder(server, parentPath, name): String` — `POST /api/fs/mkdir` with query `path = parent + "/" + name` (server resolves); returns resolved path.
- `renameFolder(server, path, name): String` — `POST /api/fs/rename` with `path`, `name`; returns resolved path.
- `deleteFolder(server, path)` — `DELETE /api/fs/delete` with `path`, `recursive=true`.

Add `OpenCodeClientError.folderManagementUnsupported` (copy `isUnsupported = true`) similar to `uploadsUnsupported`. In `LiveFiles`, classify a mutation response as unsupported when status is 404/405 and the body is not a tagged server error JSON object (a bare route miss); tagged `FileNotFoundError` remains an ordinary failure. Other failures keep localized operation-specific copy (`Couldn’t create folder`, `Couldn’t rename folder`, `Couldn’t delete folder`; conflict/validation copy where the server rejects the name). Mutations use default unsafe retry semantics (no auto-retry after an ambiguous send); reads (`/api/info`) use normal retry. `testValue` defaults `folderManagementSupported = { false }`, leaves mutation lambdas `unimplemented(...)` so unstubbed tests fail loudly, and `InfoPayload` gains an optional `capabilities` field with default null so existing fixtures keep decoding.

### 3. Folder browser state machine

Extend `FolderBrowserFeature.State` with:
- `management: Management` = `Unknown` (checking), `Supported`, or `Unsupported`;
- `dialog: FolderDialog?` and `busy: Boolean`.
- `FolderDialog` variants: `Create(parent: String, draft: String, error: String?)`, `Rename(path: String, draft: String, error: String?)`, `Delete(path: String, error: String?)`.

Actions add capability check (`CapabilityCheckRequested`, `ManagementResolved(Boolean)`), dialog open/edit/submit/dismiss, and per-operation result actions. Behaviour:
- **Capability check:** the view requests it once when the browser opens; reducer ignores repeats once `management != Unknown`, calls `folderManagementSupported`, and stores `Supported`/`Unsupported`. Unknown and Unsupported hide management controls while list/select remains fully usable. Navigation between folders preserves the resolved state for this browser presentation. A fresh browser presentation probes again (server may have been upgraded).
- **Name validation:** shared helper trims surrounding whitespace and rejects blank, `.`, `..`, any `/`, `\`, or NUL character. Create/rename submit with an invalid name sets `error` and sends nothing. Rename with a name unchanged after trimming leaves the dialog open without a request.
- **Single-flight mutations:** `busy` guards submit; repeated submits while `busy` are ignored and dialog dismissal/cancel is disabled until completion (default request timeout bounds it). One dialog exists at a time.
- **Effects:** create/rename/delete effects capture the current route's resolved directory and target path, call the client, and emit result actions. On success: clear `busy`, close dialog, invalidate cached listings for the affected path and any descendant paths (for rename, old path subtree; also new path just in case), then refresh the current route through the existing `load` path (sets `.loading`, cancels an in-flight same-route load via the existing route cancellation ID, and re-lists). On failure: clear `busy`, keep the dialog open with a localized error, leave listings untouched. If the error is `isUnsupported`, set `management = Unsupported` and keep the dialog showing unsupported copy so the user gets feedback; after dismissing, management actions are gone.
- Mutation result actions carry the originating route and are ignored for UI updates if the route changed, though cache invalidation for the affected path still applies.

Why: re-reading the directory after success makes the server authoritative (avoids duplicate-name/rename divergence) and reuses existing retry/error UI; keeping the dialog open on errors lets the user correct a name without retyping.

### 4. Folder browser UI

In `FolderBrowserView` (`DraftProjects.kt`), using existing design-system primitives and icons (`FolderBadgePlus`, `Ellipsis`, `Pencil`, `Trash` already exist in `SFSymbol`):
- When `management == Supported` and the current directory is known, show a **New Folder** icon button (`OpenCodeIconButton`, 48 dp target, localized content description) in the title bar trailing area next to **Select**. Keep the existing ancestor title menu and Back/Select behavior unchanged.
- When management is supported, each folder row gets a trailing overflow icon button (separate click target, 48 dp) opening a `DropdownMenu` with **Rename** and **Delete** (Delete in error/red tint with destructive semantics). Content descriptions/click labels identify the folder (e.g. “Manage folder X”). Tapping the row body still opens the folder.
- Dialogs use `OpenCodeAlertDialog`:
  - Create/Rename: title, `OpenCodeTextField` with `AlertTextFields.clearButton`, initial focus/IME Done submits, inline error text; confirm button (`Create`/`Rename`) disabled while blank or busy and shows progress while busy; Cancel disabled while busy.
  - Delete: destructive title (“Delete Folder?”), copy naming the folder and stating that everything inside it is deleted and cannot be undone; Cancel + destructive Delete; inline error on failure.
- Use string resources in `feature/session/src/main/res/values/strings.xml` with `session_folder_*` names, reuse `common_cancel`, `common_delete`, `common_rename`; run `python3 scripts/translate.py all` and `python3 scripts/translations.py all` from `android/`. No new motion beyond Material dialog/menu defaults.

### 5. Verification and documentation

- Add reducer tests (dedicated `FolderBrowserFeatureTests.kt` or extended `NewSessionDraftTests.kt`) covering capability true/false/error/unknown, create valid/invalid/conflict/failure, rename unchanged/invalid/success/failure, delete cancel/confirm/success/failure, duplicate submit while busy, cache invalidation for renamed/deleted descendants, and refresh after success; keep existing lazy-browsing tests passing with capability check separate from `FolderAppeared`.
- Add `:server` wire/decoding tests for `/api/info` capability presence/absence, each mutation's method/path/query, bare 404/405 vs tagged `FileNotFoundError` classification, and decoded `{location, data:{path}}`.
- Update `android/docs/parity/session.md` rows for `FolderBrowserFeature.kt` and `DraftProjects.kt` noting Android-only folder management and the server capability gate. No iOS docs change.
- Run targeted Gradle tests (`:server:test`, `:feature:session:test`) and `scripts/check.sh`; verify dialogs and sheet on a tablet landscape size (1280×800 dp) per Android rules.

### 6. Companion server change (out of repo)

In `anomalyco/opencode`, add a small protocol/schema/server/core change implementing the routes and capability flag in the same style as `fs.list`/`fs.write`, with conflict/missing/root-refusal validation and tests. The Android change can merge before it because the capability gate keeps management hidden on current servers.

## Risks / Trade-offs

- **Client/server skew before the companion server change ships** → capability flag defaults false and client mutation 404/405 fallback hides controls; Android UI stays browse/select-only, so no user-visible breakage.
- **Recursive deletion data loss** → explicit destructive confirmation naming the folder and warning contents are deleted; `recursive=true` required by contract and server refuses non-empty folders without it and refuses roots; no optimistic row removal.
- **Ambiguous mutation outcome on dropped connection** → mutations use unsafe retry (no automatic duplicate action); dialog shows failure and user can retry/cancel, and the next successful refresh shows the server state.
- **Stale cached listings after rename/delete** → invalidate affected path subtree before refreshing the current route; route-tagged results prevent late responses applying to another folder.
- **Extra `/api/info` read per browser open** → one small global read, not location-scoped; failure degrades silently to unsupported.
- **Two UI clients/versions and localization drift** → copy in string resources with translation scripts; parity doc updated with the Android-only divergence.

## Migration Plan

1. Merge the Android client + capability-gated UI (management hidden on all current servers).
2. Ship the companion server change in `anomalyco/opencode`; `/api/info` starts reporting `capabilities.fsManagement: true`, enabling the controls without an app update.
3. Rollback: turning off/removing the server flag or reverting the server change hides controls again; reverting the Android change removes UI only, with no persisted state or data migration. Existing folders are untouched by the feature except explicit user mutations.
