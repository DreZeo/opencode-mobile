# Design

## Context

See `proposal.md` for motivation and scope. Current constraints found in the repository:

- Android `AppearanceSettingsView` only renders a Mode segmented control and a Theme row that pushes `ThemesSettingsView`; `HomeSettingsFeature` persists `appTheme` and `appearanceColorScheme` in `ThemeSharedKeys` via `SharedKey.appStorage`, with `OpenCodeAppTheme` observing them at the window root.
- `OpenCodeFonts` hard-codes Inter (UI) and OpenMono (code/terminal); `OpenCodeTextStyles` is a static object referenced directly about 472 times and `OpenCodeFonts.*` about 59 times across modules. Material typography is a static `OpenCodeTypography`; `OpenCodeTheme`/`OpenCodeAppTheme` already provide colors/motion/typography at the root.
- `rememberReduceMotion()` reads Android's system `animator_duration_scale` observer directly; there is no app override.
- `SessionsSettingsView` currently has Composer rows and Transcript rows (`Verbosity`, `Show Thinking`); `TranscriptVerbosity` and `showThinking` live in `SharedKeys`.
- The transcript uses `TranscriptMetrics.readableColumnWidth = 720.dp` at several call sites (`TranscriptList`, `SessionView`, `SessionMediaView`, CatchUp, `AppearanceTranscriptPreview`, composer bottom sheet); markdown fenced code uses horizontal scrolling bands; `DiffPreview`/`DiffPreviewLines` already render unified patches for tool call diffs.
- The OpenCode server already exposes location-aware `GET /api/session/:sessionID/diff?from=<user message id>` returning `{ data: FileDiff.Info[] }` with `file`, `patch`, `additions`, `deletions`, `status` (`added`/`deleted`/`modified`). Desktop's `turn_diffs.rs` fetches it lazily per completed run, caches bounded results and renders "N Changed files" cards. Bare 404/405 on older servers means the route is missing.

## Goals / Non-Goals

**Goals:**
- Globally apply persisted UI text size and UI/code fonts across Android without restart, including material text and direct `OpenCodeTextStyles` usages.
- Provide a responsive, accessible, live-previewed Appearance page with bidirectional slider/numeric text-size controls and a reset action.
- Add mobile-appropriate transcript reading controls (wrap code blocks, readable width, show turn diffs) with safe degrading on older servers.
- Reuse existing diff renderer and transcript/list architecture; keep changes testable in JVM unit/Robolectric tests.

**Non-Goals:**
- Desktop-only Appearance controls: terminal font/placement, window/pinch zoom, text rendering/smoothing, renderer choice, smooth timeline motion, free-form installed font name entry, zoom percentages.
- Desktop timeline items that need separate product redesign or server data: timeline-detail five-preset/advanced visibility, background-activity placement, follow-up behavior, question submit key, file links, spellcheck, settings-wide search.
- iOS changes; server-repo implementation (the session diff endpoint already exists).
- Optimistic diff computation on-device; all turn diffs come from the server.

## Decisions

### 1. Persisted preference model
Add typed preferences with `SharedKey.appStorage` and reducer actions in `HomeSettingsFeature`:

- `ThemeSharedKeys`:
  - `appearanceTextSize: Int = 100` (clamped 80..140). Canonical whole-percent value; effective scale = system `fontScale × percent / 100`.
  - `appearanceUIFont: AppUIFont = Inter` with entries `Inter`, `System`, `OpenMono`, `CommitMono`.
  - `appearanceCodeFont: AppCodeFont = OpenMono` with entries `OpenMono`, `System`, `CommitMono`.
  - `appearanceReduceMotion: ReduceMotionPreference = System` with entries `System`, `On`, `Off`.
- `SharedKeys`:
  - `wrapCodeBlocks: Boolean = false`.
  - `transcriptWidth: TranscriptWidth = Comfortable` with entries `Focused`, `Comfortable`, `Wide`.
  - `showTurnDiffs: Boolean = false`.

`HomeSettingsFeature` adds setters using `setShared` (with selection haptics for discrete choices) plus `ResetAppearanceDefaults` that resets only the six appearance keys above (theme, scheme, font scale, UI/code fonts, reduce motion). Transcript preferences are independent and remain untouched by the appearance reset. All keys are app-storage, not server-scoped.

