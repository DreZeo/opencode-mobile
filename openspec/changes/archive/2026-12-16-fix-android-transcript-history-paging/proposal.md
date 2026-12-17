# Proposal

## Why

Long Android sessions can take a noticeable wait when scrolling upward and can appear to stop scrolling entirely. The transcript loads only the newest messages first, requests older pages only when the reader is already within three rows of the oldest loaded row, hides transport failures with no visible Retry state, and rebuilds an ever-growing rendered transcript/projection on each page. This makes older history feel slow or unreachable and degrades as the conversation grows.

## What Changes

- **Prefetch older history before the edge**: separate revealing already-loaded rows from requesting the next older cursor page; start the request based on viewport/row distance from the oldest loaded edge (roughly one to two screens ahead) rather than only within three rows. Reveal locally loaded rows immediately, keep at most one history request in flight, and request about 40 messages per page instead of 80.
- **Make loading and failure states reliable**: show accepted loading/error feedback at the oldest edge, and auto-reveal the status row when the reader is already at that edge. Treat both HTTP errors and transport failures (timeout, disconnect, unreachable) as visible, retryable “Couldn’t load earlier messages” states with a Retry action, while keeping automatic retry on reconnect; interactive history requests fail fast instead of silently retrying for a long window.
- **Fix scroll-hold edge cases**: tie the `holdsEarlierHistory` suppression to the lifetime of the new-message landing action and clear it for every scroll path (touch drag, accessibility scroll, `scrollToTop`, Jump to Latest, session change, failure/cancellation).
- **Keep long-session cost bounded**: maintain a bounded active rendered window around the viewport, incrementally prepend only the newly loaded page into entries/snapshots/timestamps, reuse unchanged row structures, and remove full-history loops from composition. Main-thread work per older page should scale with the new page rather than total loaded history.
- Preserve existing behavior for initial fast open, streaming replies, New messages divider, Jump to Latest, text selection, Revert, Session Media Load Earlier, Turn Diffs and transcript reading settings. No upstream server protocol change is required.

## Capabilities

### New Capabilities

- `transcript-history-paging`: Android transcript earlier-history prefetch, failure recovery, scroll integration and bounded-cost paging behavior for long sessions.

### Modified Capabilities

- None.

## Impact

- Android `:feature:session`: history reducer/state, page fetching policy, transcript projection/cache, existing paging/window tests.
- Android `:feature:transcript`: list paging trigger, scroller hold state, history status row, snapshot builder/row projection, render-work tests.
- Android `:server`: history page request size/retry/timeout behavior and request tests.
- `android/docs/parity/session.md`, `transcript.md`, `server.md`; no `ios/` or `.github/` changes.
