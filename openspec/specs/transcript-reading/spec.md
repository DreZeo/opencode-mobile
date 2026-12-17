# transcript-reading Specification

## Purpose

Lets Android users tune how session transcripts read — wrapping long code, choosing a readable column width, and reviewing the files each completed turn changed — without leaving the chat.

## Requirements

### Requirement: Wrap Code Blocks preference
Settings → Sessions → Transcript SHALL include a `Wrap Code Blocks` toggle, default off and persisted across launches. When off, fenced code blocks keep horizontal scrolling; when on, fenced code blocks wrap long lines within the transcript column without horizontal scrolling, applying to already-open transcripts.

#### Scenario: Default wrapping off
- **WHEN** the user opens a transcript with a long fenced code block and has not changed the setting
- **THEN** the code block scrolls horizontally and is not wrapped

#### Scenario: Enabling wrapping
- **WHEN** the user turns on Wrap Code Blocks
- **THEN** long lines in fenced code blocks wrap inside the transcript column without horizontal scrolling

#### Scenario: Wrapping persists
- **WHEN** the user changes Wrap Code Blocks and relaunches the app
- **THEN** the saved choice is restored and applied to transcripts

### Requirement: Transcript Width preference
Settings → Sessions → Transcript SHALL include a `Transcript Width` choice with options `Focused`, `Comfortable` (default) and `Wide`, persisted across launches. It MUST control the maximum width of the centred transcript column: Focused is narrower than the current 720 dp Comfortable cap, and Wide uses the available width inside the content gutters. Phones narrower than the chosen column are unaffected.

#### Scenario: Default width
- **WHEN** the user has not changed Transcript Width
- **THEN** Comfortable applies and the transcript column is capped at 720 dp and centred on wider windows

#### Scenario: Narrower and wider columns
- **WHEN** the user selects Focused or Wide on a tablet in landscape
- **THEN** the transcript column becomes narrower than 720 dp or fills the available width inside the gutters respectively

#### Scenario: Width persists
- **WHEN** the user changes Transcript Width and relaunches the app
- **THEN** the saved choice is restored and applied

### Requirement: Show Turn Diffs preference
Settings → Sessions → Transcript SHALL include a `Show Turn Diffs` toggle, default off and persisted across launches. When off, the app MUST NOT request or render turn diff cards. When on, completed turns that changed files MUST show a turn diff card after the turn; turns that changed no files show nothing.

#### Scenario: Default off
- **WHEN** the user has not enabled Show Turn Diffs
- **THEN** no turn diff requests are made and no turn diff cards are shown

#### Scenario: Turning turn diffs on
- **WHEN** the user enables Show Turn Diffs
- **THEN** completed turns with changed files show a turn diff card and completed turns without changes show none

#### Scenario: Turn diffs preference persists
- **WHEN** the user changes Show Turn Diffs and relaunches the app
- **THEN** the saved choice is restored

### Requirement: Completed turn diff display
With Show Turn Diffs on, a completed turn with file changes SHALL request `GET /api/session/{sessionID}/diff` with `from` equal to the turn's first user-message ID, lazily only when the turn's card is needed. The card MUST show `N Changed files` and total additions/deletions, with per-file rows showing status, path and additions/deletions. Tapping a file MUST expand its unified diff inline using the existing diff renderer; tapping again collapses it.

#### Scenario: Diff card for a completed turn
- **WHEN** a completed turn changed three files and Show Turn Diffs is on
- **THEN** a card after that turn shows 3 Changed files, totals for additions and deletions, and one row per file with its status, path and counts

#### Scenario: Expanding a file diff
- **WHEN** the user taps a file row in the turn diff card
- **THEN** the file's unified diff expands inline and tapping the row again collapses it

#### Scenario: Empty diff
- **WHEN** the diff response for a completed turn is empty
- **THEN** no card is shown for that turn

### Requirement: Turn grouping and lazy loading
The app SHALL use the first user-message ID of each completed turn as the diff `from` value, so steered prompts within the same turn belong to the same card. Active or running turns MUST NOT show a turn diff card until they settle. Requests MUST be lazy (only for completed turns whose cards are needed) and MUST NOT block transcript rendering.

#### Scenario: Steered prompts share a turn card
- **WHEN** a turn contains an initial prompt and a steered prompt sent while the run was busy
- **THEN** the turn produces one diff card using the turn's first user-message ID as `from`

#### Scenario: Running turn waits to settle
- **WHEN** a turn is still running
- **THEN** no turn diff card is shown for it until the turn completes

#### Scenario: Legacy or snapshot-less turn
- **WHEN** the server returns no snapshot/diff for an older turn
- **THEN** no card is shown for that turn and the transcript remains unchanged

### Requirement: Turn diff list limits, caching and retry
A turn diff card SHALL show at most five file rows initially and provide Show all / Show less to expand or collapse the rest. Fetched diffs MUST be cached per `(sessionID, from)` with bounded memory so ordinary recomposition does not refetch; a failed request MUST show `Diff unavailable` with Retry, and Retry MUST fetch again.

#### Scenario: More than five changed files
- **WHEN** a turn changed more than five files
- **THEN** the card shows five rows with Show all, and Show all reveals the remaining rows while Show less collapses them again

#### Scenario: Cached diff avoids refetch
- **WHEN** a turn diff card has loaded and the transcript recomposes or scrolls
- **THEN** the cached diff is reused without another request

#### Scenario: Diff request failure and Retry
- **WHEN** the diff request fails with a server or network error
- **THEN** that card shows Diff unavailable and Retry, and tapping Retry requests the diff again

### Requirement: Turn diff compatibility fallback
If the session diff route returns a bare HTTP 404 or 405 (missing route on an older server), the app SHALL treat turn diffs as unsupported for that server or session, stop showing turn diff cards and stop repeating requests without affecting transcript content. Tagged errors such as missing location, missing message or an invalid turn range MUST show `Diff unavailable` with Retry only for the affected turn.

#### Scenario: Older server without the diff route
- **WHEN** the diff request returns a bare 404 or 405
- **THEN** turn diffs are treated as unsupported and the transcript keeps rendering normally without repeated diff requests

#### Scenario: Tagged per-turn error
- **WHEN** the diff request returns a tagged server error for one turn
- **THEN** only that turn's card shows Diff unavailable with Retry and other turns still load normally

### Requirement: Transcript reading controls are accessible
The Wrap Code Blocks toggle, Transcript Width menu and Show Turn Diffs toggle SHALL have at least 48 dp touch targets and accessibility labels and states describing their current values. Turn diff cards and file rows MUST be reachable and expandable with accessibility services, with the header announcing file count and total additions/deletions.

#### Scenario: Screen reader reads reading controls
- **WHEN** a screen reader focuses Wrap Code Blocks, Transcript Width or Show Turn Diffs
- **THEN** it announces the label and current on/off or selected width value

#### Scenario: Screen reader expands a diff file
- **WHEN** a screen reader activates a file row in a turn diff card
- **THEN** the file's diff expands or collapses and the announced expanded state updates
