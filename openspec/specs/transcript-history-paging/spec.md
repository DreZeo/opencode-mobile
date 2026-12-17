# transcript-history-paging Specification

## Purpose

Specifies how Android opens, prefetches, recovers and renders older transcript history in long sessions without stalling at the oldest edge or degrading as history grows.

## Requirements

### Requirement: Newest-first initial transcript
The transcript SHALL open with the newest messages and lazy-load older history. Opening a long session MUST NOT fetch the entire conversation before showing the newest content, while allowing the reader to scroll toward older history as pages load.

#### Scenario: Opening a long session
- **WHEN** the reader opens a session with many messages
- **THEN** the newest messages render first and the request loads only the initial newest window, not the full history

### Requirement: Prefetch older history before the edge
As the reader scrolls toward the oldest loaded edge, rows already in memory SHALL be revealed immediately and the next older page MUST be requested before the reader reaches the edge, using viewport distance with a row-distance fallback targeting about one screen ahead. At most one history request may be in flight and each page requests about 40 messages.

#### Scenario: Requesting ahead of the oldest row
- **WHEN** the reader scrolls to within roughly one screen of the oldest loaded edge and an older cursor exists
- **THEN** the next older page request starts before the reader hits the oldest row

#### Scenario: Local rows reveal immediately
- **WHEN** older rows are already loaded locally but outside the rendered window
- **THEN** scrolling reveals them immediately while any next-page network request runs in parallel

#### Scenario: One request at a time
- **WHEN** scroll updates trigger the prefetch threshold repeatedly while a history page is loading
- **THEN** only one history page request is sent until it completes or fails

#### Scenario: Page size
- **WHEN** the client requests an older history page
- **THEN** the request asks for about 40 messages and continues from the server cursor

### Requirement: Older pages preserve order and anchor
An older page MUST prepend rows in chronological order, deduplicate messages already loaded, preserve the row the reader is looking at, and advance or exhaust the cursor without requesting beyond the start of history.

#### Scenario: Older page prepended
- **WHEN** an older page with new messages arrives while the reader is browsing
- **THEN** the messages are inserted above the previous oldest row in chronological order and the visible reading anchor does not jump

#### Scenario: Duplicate overlap
- **WHEN** an older page contains rows already present in the transcript
- **THEN** existing rows are not duplicated and the cursor advances to the next older page

#### Scenario: History exhausted
- **WHEN** the server reports no older cursor
- **THEN** the oldest loaded content is the start of history and no further history requests are sent

### Requirement: Visible loading and failure status
While an older page is loading or after it fails, the oldest edge SHALL show a status row. HTTP errors, timeouts, disconnects and unreachable failures MUST show a Couldn’t load earlier messages message with a Retry action, and the status row MUST be visible when the reader is already at the oldest edge without requiring another scroll.

#### Scenario: Slow page shows loading
- **WHEN** an older page request remains in flight past the loading delay
- **THEN** a loading indicator is shown at the oldest edge

#### Scenario: Timeout shows retry
- **WHEN** an older page request times out or the connection drops
- **THEN** the oldest edge shows Couldn’t load earlier messages with a Retry action instead of silently returning to normal

#### Scenario: HTTP failure shows retry
- **WHEN** the server rejects an older page request with an HTTP error
- **THEN** the oldest edge shows Couldn’t load earlier messages with a Retry action

#### Scenario: Status stays visible at the edge
- **WHEN** the reader is already at the oldest edge and a loading or failure status row appears
- **THEN** the status row is brought on screen without requiring an extra upward gesture

### Requirement: Retry and reconnect recovery
Activating Retry SHALL immediately request the failed older cursor and clear the previous error, duplicate activations while loading MUST be ignored, transport failures MUST become retryable again on reconnect, and a successful page MUST clear the error state.

#### Scenario: Manual retry
- **WHEN** the reader activates Retry after a failed page
- **THEN** the same cursor is requested again, the error is replaced by loading, and a successful response shows older rows

#### Scenario: Reconnect retries transport failure
- **WHEN** an older page failed because the server was unreachable and the connection later returns
- **THEN** the failed page is requested again automatically without requiring a manual Retry

#### Scenario: Repeated Retry while loading
- **WHEN** the reader activates Retry more than once while a retry is in flight
- **THEN** only one request is sent

### Requirement: Interactive history requests fail fast
An interactive older-history request MUST become visibly retryable within one request timeout and MUST NOT perform a long hidden chain of automatic retries. Automatic retry is limited to reconnecting or an explicit reader Retry.

#### Scenario: Stalled server
- **WHEN** an older page request stalls until its request timeout
- **THEN** it fails once with a visible Retry state and sends no further automatic attempts until Retry is pressed or the connection returns

### Requirement: Scroll hold never blocks paging
Automatic positioning to the New messages divider MAY suppress earlier-history requests only while that positioning is active. Positioning completion, cancellation or failure, and every scroll path including touch drag, accessibility scroll, scroll-to-top and Jump to Latest, MUST release the suppression.

#### Scenario: Divider landing finishes
- **WHEN** automatic positioning to the New messages divider completes and the reader later scrolls to the oldest edge
- **THEN** earlier-history prefetching is not blocked by a leftover hold

#### Scenario: Accessibility scroll releases hold
- **WHEN** the reader scrolls with an accessibility action or scroll-to-top while a divider landing hold is set
- **THEN** the hold is cleared and earlier history can load

#### Scenario: Divider positioning fails or is cancelled
- **WHEN** automatic positioning to the New messages divider fails or is cancelled
- **THEN** the hold is cleared so history requests can proceed

### Requirement: Bounded long-session rendering cost
For long sessions, the rendered transcript window and snapshot structures SHALL stay bounded around the viewport regardless of how many history pages were loaded. Prepending an older page MUST update only that page's entries, timestamps and row mappings while reusing unchanged structures, keeping main-thread work proportional to the new page rather than total loaded history.

#### Scenario: Paging through a very long conversation
- **WHEN** the reader pages upward repeatedly through a session with thousands of messages
- **THEN** the rendered window stays bounded, each page prepend reuses unchanged rows and projections, and scrolling does not freeze

#### Scenario: New messages stay outside the browsing window
- **WHEN** new messages arrive while the reader is far back in history
- **THEN** the rendered window remains bounded around the reader and does not rebuild the entire loaded history

### Requirement: Session-scoped paging and preserved interactions
History requests and holds MUST be scoped to the current session. Switching sessions or leaving the transcript MUST cancel stale requests and ignore their late responses, and paging MUST preserve streaming follow, Jump to Latest, text selection, Revert, Session Media Load Earlier, Turn Diffs and transcript reading settings.

#### Scenario: Session changes during a request
- **WHEN** an older page is in flight and the reader switches to another session
- **THEN** the request is cancelled and a late response for the previous session does not modify the new session

#### Scenario: Browsing while a reply streams
- **WHEN** the reader is viewing older history while the active turn streams new content
- **THEN** the visible reading anchor stays fixed and paging continues to work

#### Scenario: Session Media Load Earlier
- **WHEN** the reader opens Session Media and requests earlier messages after paging
- **THEN** Load Earlier continues to fetch older pages and report exhausted or failed states as before

#### Scenario: Transcript reading settings
- **WHEN** transcript width, code wrapping or Turn Diffs settings are enabled while paging history
- **THEN** loaded pages render with those settings and paging behavior is unchanged
