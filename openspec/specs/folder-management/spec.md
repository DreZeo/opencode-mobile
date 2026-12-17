# folder-management Specification

## Purpose

Lets Android users create, rename and delete folders on their connected computer from the Project sheet's Choose Folder… browser, without asking an agent, while remaining safe on servers that do not support folder mutations.

## Requirements

### Requirement: Browsing and selection remain available without management
The Android folder browser SHALL continue to list one folder per opened folder through `GET /api/fs/list` on the server's default location, allow selecting a loaded folder, and never prefetch or boot other locations, regardless of whether the server supports folder management.

#### Scenario: Browsing on a server without folder management
- **WHEN** the user opens Choose Folder… and navigates into a folder on a server that does not support folder management
- **THEN** the folder lists and Select behaves exactly as before, and no create, rename or delete action is offered

#### Scenario: Browsing still loads lazily
- **WHEN** the user opens Choose Folder… and then opens one child folder
- **THEN** only that folder and the previously opened folder have been listed, with no reads for unopened folders

### Requirement: Server capability detection
The Android app SHALL treat folder management as supported only when `GET /api/info` reports `capabilities.fsManagement` as `true`. When the field is absent or `false`, management actions MUST be hidden or disabled while browsing remains available. A mutation that answers a bare HTTP 404 or 405 MUST also mark folder management unsupported for that browser and hide or disable management actions.

#### Scenario: Capability advertised
- **WHEN** `GET /api/info` returns `capabilities.fsManagement: true`
- **THEN** the folder browser offers New Folder and per-folder Rename and Delete actions

#### Scenario: Capability absent on an older server
- **WHEN** `GET /api/info` succeeds but has no `capabilities.fsManagement` field, or it is `false`
- **THEN** the folder browser offers no New Folder, Rename or Delete actions and still lists and selects folders

#### Scenario: Capability probe cannot be read
- **WHEN** `GET /api/info` fails or cannot be decoded
- **THEN** the folder browser treats folder management as unsupported, keeps browsing and selecting available, and does not block the browser with an error

#### Scenario: Mutation route missing despite advertisement
- **WHEN** a folder management request returns a bare HTTP 404 or 405 rather than a tagged server error
- **THEN** the browser marks folder management unsupported and stops offering management actions for that server

### Requirement: Create a folder in the current directory
When folder management is supported, users SHALL be able to start a New Folder action in the currently browsed folder. Submitting a valid name MUST send `POST /api/fs/mkdir` with that parent folder and requested name. On success the dialog MUST close, the current folder MUST be listed again, and the created folder MUST appear in the refreshed listing. Invalid names MUST be rejected before sending, and failures MUST keep the dialog open with a message while leaving the listing unchanged.

#### Scenario: Creating a folder
- **WHEN** the user enters a valid name in New Folder and confirms
- **THEN** the app sends `POST /api/fs/mkdir` for a child of the current folder and, on success, closes the dialog, lists the current folder again, and shows the new folder in the list

#### Scenario: Blank or invalid name
- **WHEN** the user submits a name that is empty after trimming, is `.` or `..`, contains a path separator, or contains a NUL character
- **THEN** the app shows a validation message, sends no request, and keeps the dialog open

#### Scenario: Create fails
- **WHEN** the server rejects the create request, such as because a folder with that name already exists or the server cannot write there
- **THEN** the dialog stays open, shows the failure message, and the current listing is not changed

### Requirement: Rename a folder listed in the current directory
When folder management is supported, users SHALL be able to rename a folder listed in the currently browsed folder. Submitting a valid new name MUST send `POST /api/fs/rename` with the folder path and new name. On success the dialog MUST close, the current folder MUST be listed again, and the folder MUST appear under its new name. Invalid names MUST be rejected before sending, and failures MUST keep the dialog open with a message while leaving the listing unchanged.

#### Scenario: Renaming a folder
- **WHEN** the user chooses Rename for a listed folder, enters a valid different name, and confirms
- **THEN** the app sends `POST /api/fs/rename` for that folder and, on success, closes the dialog, lists the current folder again, and shows the folder under its new name

#### Scenario: Unchanged or invalid rename
- **WHEN** the submitted name is unchanged after trimming, blank, `.` or `..`, contains a path separator, or contains a NUL character
- **THEN** the app sends no request and keeps the dialog open, showing a validation message when the name is invalid

#### Scenario: Rename fails
- **WHEN** the server rejects the rename request, such as because the folder disappeared or the target name already exists
- **THEN** the dialog stays open, shows the failure message, and the current listing is not changed

### Requirement: Delete a folder with confirmation
When folder management is supported, users SHALL be able to delete a folder listed in the current folder. Choosing Delete MUST show a destructive confirmation naming the folder and warning that its contents are deleted too; no request is sent before confirmation, and cancelling sends nothing and leaves the listing unchanged.

#### Scenario: Delete prompt warns about contents
- **WHEN** the user chooses Delete for a listed folder
- **THEN** a destructive confirmation names that folder and states that its contents are deleted too, and no request is sent yet

#### Scenario: Cancelling deletion
- **WHEN** the user chooses Delete for a listed folder and cancels the prompt
- **THEN** no request is sent and the listing is unchanged

