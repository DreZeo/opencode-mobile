# Design

## Context

See `proposal.md` for motivation and `specs/transcript-history-paging/spec.md` for the behavior contract.

Current Android transcript paging spans three modules:

- `:server` `LiveTranscript.requestHistoryPage` calls `GET /api/session/{id}/message` with `limit=80` (or `order=desc` for the first cursor), a 20 s timeout and the default request retry policy (`RetryPolicy.request`: up to 5 attempts over a 30 s window). It decodes on `Dispatchers.Default`.
- `:feature:session` `SessionFeatureHistory`/`SessionFeatureStateTranscript` keeps `items`, `visibleLimit` (initially 20 rows), `browsingWindowStartID`, cursor phases (`UnknownEdge`, `SeekingOverlap`, `Paging`, `Loading`, `Exhausted`) and `earlierHistoryError`. Opening fetches 30 messages (12 for the first frame). `ShowEarlierTapped` adds 40 to `visibleLimit` and requests the next cursor page only once all loaded items fit the window. Transport failures set `earlierHistoryRetriesOnReconnect` without setting `earlierHistoryError`. The Store reducer runs on `Dispatchers.Main.immediate`; `SessionTranscriptView.ProjectionCache` builds entries, timestamps and `TranscriptConfiguration` for the rendered window, and `TranscriptListSnapshotBuilder` builds the row snapshot.
- `:feature:transcript` `TranscriptList` triggers `ShowEarlierTapped` when the last visible index is within 3 rows of the list end, shows a delayed (400 ms) spinner or error/Retry row as `TranscriptItemID.History`, and `TranscriptListScroller` sets `holdsEarlierHistory = true` in `showRowTop` (only cleared on touch `onPreScroll`/borrowed drag). `visibleItems` grows from the browsing start to the newest row while browsing; it only shrinks to the settled tail after returning to the end for 2 seconds.

`PerfTimeline` and `LabMarks` already mark history request, response, bytes and decode times, plus snapshot/older-page events.

## Goals / Non-Goals

**Goals:**

- Start fetching the next older page before the oldest edge is reached, reveal local rows immediately, and keep only one request in flight.
- Make every failure retryable and visible, fail fast for interactive paging, and remove silent scroll dead ends.
- Bound rendered/projection work around the viewport and make prepends incremental so per-page cost is proportional to the new page.
- Preserve all existing transcript interactions and use the existing V2 cursor protocol.

**Non-Goals:**

- No upstream server changes or new endpoints; only client-side query/limit/retry behavior.
- No redesign of Markdown parsing, syntax highlighting, media pipelines, transcript reading settings or Turn Diffs.
- No change to iOS or shared server wire formats; no persistence/schema migration.

## Decisions

### 1. Decouple revealing the local window from requesting the next cursor page

Keep the cursor chain authoritative and add separate state transitions/actions in the reducer (for example `EarlierHistoryNeeded`/prefetch vs explicit `RetryEarlierHistoryTapped`, or by splitting expansion from request inside the existing history reducer path). The list's near-edge trigger becomes a prefetch request:

- **Trigger by distance, not just 3 rows:** compute the remaining scroll distance from the viewport to the oldest rendered edge using `LazyListState.layoutInfo` (DP/pixel distance, with a row-count fallback such as last visible within ~12 rows, and handling a single tall row filling the viewport). Trigger when roughly **1–1.5 viewport heights** remain, or when fewer than ~one page of local rows remain hidden.
- **Immediate local reveal:** when the trigger fires, increase the rendered window immediately to include more already-loaded rows (e.g. +40 rows) so scrolling never waits for local data.
- **Prefetch condition:** request the next cursor page when there is no error and no request in flight and either the rendered window is close to the loaded edge or the local hidden-row buffer drops below ~40 rows. This starts the request before the user hits the bottom of loaded content.
- **Page size 40:** change `HISTORY_PAGE_LIMIT` to 40 messages. Smaller responses reduce time-to-first-page, decode/parse cost and memory spikes; prefetch hides the additional round trips. Keep the server cursor unchanged and accept pages that overlap the boundary.
- **One request in flight:** keep the existing `isLoadingEarlier` guard and `CancelID.EarlierHistory` cancellation; ignore repeated triggers while loading, on error, or when exhausted.
- **Why not prefetch immediately on open:** avoids extra data/wakeups for sessions the reader never scrolls up in; first-frame open stays fast. Once the reader starts approaching older content, prefetch is foreground user-driven.
- **Why not a larger page:** 80-message pages make the first old page slower and heavier; the prefetch threshold hides the extra request count of 40-message pages.

