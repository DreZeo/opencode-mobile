# Tasks

## 1. History request policy and error state

- [x] 1.1 Change the older-history page request to `limit=40`, a single-attempt interactive retry policy (`RetryPolicy.once`) and a bounded timeout (15 s), keeping background JSON decoding on `Dispatchers.Default`. Verify by updating/extending existing request tests in `server/src/test` (`WireRequestTests`/`OpenCodeClientDecodingTests`) to assert the limit/cursor/timeout/retry behavior and running `./gradlew :server:testDebugUnitTest`.
- [x] 1.2 Update `SessionFeatureHistory`/state so any failed older page (HTTP or transport) sets `earlierHistoryError` to the existing `session_load_earlier_failed` message while preserving the cursor phase and insertion anchor; set `earlierHistoryRetriesOnReconnect` for transport failures; add/keep an explicit Retry path that clears the error and resumes the same cursor while ignoring duplicate taps. Verify by extending `SessionFeatureTestsLoading`, `SessionFeatureTestsResume` and `SessionMediaTests` (including replacing the old silent-unreachable expectation with visible error + reconnect retry) and running `./gradlew :feature:session:testDebugUnitTest --tests '*SessionFeatureTestsLoading*' --tests '*SessionFeatureTestsResume*' --tests '*SessionMediaTests*'`.
- [x] 1.3 Add the prefetch/window request split in the history reducer: reveal locally loaded rows immediately and request the next cursor page before the reader reaches the oldest loaded edge once the local hidden-row buffer falls below about one page, with at most one in-flight page and exhaustion/no-error guards. Verify with extended paging tests in `SessionFeatureTestsLoading` (request starts ahead of the edge, local expansion does not issue extra requests, exhausted history stops) and `./gradlew :feature:session:testDebugUnitTest --tests '*SessionFeatureTestsLoading*'`.
- [x] 1.4 Update the `android/docs/parity/server.md` and `android/docs/parity/session.md` notes for the 40-message page limit, interactive retry/timeout behavior and visible transport error state.

## 2. Transcript list prefetch, status and hold behavior

- [x] 2.1 Replace the 3-row-only trigger in `TranscriptList` with a viewport-distance prefetch trigger (about 1–1.5 screens ahead, row-count fallback around 12 rows, tall-row-safe) that is disabled while loading, on error or when exhausted, and calls the new prefetch action rather than only expanding the visible limit. Extract any pure trigger math as needed and verify with extended existing list tests (`TranscriptRenderWorkTests`, `NewMessagesTests` and helper assertions) plus `./gradlew :feature:transcript:testDebugUnitTest`.
- [x] 2.2 Make the oldest-edge loading/error status row auto-visible when the reader is already at the oldest edge, keeping the retry button reachable and respecting Reduce Motion; verify with a temporary Robolectric/Compose check or existing list tests and a manual long-session scroll check.
- [x] 2.3 Replace the manually cleared `holdsEarlierHistory` boolean with a hold tied to the `showRowTop` landing job's completion/cancellation/failure (`try/finally`) and release it on every scroll path including accessibility scroll, `scrollToTop`, Jump to Latest and session change. Verify with extended New messages/scroll tests and `./gradlew :feature:transcript:testDebugUnitTest`.
- [x] 2.4 Update `android/docs/parity/transcript.md` rows for the new prefetch trigger, status row behavior and hold lifecycle.

## 3. Bounded two-sided rendered window

- [x] 3.1 Refactor the transcript rendered window from the unbounded browsing suffix to a bounded two-sided window around the viewport with chunked expansion/trimming from already-loaded items, preserved reading anchors, selection/revert/new-divider/tail invariants and a defined cap (about 120–160 entries). Verify by extending `SessionWindowTests`, `NewMessagesTests`, selection and Session Media tests and running `./gradlew :feature:session:testDebugUnitTest`.
- [x] 3.2 Update `TranscriptList` to request window shifts near either rendered edge without network traffic, keeping `retainRenderedWindowStart`/prepend anchoring and avoiding jumps when local rows are added or trimmed. Verify with extended window/list tests and a manual scroll-up/scroll-down check on a long fixture.
- [x] 3.3 Keep session-scoped cancellation and stale-response rejection for window/prefetch/retry actions, and preserve streaming follow while browsing. Verify with `SessionSwitchTests`, `SelectedTranscriptCancellationTests`, `TranscriptCachePersistenceTests` and `./gradlew :feature:drawer:testDebugUnitTest --tests '*SessionSwitchTests*' --tests '*SelectedTranscriptCancellationTests*' --tests '*TranscriptCachePersistenceTests*'`.

## 4. Incremental projection, snapshots and reducer work

- [x] 4.1 Update `ProjectionCache` to reuse unchanged `TranscriptEntry` lists and timestamps across prepends/window shifts, rebuilding only added entries plus the boundary turn/tool-group overlap and computing timestamps only for new rows with prior prompt context. Verify with extended `TranscriptEntryTests`, projection/stamp tests and `./gradlew :feature:transcript:testDebugUnitTest --tests '*TranscriptEntryTests*'`.
- [x] 4.2 Update `TranscriptSnapshotBuilder` and row identity planning to update only added/removed/changed entries while reusing stable row/prop/runs objects, and remove full-list composition scans (`newKeys` loop) by using builder deltas/prefix-suffix diffs. Verify with extended snapshot/New messages/render-work tests and `./gradlew :feature:transcript:testDebugUnitTest --tests '*NewMessagesTests*' --tests '*TranscriptRenderWorkTests*'`.
- [x] 4.3 Optimize the reducer's older-page merge/reconciliation for the common contiguous boundary case so it scales with the new page instead of scanning all loaded history, and keep shell-status/New-mark work scoped to changed rows. Verify with `SessionReconciliationScanTests`, `SessionFeatureStackBudgetTests` and `./gradlew :feature:session:testDebugUnitTest --tests '*SessionReconciliationScanTests*' --tests '*SessionFeatureStackBudgetTests*'`.
- [x] 4.4 Update `android/docs/parity/session.md` and `android/docs/parity/transcript.md` rows for bounded window semantics and incremental projection behavior.

## 5. Long-session validation and integration

- [x] 5.1 Build/reuse a long synthetic transcript fixture (2000+ messages, including a tall reply/tool group) and verify with `PerfTimeline`/LabMarks and main-thread frame checks that prefetch starts before the edge, per-page merge/projection work stays proportional to the new page, rendered window stays bounded and scrolling remains responsive; record results in `/data/workspace/logs/transcript-paging-profile.log`.
- [x] 5.2 Manually verify timeout/disconnect/reconnect/Retry states, duplicate Retry guard, New messages divider landing hold release, accessibility scroll and session switch cancellation on the long fixture; record the checks in the same log.
- [x] 5.3 Run `android/scripts/check.sh` with the project JDK/SDK environment, save the log to `/data/workspace/logs/transcript-paging-check.log`, and confirm all module tests, lint and assembly pass with no `ios/` or `.github/` changes.

## Workflow follow-up

- Archive the change after review and verification are complete.