### 2. Global typography and text scale architecture
Replace the static typography capture with a theme-provided text scale so changing one preference re-themes every screen live:

- Define `@Immutable data class OpenCodeTextScale(val uiFont: FontFamily, val codeFont: FontFamily)` containing the same weighted/sized styles as today (`largeTitle`, `title1..3`, `headline`, `body`, `callout`, `subheadline`, `footnote`, `caption1`, `caption2`) plus helper `monospace...` styles where needed. Keep the existing desktop-derived sizes/weights/line heights.
- Provide it via `LocalOpenCodeTextStyles` (default = default Inter/OpenMono scale) from `OpenCodeAppTheme`; make `OpenCodeTextStyles.*` composable read-only getters delegating to `LocalOpenCodeTextStyles.current` where possible, and fix the limited non-composable/top-level/test usages to reference explicit defaults or move into composition. `OpenCodeTheme` builds Material `Typography` from the current scale so Material components follow UI font changes. `OpenCodeFonts` keeps default Inter/OpenMono for defaults and adds `commitMono`; system mappings are `FontFamily.SansSerif` and `FontFamily.Monospace`.
- `OpenCodeAppTheme` observes the appearance keys once and wraps content with:
  - `LocalDensity` whose `density` is unchanged and `fontScale = parentDensity.fontScale * (textSize / 100f)`;
  - `LocalOpenCodeTextStyles` built from the chosen UI/code font families.
  All sp-based text (including direct `OpenCodeTextStyles` usage) scales via density; fonts flow through the provided styles and `Monospace` mappings. Previews/dialogs outside the app root (`OpenCodeTheme(...)` direct calls) inherit `LocalDensity` scale but use the default scale unless given a provider, which is acceptable for scanner/diagnostic previews.
- Bundle Commit Mono Regular and Bold TTF cuts from the OpenCode desktop assets (same upstream repo, existing `CommitMono-LICENSE.txt`) into `android/core/src/main/res/font/`, add the licence under core assets licences, and map `CommitMono` weights (Regular serves normal/medium, Bold serves semibold/bold, matching desktop weight ranges).
- Migrate non-composable style constants/tests discovered by the compiler; keep style names and values identical to avoid visual regressions. Add core tests for font-family mapping, scale clamping and text-style derivation.

Alternative considered: replacing every `OpenCodeTextStyles` reference with a `OpenCodeTheme.textStyles` lookup (472 edits). Keeping composable getters behind the existing names minimizes churn while still making styles reactive; only non-composable references need moving.

### 3. Reduce Motion override
Change `rememberReduceMotion()` in `:core` to observe `ThemeSharedKeys.appearanceReduceMotion` plus the existing system `ReduceMotionSetting` observer. Effective value: `System -> system`, `On -> true`, `Off -> false`. Existing call sites (transcript rows, dictation, drawer, composer, theme preview) automatically respect the override without per-call changes. Shared key collection is lightweight (state flow); alternatively the root can provide the effective boolean via a composition local, but keeping the existing function signature avoids touching 100+ call sites and keeps previews outside the root following the same preference when composed under the app.

### 4. Appearance UI
Rebuild `AppearanceSettingsView` under `SettingsPageScaffold` with `settingsSection` groups:

1. **Appearance**: Mode segmented control and Theme navigation row (existing behavior/swatch/return-focus preserved).
2. **Text**:
   - Live preview card at the top: a dedicated sample card (not the Themes page real transcript) with a user bubble, assistant paragraph, inline code and a fenced code block, using the app's current theme colors and text styles so it reflects mode/theme/UI font/code font/size immediately; accessible description includes preview and current values. Themes page preview remains unchanged.
   - Text size row: `SettingsSegmented`? no — custom control with:
     - `Slider` from 80f..140f with integer percent increments (1% steps), current percent label;
     - numeric field/stepper: an `OpenCodeTextField`/compact numeric input showing e.g. `100%` plus minus/plus `OpenCodeIconButton`s (48dp targets, 5% step) bound to the same value; slider updates field immediately; valid numeric input updates preference immediately (on each valid typed whole number within range), IME Done/focus loss commits/clamps out-of-range values to 80/140 and reverts non-numeric input to the last valid value; slider and field never keep separate persisted copies.
     - supporting text explains the scale multiplies the system text size; Reset is available in Motion section or inline? Spec places reset in Motion group; put a Reset row there.
   - UI font row and Code font row: existing `SettingsMenuRow` pattern with options; value text shows the selected font; selection writes immediately and preview updates.
