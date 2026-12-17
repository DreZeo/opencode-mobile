# Proposal

## Why

Android's Project sheet can browse and choose existing folders on the connected computer, but it cannot create a folder or rename/delete one. Today the only way to make a folder for a new project is to ask an agent (or use another client) to create it first.

The OpenCode server's `/api/fs` API currently exposes only read, list, find, write and watch; it has no directory mutation routes. Folder management therefore needs a small companion server contract plus capability detection so the Android app keeps working with older servers.

## What Changes

- Add native folder management to Android's **Choose Folder…** browser (`FolderBrowserFeature` / `FolderBrowserView`):
  - create a folder in the folder currently being browsed;
  - rename a folder listed in the current folder;
  - delete a folder listed in the current folder, after a destructive confirmation that states its contents are deleted too;
  - refresh the current listing after each successful mutation, keep the dialog open on validation/name errors, and surface localized failure copy;
  - expose the actions through accessible controls and hide/disable them when the server does not support folder management.
- Add Android server client support for the folder mutation routes and capability discovery through `GET /api/info` (`capabilities.fsManagement`), falling back to "unsupported" when the flag is absent/false or a mutation answers a bare 404/405.
- Define the companion OpenCode server contract used by the client: `POST /api/fs/mkdir`, `POST /api/fs/rename`, `DELETE /api/fs/delete`, plus the `/api/info` capability flag. The server implementation is a companion change in `anomalyco/opencode`, not in this repository; this repository consumes the contract.
- Update Android tests, string resources/translations and the session parity doc. iOS is unchanged.

## Capabilities

### New Capabilities
- `folder-management`: Creating, renaming and deleting folders from the Android folder browser, including validation, confirmation, refresh/error behavior, server capability gating, and the server API contract the client relies on.

### Modified Capabilities
- None.

## Impact

- Android `:feature:session`: `FolderBrowserFeature.kt`, `DraftProjects.kt` (`FolderBrowserView`), new string resources in `feature/session/src/main/res/values/strings.xml` (plus generated translations), unit tests in `NewSessionDraftTests.kt` or a dedicated `FolderBrowserFeatureTests.kt`, and `android/docs/parity/session.md`.
- Android `:server`: `OpenCodeClient.kt`, `OpenCodeClientError.kt` if a shared unsupported error is added, `live/LiveFiles.kt`, `live/Payloads.kt` / models, and server wire/decoding tests.
- External dependency: the OpenCode server (`anomalyco/opencode`) must implement the `fs.mkdir`, `fs.rename`, `fs.delete` routes and advertise `capabilities.fsManagement` in `/api/info`. Until then the Android UI stays browse/select-only against existing servers.
- No dependency, Gradle module or iOS changes.