### Requirement: Confirmed deletion outcome
Confirming deletion MUST send `DELETE /api/fs/delete` for that folder with `recursive=true`. On success the confirmation MUST close, the current folder MUST be listed again, and the deleted folder MUST be absent. On failure the app MUST show an error and leave the current listing unchanged.

#### Scenario: Confirming deletion
- **WHEN** the user chooses Delete for a listed folder and confirms the destructive prompt
- **THEN** the app sends `DELETE /api/fs/delete` for that folder with `recursive=true`, closes the prompt, lists the current folder again, and shows the folder removed

#### Scenario: Delete fails
- **WHEN** the server rejects the delete request, such as because the folder disappeared or the server cannot remove it
- **THEN** the app shows an error, clears the busy state, and leaves the current listing unchanged

### Requirement: One mutation at a time and stale cache cleanup
The folder browser SHALL allow only one folder mutation at a time: while a create, rename or delete request is in flight, the dialog's confirm action MUST be disabled or show progress and repeated submissions MUST be ignored. After a successful rename or delete, cached listings for the affected folder and any descendant paths MUST be invalidated so reopening them reads fresh data.

#### Scenario: Repeated submission while busy
- **WHEN** the user confirms a folder mutation and taps confirm again before the request finishes
- **THEN** only one request is sent

#### Scenario: Renamed or deleted folder has cached descendants
- **WHEN** a rename or delete succeeds for a folder whose path or descendants were previously listed
- **THEN** those cached listings are discarded and reopening any path under the old name lists it from the server

### Requirement: Accessible management controls
The folder browser SHALL expose New Folder, Rename and Delete through controls reachable by touch and accessibility services, with labels that identify the action and, for per-folder actions, the affected folder. Destructive styling and the confirmation dialog MUST be used for Delete. The folder row's existing tap-to-open behavior MUST remain separate from its management controls.

#### Scenario: Screen reader identifies actions
- **WHEN** a screen reader focuses New Folder or a folder row's management controls
- **THEN** each control announces its action and the per-folder controls identify their folder

#### Scenario: Row still opens the folder
- **WHEN** the user taps a folder row outside its management control
- **THEN** the browser opens that folder as before

### Requirement: Server folder create contract
The companion OpenCode server SHALL provide `POST /api/fs/mkdir` with query `path` (absolute or relative to the requested location). It MUST create one folder whose parent exists, answer `409` if the folder already exists, answer `400` for an invalid path, and return the resolved absolute path in location-wrapped `data.path`.

#### Scenario: Create folder contract
- **WHEN** the server receives `POST /api/fs/mkdir?path=/work/new-project` on its default location
- **THEN** it creates `/work/new-project` when its parent exists and returns the resolved absolute path in `data.path`

#### Scenario: Create existing folder contract
- **WHEN** the server receives `POST /api/fs/mkdir` for a path that already exists
- **THEN** it answers `409` and leaves the existing path unchanged

### Requirement: Server folder rename contract
The companion OpenCode server SHALL provide `POST /api/fs/rename` with query `path` and single-segment `name`. It MUST rename the folder within its parent, answer `404` when the source is missing, answer `409` when the target exists, answer `400` for an invalid name, and return the resolved absolute path in location-wrapped `data.path`.

#### Scenario: Rename folder contract
- **WHEN** the server receives `POST /api/fs/rename?path=/work/old&name=new`
- **THEN** it renames `/work/old` to `/work/new` and returns `/work/new` in `data.path`

#### Scenario: Rename missing or conflicting folder contract
- **WHEN** the server receives `POST /api/fs/rename` for a missing folder or a target name that already exists
- **THEN** it answers `404` for the missing folder or `409` for the existing target, without renaming anything

### Requirement: Server folder delete contract
The companion OpenCode server SHALL provide `DELETE /api/fs/delete` with query `path` and `recursive` (default `false`). It MUST answer `204` on success, `404` when missing, and `409` when a non-empty folder is deleted without `recursive=true`; the filesystem root and requested location root MUST be refused.

#### Scenario: Delete folder contract
- **WHEN** the server receives `DELETE /api/fs/delete?path=/work/old&recursive=true`
- **THEN** it removes the folder and its contents and answers `204`

#### Scenario: Refuse unsafe delete contract
- **WHEN** the server receives `DELETE /api/fs/delete` for a non-empty folder without `recursive=true`, or for the filesystem or location root
- **THEN** it answers `409` for the non-recursive folder or refuses the root path without deleting anything

### Requirement: Folder management capability advertisement
The companion OpenCode server's `GET /api/info` response SHALL include an optional boolean `capabilities.fsManagement` that is `true` only when the folder mutation routes are available, and clients MUST continue to decode older responses that omit it.

#### Scenario: New server advertises folder management
- **WHEN** a client reads `GET /api/info` from a server with the folder mutation routes
- **THEN** the response contains `capabilities.fsManagement: true`

#### Scenario: Older server info remains decodable
- **WHEN** a client reads `GET /api/info` from a server that omits `capabilities` or `capabilities.fsManagement`
- **THEN** decoding succeeds and folder management is treated as unsupported