3. **Motion**: Reduce Motion `SettingsMenuRow` with System/On/Off, plus `Reset Appearance to Defaults` button row (uses existing settings button row styling, not destructive).
All new strings in `feature/settings/src/main/res/values/strings.xml` with `settings_appearance_*` names and translations via scripts. Touch targets ≥48dp and TalkBack labels/state descriptions; page stays within readable width on wide windows and passes 1280×800dp landscape check.

### 5. Transcript reading controls and behavior
- **Sessions settings**: Add to `SessionsSettingsView` Transcript section: `SettingsToggleRow` Wrap Code Blocks, `SettingsToggleRow` Show Turn Diffs, and a `SettingsMenuRow` Transcript Width with Focused/Comfortable/Wide. Persist via `SharedKeys`; strings in settings module and translations.
- **Width**: map `TranscriptWidth` in `TranscriptMetrics` (`:feature:media`) to `Focused = 560.dp`, `Comfortable = 720.dp` (existing), `Wide = null` (no cap, still respects content gutters). Add `@Composable fun TranscriptMetrics.readableColumnWidth(width: TranscriptWidth)` or a `columnWidth` helper reading the shared key; update transcript list rows, session content/preview, media viewer, CatchUp card and composer sheet call sites where `readableColumnWidth` caps content columns, preserving phone layout. Tests verify the three width constants and state changes.
- **Wrap code blocks**: read `SharedKeys.wrapCodeBlocks` in the transcript markdown rendering path and pass a `wrapCode` flag through `MarkdownStyle`/`TranscriptBand`/fenced code block composable. When true, disable horizontal scrolling and enable `softWrap` for fenced code lines; when false, keep current horizontal scroll behavior. Only fenced Markdown code blocks change; inline code and tool-row `WrappedCode` stay as today. Add `MarkdownBlockTests` coverage.

### 6. Show Turn Diffs
**Server client (`:server`)**
- Add `data class OpenCodeTurnDiffFile(val file: String, val patch: String, val additions: Int, val deletions: Int, val status: OpenCodeTurnDiffStatus)` (`Added`/`Deleted`/`Modified`/`Other` for unknown strings) in model.
- Add `OpenCodeClient.sessionDiff: suspend (server, sessionID, from: String) -> List<OpenCodeTurnDiffFile>` and live implementation `GET /api/session/{sessionID}/diff?from={from}` decoding `{ data: [...] }` leniently (missing fields default empty/0/Other like desktop). Do not send a location query; server resolves location from the session. Use normal retry for GET.
- Classify bare 404/405 using the existing `OpenCodeClientError.isBareRouteMiss` flag (added earlier) as `sessionDiffUnsupported` (`isUnsupported = true`) with a distinct error copy; tagged `LocationNotFoundError`/`MessageNotFoundError`/`InvalidRequestError` remain ordinary failures. Add wire/decoding tests for request path/query, payload decode, missing fields, bare 404/405 and tagged error distinction.

