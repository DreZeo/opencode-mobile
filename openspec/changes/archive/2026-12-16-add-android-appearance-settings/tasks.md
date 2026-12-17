# Tasks

## 1. Core preferences, typography and motion

- [x] 1.1 Add persisted appearance and transcript preferences in `ThemeSharedKeys` (`appearanceTextSize` 80–140 default 100, `appearanceUIFont`, `appearanceCodeFont`, `appearanceReduceMotion`) and `SharedKeys` (`wrapCodeBlocks`, `transcriptWidth`, `showTurnDiffs`), plus `HomeSettingsFeature` setter actions and `ResetAppearanceDefaults` resetting only the appearance keys; extend existing settings tests (`ThemePaletteTests.kt`) to verify defaults, persistence, clamping and reset isolation, passing `./gradlew :feature:settings:testDebugUnitTest --tests '*ThemePaletteTests*'`.
- [x] 1.2 Bundle Commit Mono Regular/Bold TTFs and the OFL licence in `android/core` (from OpenCode desktop assets), add font-family mappings for UI fonts (`Inter`/`System`/`OpenMono`/`CommitMono`) and code fonts (`OpenMono`/`System`/`CommitMono`), and convert `OpenCodeTextStyles`/`OpenCodeTheme` typography to a theme-provided `OpenCodeTextScale` with root `LocalDensity` font-scale multiplication; fix non-composable style/font references exposed by the compiler and add core tests for font mapping and scale derivation, passing `./gradlew :core:testDebugUnitTest` and compiling `:app`.
- [x] 1.3 Make `rememberReduceMotion()` honor `ThemeSharedKeys.appearanceReduceMotion` (`System`/`On`/`Off`) alongside the system animator-scale observer; verify with core motion tests (override on/off/system and persistence) and check existing motion tests still pass.
- [x] 1.4 Update Android parity notes (`android/docs/parity/core-ui.md`, `core.md`) for the typography/font/reduce-motion choices and verify entries match the implemented keys and behavior.

## 2. Settings strings and UI

- [x] 2.1 Add English string resources for Appearance sections/preview/text-size/fonts/Reduce Motion/reset in `feature/settings/src/main/res/values/strings.xml`, Sessions transcript rows (Wrap Code Blocks, Transcript Width, Show Turn Diffs), and transcript turn-diff card states/accessibility; run `python3 scripts/translate.py all` and `python3 scripts/translations.py all` from `android/` and verify both pass.
- [x] 2.2 Rebuild `AppearanceSettingsView` with Appearance/Text/Motion sections, live preview card, text-size slider plus numeric field/stepper with bidirectional mapping, commit clamping and invalid-input revert, UI/code font menu rows, Reduce Motion menu and Reset row; ensure ≥48dp targets and TalkBack labels/state, add/extend settings tests for control mapping and reducer behavior, and verify `./gradlew :feature:settings:testDebugUnitTest` plus a compile build.
- [x] 2.3 Update `SessionsSettingsView`'s Transcript section with Wrap Code Blocks toggle, Show Turn Diffs toggle and Transcript Width menu bound to the shared keys; verify with settings tests and `./gradlew :feature:settings:testDebugUnitTest`.
- [x] 2.4 Update `android/docs/parity/settings.md` for the new Appearance and Sessions controls and verify the recorded behavior matches the screens.

## 3. Transcript reading: width and code wrapping

- [x] 3.1 Add the Transcript Width metric helper (`Focused` 560dp, `Comfortable` 720dp, `Wide` uncapped inside gutters) in `:feature:media` and update transcript/session/media/drawer call sites that currently cap at `TranscriptMetrics.readableColumnWidth`; add/extend tests for width selection and verify `./gradlew :feature:media:testDebugUnitTest :feature:session:testDebugUnitTest`; update `android/docs/parity/media.md` and `session.md`.
- [x] 3.2 Read `SharedKeys.wrapCodeBlocks` in transcript Markdown rendering and wrap fenced code blocks (disable horizontal scroll, enable soft wrap) when enabled while preserving default horizontal scrolling; extend `MarkdownBlockTests` and verify `./gradlew :feature:transcript:testDebugUnitTest --tests '*MarkdownBlockTests*'`; update `android/docs/parity/transcript.md`.

## 4. Show Turn Diffs

- [x] 4.1 Add `OpenCodeTurnDiffFile`/status model and `OpenCodeClient.sessionDiff(server, sessionID, from)` calling `GET /api/session/{sessionID}/diff?from=...` with lenient `{data:[...]}` decoding and bare-404/405 unsupported classification using the existing bare-route-miss flag; extend `WireRequestTests`/`OpenCodeClientDecodingTests` for path/query, payload decode, missing fields and error distinction, verify `./gradlew :server:testDebugUnitTest --tests '*WireRequestTests*' --tests '*OpenCodeClientDecodingTests*'`, and update `android/docs/parity/server.md`.
- [x] 4.2 Add completed-turn derivation, turn-diff UI state and bounded LRU cache/fetch/retry/unsupported handling to the session/transcript feature, with `TurnDiffAppeared`/`RetryTurnDiffTapped` actions, no fetches when Show Turn Diffs is off, running-turn deferral and steered-prompt grouping; extend existing session tests covering fetch, cache reuse, retry, bare 404/405 and toggling, verify targeted session tests, and update `android/docs/parity/session.md`.
- [x] 4.3 Add the synthetic turn-diff row to transcript snapshots after eligible completed turns and implement the turn diff card using existing `DiffPreview`/`DiffPreviewLines`: header count/totals, per-file status/path/counts, five-row cap with Show all/Show less, expandable inline patch, loading/failed/retry states and unsupported omission, with accessible 48dp controls; extend transcript tests and verify `./gradlew :feature:transcript:testDebugUnitTest :feature:session:testDebugUnitTest`; update `android/docs/parity/transcript.md`.

## 5. Integration verification

- [x] 5.1 Run `scripts/check.sh` from `android/` (translations, assembleDebug, lintDebug and all unit tests) and confirm it passes.
- [x] 5.2 Verify Appearance (preview, slider/numeric mapping, font menus, Reduce Motion, Reset) and transcript turn-diff cards visually on phone and at 1280×800dp tablet landscape, confirming no clipped/overlapping controls and readable expandable diffs; record screenshot paths outside Git per workspace rules.
- [x] 5.3 Confirm Android-only scope and contract consistency: `git status --short` has no `ios/` changes, new server call/query matches `design.md`, Commit Mono licence is present, and `openspec validate --strict` passes.

## Workflow follow-up

- Archive this OpenSpec change after implementation review and verification are complete.