### 2. Make transport failures explicit and interactive history fail fast

- **Error model:** in `EarlierHistoryResponse`, any failed page (HTTP status or transport exception) sets `earlierHistoryError = localized(R.string.session_load_earlier_failed)` while preserving the current cursor phase (`SeekingOverlap` or `Paging`) and `earlierHistoryInsertionID`. For `statusCode == null` also set `earlierHistoryRetriesOnReconnect = true`. `isLoadingEarlier` becomes false. This replaces the current silent transport failure branch.
- **Retry path:** when an error is present, automatic near-edge triggers stop. A new explicit Retry action (mapped from the status row's Retry button) clears `earlierHistoryError`, starts `Loading` on the same cursor, and sends one request; duplicate taps are ignored by `isLoadingEarlier`. Reconnect (`RequestsConnectionChanged` recovery) similarly clears the error and retries once when the transport failure flag is set. Success clears the error and advances the cursor as today.
- **Fail fast:** call `requestHistoryPage` with a single-attempt retry policy (`RetryPolicy.once`) and a bounded request timeout (e.g. 15 s, replacing the 20 s default request path for this interactive page) so a stalled response becomes a visible Retry state instead of a hidden multi-attempt wait. Manual Retry and reconnect provide resilience. Keep decode on `Dispatchers.Default`.
- **Status visibility:** `TranscriptHistoryStatusView` remains the oldest-edge status row (delayed spinner to avoid flicker, error text + Retry button). When the reader is already at/near the oldest edge and a loading/error row appears, `TranscriptList` ensures that row is brought on screen (e.g. request/scroll to the oldest status row) without requiring another gesture. Do not animate the list for this status reveal when Reduce Motion is active.
- **Why visible transport errors over the old quiet behavior:** silently waiting for reconnect leaves the reader at a non-scrollable edge with no explanation. Showing Retry immediately and still auto-retrying on reconnect covers both quick recovery and user control.

### 3. Fix the New messages divider hold lifecycle

Replace the manually managed `holdsEarlierHistory` boolean with a hold tied to the active `showRowTop` landing job (or set/clear it in a `try/finally` around the job). It is active only while positioning to the New messages divider is in flight; completion, failure or cancellation clears it. Any scroll path that interrupts positioning clears/cancels the hold: touch drag, accessibility scroll actions, `scrollToTop`, Jump to Latest, selection scroll and session change. Foreground prefetch triggers check the hold and skip only during active landing; once released, the existing near-edge prefetch works normally.

### 4. Bound the rendered window around the viewport

Keep loaded `items` and cursor state as the source of truth, but stop rendering the entire suffix from `browsingWindowStartID` to the newest row. Move `SessionFeature`'s rendered window to a two-sided range over `items`:

- Maintain a window start and end around the reader's viewport, with a bounded margin (target ~1–2 screens above/below the viewport, capped at roughly 120–160 entries with entry-boundary alignment). `visibleItems` becomes that slice; `windowStart`/`windowEnd` are derived from state indices/IDs and kept stable across updates.
- When the reader approaches either edge of the rendered window, `TranscriptList` sends a lightweight window-shift action with the current reading anchor direction. Shift the window from already-loaded `items` by a chunk (e.g. 40 rows); no network request occurs for window shifting. Anchor preservation uses the existing `retainRenderedWindowStart`/prepend anchoring mechanics so the visible row does not jump.
- Prefetch the next cursor page independently when the window approaches the oldest *loaded* item and cursor is available. If new messages arrive while the reader is far back, keep the tail in `items` state but outside the rendered window; only following/returning to the end (or Jump to Latest) reattaches the tail window.
- Keep interaction invariants: the window must retain the current selection/reading anchor, Revert boundary rows, New messages divider when at the tail, and active turn content when following. Session Media and other `items` consumers continue reading the full loaded state, not the rendered slice.
- **Why a two-sided window:** it makes entries, timestamps, snapshot maps, and Compose row work bounded regardless of how many pages were loaded, and prevents streaming tail updates from rebuilding a far-back browsing window. The loaded message list remains available for scroll-down/re-fetch-free navigation.
- **Alternative considered:** only incremental prepending while still rendering the full suffix. Cheaper to implement but entries/snapshot/list structures still grow with total browsed history; rejected as the long-session fix, though incremental reuse remains part of the projection work below.

### 5. Incremental projection, timestamps and snapshot mapping

Even with a bounded window, every page/window shift must avoid rebuilding unchanged structures:

- `ProjectionCache` keeps per-segment cached `TranscriptEntry` lists and timestamps for stable entry boundaries. On prepend/append/window shift, rebuild only newly added entries plus the small boundary turn/tool-group overlap (use `TranscriptEntry.entryStart`/turn boundaries so `UserGroup`/`ToolGroup`/`ReplyEnd` never split), and reuse unchanged entries by identity/keys. Reuse the previous timestamp map for stable rows and only compute new rows' stamps with the previous prompt context.
- `TranscriptSnapshotBuilder` updates the snapshot incrementally for added/removed entry IDs instead of rebuilding all row/props/runs maps every time; reuse stable row/prop objects. `TranscriptRowIdentityPlan` runs only over the changed boundary/new segment where possible, preserving stable IDs for unchanged entries.
- Remove full-list scans in composition (`newKeys` seen-set loop and similar) by deriving arrivals from the builder's added-key delta or a prefix/suffix diff. Keep `items` keyed and stable so LazyColumn only composes visible rows.
- Keep reducer-side merge proportional to the new page: preserve `mergeOlderPage` semantics for duplicate/overlap safety, but optimize the common contiguous boundary case (index page IDs only and splice around the insertion anchor) and avoid rewriting full-history copies where state already reuses immutable lists. Keep existing New messages recompute/shell-status work scoped to rows that changed.
- **Alternative considered:** move all projection work to a background thread. Compose snapshot state and store reducers are main-thread; background computation could help large merges but does not fix O(total) repeated projection. Incremental reuse + bounded window first; keep decode on `Dispatchers.Default`.

### 6. Session scoping, cancellation and preserved interactions

- All prefetch/retry/window actions include the session ID/generation where needed; switching sessions/leaving cancels `CancelID.EarlierHistory` and stale responses are rejected as today. Window state resets with the session/list key.
- Keep `ShowEarlierTapped` compatibility for existing action mappings/tests (manual Retry and Session Media paths) while mapping the list's near-edge trigger to the new prefetch action; Session Media's `SessionMediaLoadEarlierTapped` continues to widen/consume loaded rows and fetch pages as today, with error/retry surfaced through the same state.
- Update `TranscriptList` status row semantics/copy only with existing string resources (`session_load_earlier_failed`, `common_retry`, `transcript_history_loading_description`); no new translations unless an implementation label changes.
- Verification extends existing tests rather than new files where possible: history reducer tests for prefetch/window/error/retry/exhaustion, scroller/New messages hold tests, projection/window bound and incremental reuse tests, request tests for limit/retry/timeout, and a long synthetic session (2000+ messages) check with `PerfTimeline`/frame timing; run `android/scripts/check.sh` and update parity docs (`session.md`, `transcript.md`, `server.md`).

## Risks / Trade-offs

- [Two-sided window interacts with text selection, Revert, New messages divider, or Jump to Latest] → Preserve anchors/selected rows/boundaries explicitly, reuse existing `entryStart` and window anchor logic, cover each interaction in `SessionWindowTests`/`NewMessagesTests`/selection tests and run full drawer/session/transcript suites.
- [Window shift causes visible jump when rows are prepended or appended] → Maintain reading anchor key/offset through shift, shave window on non-visible sides, and verify with Robolectric/Compose tests and device scrolling on a long fixture.
- [Smaller 40-message pages increase request count] → Prefetch 1+ screens ahead, keep one in-flight request and coalesce repeated triggers; measure network/bytes with `PerfTimeline`.
- [Fail-fast errors appear on a slow server where old retries eventually succeeded] → Visible Retry plus automatic reconnect retry; keep one in-flight request and a bounded timeout; no repeated automatic loops on failure.
- [Huge single message with many tool parts still costs layout even in a small page] → Page limit reduces average payload, bounded rendered window keeps lazy rows minimal, incremental projection avoids rebuilding other rows; existing disclosure/lazy rendering handles tall rows; document the limitation.
- [Prefetch consumes extra data when scrolling up on metered connections] → Prefetch only after the reader scrolls near the oldest edge (never at open) and only one 40-message page ahead; reuse existing request path and timeouts; no background speculation beyond the visible session.
- [Reducer-side state copies still scale with loaded items] → Keep `items` immutable/reused, optimize contiguous page splice and changed-row scans, verify `SessionReconciliationScanTests`/stack budget tests and main-thread traces on the long fixture.