**Session/transcript architecture**
- Derive turn candidates from existing transcript entries: each turn's `from` is its first plain user-message ID (existing `TranscriptEntry.UserGroup`/`TranscriptUserMessage` model already exposes message IDs; steered prompts while busy belong to the same turn as in the server contract). A card is eligible only when the turn has settled: later turns have begun, or the session is not running and the turn has a completed assistant reply/run end. Active/running turns show no card yet. Legacy turns with no snapshot return `[]` and produce no card.
- Extend transcript snapshot/config with synthetic turn-diff row IDs (`TranscriptItemID.TurnDiff(from)` / `MessageRow` or a dedicated row map) inserted after the last entry of each completed eligible turn. Add `TranscriptConfiguration.showTurnDiffs` and a `turnDiffs: Map<String, TurnDiffUiState>` (`Loading`, `Loaded(files)`, `Failed`, `Unsupported`), plus `TranscriptAction.TurnDiffAppeared(from)` and `RetryTurnDiffTapped(from)` (and expand/collapse state kept locally in the row like other disclosure rows or in the feature).
- `SessionFeature` owns fetching and caching:
  - When Show Turn Diffs is on and a turn row appears, dispatch `TurnDiffAppeared(from)` once; reducer ignores duplicates/cached/loading/unsupported.
  - Effect calls `openCodeClient.sessionDiff(server, sessionID, from)`; on success cache files keyed `(sessionID, from)` in a bounded LRU (e.g. 16 entries / approx patch size cap, evict oldest); on `isUnsupported` mark server/session turn diffs unsupported and stop requesting; on failure store `Failed` with Retry which re-dispatches the fetch.
  - Cache survives recomposition/scroll within the session; invalidated on session switch/refresh as appropriate. No request when toggle is off. State is not persisted to disk.
- UI card (`feature/transcript`):
  - Header `N Changed files` with total `+additions`/`-deletions`; file rows (status label/icon, path, `+`/`-` counts); cap at five rows with Show all/Show less; tapping row toggles inline patch rendered with existing `DiffPreview`/`DiffPreviewLines` (wrapped lines, theme diff colors) — no new diff parser.
  - Card states: loading shows header/skeleton/placeholder; failed shows `Diff unavailable` + Retry; unsupported shows nothing; empty shows nothing.
  - Accessibility: header announces file count/totals, file rows have role/label/expanded state and 48dp targets; strings in transcript module with translations.
- Placement: only main-session transcript rows; subagent tool-call diffs keep using existing `ToolRows` diff expansion.

### 7. Verification and docs
- Extend existing test suites rather than adding unapproved test files where possible: `ThemePaletteTests`/settings tests for reducer/persistence/reset/clamping, new core tests for typography/fonts/reduce-motion helpers, `MarkdownBlockTests` for wrapping, transcript/session tests for width/turn-diff derivation/cache/fallback, `WireRequestTests`/`OpenCodeClientDecodingTests` for diff client; add Robolectric/temporary UI render checks for Appearance controls and turn diff card at phone and 1280×800dp tablet landscape.
- Update parity docs in `android/docs/parity/` for touched areas (`core.md`, `core-ui.md`, `server.md`, `session.md`, `settings.md`, `transcript.md`) with Android-only notes.
- Run translation scripts, targeted Gradle tests, then `scripts/check.sh`.

## Risks / Trade-offs

- **Typography refactor breadth** (hundreds of static style references) → Use composable getters behind existing names so most call sites compile unchanged; use compiler errors to find non-composable usages and keep explicit default scale for tests/background constants. Verify default visual output unchanged.
- **Font size compounding with Android accessibility font scale** → Multiply rather than replace system scale; clamp app multiplier to 80–140%; verify large system scale + app scale on key screens; keep row heights flexible.
- **Commit Mono APK size/licence** → Add only Regular/Bold cuts (~hundreds of KB) and include OFL licence under assets; font is loaded lazily by Compose when selected.
- **Turn diff payload size & request storms** → Lazy fetch only for eligible completed turns when visible/needed; bounded LRU cache keyed by `(sessionID, from)`; no fetch when toggle off; show all/less only changes local expansion.
- **Older servers / location changes** → Bare 404/405 marks turn diffs unsupported silently; tagged errors show per-card Retry; active turn waits until settle; empty diff renders nothing.
- **Transcript row integration complexity** → Keep synthetic diff rows outside `OpenCodeTranscriptItem`, inserted into the snapshot between turns; avoid touching existing message grouping/failed-send/New-divider behavior; test existing transcript snapshots alongside new card cases.

## Migration Plan

- No server or persistence migration: new shared keys default to today's behavior (100%, Inter, OpenMono, system reduce motion, Comfortable width, wrapping off, turn diffs off), so existing users see no change until they opt in.
- Deploy as a single Android change behind persisted defaults; roll back by reverting the app change. Turn diff requests only start when the user enables `Show Turn Diffs`, so older servers remain unaffected.
