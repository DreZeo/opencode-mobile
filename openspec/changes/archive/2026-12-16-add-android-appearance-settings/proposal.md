# Proposal

## Why

Android's Appearance screen only offers light/dark mode and a theme picker, while OpenCode desktop/web exposes global UI font size, UI and code font families, reduced-motion control and transcript readability preferences (code wrapping, readable width, per-turn changed-file diffs). Users cannot personalise readability on mobile or see what files an agent turn changed without opening tool rows one by one.

## What Changes

- Upgrade Android `Settings → Appearance`:
  - add a persistent live preview card that reflects mode, theme, font size, UI font and code font;
  - add a global UI text-size control (`80%–140%`, default `100%`) with a slider and a numeric field/stepper that stay bidirectionally mapped;
  - add global UI font selection (`Inter`, `System Default`, `OpenMono`, `Commit Mono`) and separate code font selection (`OpenMono`, `System Monospace`, `Commit Mono`), bundling Commit Mono with its OFL licence;
  - add a Reduce Motion preference (`System` / `On` / `Off`) overriding Android's system setting app-wide;
  - regroup the page into Appearance, Text and Motion sections and add Reset Appearance to Defaults.
- Upgrade Android `Settings → Sessions → Transcript`:
  - add **Wrap Code Blocks** (off by default) to wrap fenced code blocks instead of horizontal scrolling;
  - add **Transcript Width** (`Focused` / `Comfortable` / `Wide`, default `Comfortable`) controlling the centred readable column on wide windows;
  - add **Show Turn Diffs** (off by default): after each completed turn, lazily fetch `GET /api/session/{id}/diff?from=<first user message id>` and show a "N Changed files" card with total additions/deletions, per-file status/path/counts, expandable inline diffs (reusing the existing diff renderer), Show all/Show less past five files, and loading/retry/unsupported fallbacks.
- Extend the Android server client with the location-scoped session diff call and payload model; the endpoint already exists in the OpenCode server, so no server change is required.
- Keep desktop-only controls out of scope: terminal font/placement, window/pinch zoom, text rendering modes, renderer choice, smooth-timeline motion, free-form installed font names, timeline-detail advanced visibility, background-activity placement, follow-up/question keys, file-link behaviour, spellcheck and settings-wide search. Long user-message folding already exists on Android and needs no toggle.

## Capabilities

### New Capabilities
- `appearance-settings`: Global UI text size (slider + numeric), global UI and code font selection, Reduce Motion override, live Appearance preview, reset defaults, and sectioned Android Appearance settings.
- `transcript-reading`: Transcript readability preferences (code-block wrapping, readable column width) and per-turn changed-file diff cards in the Android session transcript, including lazy loading, fallbacks and settings toggles.

### Modified Capabilities
- None.

## Impact

- `android/core`: `OpenCodeFonts`/`OpenCodeTextStyles` become theme-provided/observable; new `ThemeSharedKeys`/`SharedKeys` entries and font assets/licence (Commit Mono); `rememberReduceMotion` override.
- `android/feature/settings`: `AppearanceSettingsView`, `SessionsSettingsView`, `HomeSettingsFeature`, new strings/translations and tests.
- `android/feature/transcript`, `android/feature/media`, `android/feature/session`, `android/feature/drawer`: transcript code-block wrapping, readable-width metric, turn-diff row/card/cache/actions, Appearance preview reuse and tests.
- `android/server`: `OpenCodeClient.sessionDiff`, `FileDiff.Info` wire model, response decoding and wire tests; parity docs for server/session/settings/core where applicable.
- No iOS or server-repo changes. Existing servers without the diff route degrade silently; older clients ignore new local preferences.
