# Design

## Context

See `proposal.md` for motivation and `specs/drawer-layout/spec.md` for the behavior contract.

The Android drawer lives in `:feature:drawer` (`HomeViewDrawer.kt`, `DrawerListView.kt`, `DrawerListModel.kt`, `InboxSidebarList.kt`, `ArchivedPage.kt`, `style/DrawerStyle.kt`, `style/DrawerBackdrops.kt`, `motion/DrawerSearchPill.kt`). Today the drawer has three layers:

- The header band (server switcher + search) overlays the top of the list.
- The list is either `DrawerListView` or the experimental `InboxSidebarList`, with Archived as a top shortcut row when archived sessions exist.
- The bottom footer overlays the full-height list with a wash/backdrop. Its row holds the wide New Session pill on the left and a trailing capsule on the right containing the optional call button and the Settings gear. New Session is disabled when disconnected; search focus fades the footer; the list's bottom padding is measured from the footer controls.

The design rules in `android/AGENTS.md` require the OpenCode desktop visual language: flat surfaces with hairline borders, small radii, Inter/OpenMono typography, no tonal elevation or glass, Material structure and semantics, 48 dp touch targets, Reduce Motion support, translated strings and phone + 1280 × 800 dp tablet checks.

## Goals / Non-Goals

**Goals:**

- Make New Session a grey-toned quick-action card directly below Archived in both drawer list modes, without changing its action semantics.
- Move Settings to the bottom-left while preserving its original icon-only square appearance; keep the optional call button on the trailing right side and its floating-call landing behavior.
- Unify the search control, cancel button and New Session card on the flat OpenCode desktop style while keeping Settings and the call button as their original square controls.
- Keep list footer clearance, search hiding, accessibility, font scaling and phone/tablet layouts correct.

**Non-Goals:**

- No session-row, project-tile, header title/switcher or Archived page redesign.
- No changes to Settings contents, session creation semantics, drawer open/close motion, persistence, server API or translations (only existing strings are reused).
- No `ios/` changes or desktop-only controls.

## Decisions

### 1. New Session is a list quick-action item, not overlay chrome

Add a quick-action list item (for example `DrawerListItem.NewSession`, keyed `new-session`) between Archived and the session sections, and render the same row composable in both `DrawerListView` and `InboxSidebarList`.

- **Ordering:** `Catch Up → What's New → Archived (when count > 0) → New Session` when search is inactive. When Archived is hidden (no archived sessions), New Session takes the end of that same top shortcut block, immediately before Pinned/Open/Recents and before empty/footer states.
- **Search:** derive whether search is active (focused or non-empty query) from `HomeViewState.search` and pass it through `DrawerListInputs` and `InboxSidebarList`; omit New Session while active, restoring it when search ends or is unfocused and cleared. This matches the previous footer fade/hide behavior and keeps search results uncluttered.
- **Actions:** add a `newSession` callback to `DrawerListActions` (and pass the equivalent callback/enabled state to `InboxSidebarList`) wired to the existing `HomeViewState.startNewSessionFromDrawer`. Disabled when `disconnected`; connected activation closes the drawer and starts a session exactly as before.
- **Why not keep it in the footer:** the requested hierarchy puts it under Archived, gives it a list-row reading order, and removes the wide footer pill that visually competed with session rows. The trade-off is that it scrolls with the top shortcut block instead of remaining pinned; this is intentional and matches Archived's behavior.
- **Alternative considered:** a pinned sub-header row below the title. Rejected because the reader asked for it below Archived, and Archived is a list item; keeping both in the same scrolling block avoids two competing pinned layers.

### 2. Shared flat quick-action card styling

Create one reusable New Session card composable used by both lists, built from existing core tokens:

- `OpenCodeShape.control` (8 dp) with `OpenCodeSurfaces.neutralFill` and `OpenCodeSurfaces.border` hairline; no `shadowElevation`, no glass/blur.
- Minimum height 48 dp, horizontal inset aligned to `DrawerMetrics.rowEdge`; inner leading content aligned with `DrawerMetrics.textInset`, same leading rhythm as Archived.
- `SFSymbol.SquareAndPencil` icon in `OpenCodeTheme.colors.secondaryText` (neutral grey, not the blue signal colour); label `R.string.drawer_new_session` in `OpenCodeTextStyles.subheadline` semibold, primary text colour. Disconnected: icon/text switch to tertiary tone, no press/tap action, disabled semantics.
- Press feedback via the shared `motionPress` path (respects Reduce Motion) rather than a second custom animation.
- Keep test tag `drawer-new-session` and a clear button role/content-description/onClick/disabled semantics node.

### 3. Footer moves Settings left and keeps call trailing

- Remove `DrawerNewSessionButton` from the footer row and its `footerPadding`/glyph-specific layout. The footer row keeps the existing bottom inset, `DrawerFooterBottom` alignment and measured `controlsHeight`.
- `DrawerFooterTrailing` becomes a full-width Row: original icon-only Settings square at the start (left) via `Spacer(weight(1f))` to the optional call slot at the end (right). Settings restores the original `Surface` (`OpenCodeSurfaces.color` fill, `OpenCodeSurfaces.border`, `OpenCodeSurfaces.raisedShadow`, `OpenCodeRadius.panel`) wrapping `OpenCodeIconButton(SFSymbol.GearshapeFill, style = Standard, size = footerHeight)` with `drawer-settings`; no text label.
- When call is offered and shown, render the call slot at the trailing edge using its original square `Surface` + `OpenCodeIconButton(SFSymbol.PhoneFill, style = Standard, size = footerHeight)` and existing `AnimatedVisibility` enter/exit. The call slot stays reserved at the right whenever offered so `Modifier.floatingCallDrawerButton()` keeps its frame for orb breakout/landing; call appearance/removal never moves Settings because Settings is independently left-anchored. Keep `drawer-call` and enabled/disabled semantics.
- `DrawerFooterBackdrop` and list bottom padding stay driven by measured controls height + safe inset + `DrawerFooterBottom` + `DrawerTunables.bottomGap`, so removing the pill naturally reduces reserved space while last row clearance remains correct. Footer touch swallowing stays on the whole footer band.
- **Why original-looking Settings:** the user asked to move Settings only and keep its familiar gear-square look; a text pill and moving the call button beside it changed the footer's established hierarchy unnecessarily.

### 4. Restyle search and New Session; leave Settings/call presentation intact

- `DrawerSearchPill` rest capsule and `CancelButton`: replace the floating popover fill + `raisedShadow` + `OpenCodeRadius.panel` with `OpenCodeSurfaces.neutralFill`, `OpenCodeSurfaces.border`, `OpenCodeShape.control` and no shadow. Keep the existing morph animation, 48 dp target, semantics, test tags (`drawer-search`, `drawer-search-pill`, `drawer-search-cancel`) and focus/keyboard behavior.
- New Session uses the shared `DrawerControlStyle` helper/token (shape/fill/hairline/no elevation); Settings and call keep their original `OpenCodeSurfaces`/`OpenCodeRadius` square presentation.
- Dark/light and high-contrast themes already provide colour tokens; verify contrast of the grey New Session icon/text and search controls. No custom colours.

### 5. List model and bottom chrome integration

- Extend `DrawerListInputs` with the search-active/new-session-enabled inputs needed by the model (or equivalent immutable values) so `DrawerListModel.build` can place `NewSession` purely and keep unchanged rows stable. Add the new item key to `DrawerListItem` and the `when` branches in `DrawerListView`.
- `showsShortcuts`/header-follow logic must account for New Session so a `Recents` header follows correctly when there are no archived/catch-up/what's-new rows.
- Inbox Sidebar adds the same quick-action row after its Archived row / before inbox rows under the same conditions; selection mode keeps existing row interactions unchanged.
- Removing New Session from the footer does not change TalkBack traversal bands: header band (-1), list natural order (Archived then New Session), footer (1). The new row is read in list order.

### 6. Verification approach

- Extend existing drawer model tests (fixture location in `feature/drawer/src/test`; avoid adding a new test file unless already approved) for ordering with/without Archived, search hiding, and enable/disable state.
- Capture temporary Robolectric screenshots (outside Git, removed before commit) of the drawer on 360 × 800 dp phone and 1280 × 800 dp tablet, light/dark and 140% text scaling, checking card, search, Settings and call controls for clipping/overlap; run `android/scripts/check.sh`.
- Update `android/docs/parity/drawer.md` rows that describe the moved controls and restyled search/footer; no new strings are expected, so translation files stay untouched unless implementation discovers a needed label.

## Risks / Trade-offs

- [New Session scrolls away with the session list] → Intentional per requested hierarchy; it stays at the top of the list's shortcut block (before Pinned/Recents), and both regular and Inbox modes keep the same placement. Existing scroll-to-top on drawer open keeps it immediately reachable.
- [Inserting/removing the row changes list anchors] → Stable LazyColumn key `new-session` and existing rests-at-top behavior keep a reader at the top anchored; verify with existing drawer/list fixture tests and manual check.
- [Call transition assumes Settings sits beside it trailing] → Keep the call slot at the trailing edge with `floatingCallDrawerButton()` measured in that slot; verify `FloatingCallCenter` breakout/landing still tracks the right side while Settings is independently left-anchored.
- [Search-active state not reaching the list model in hidden/prewarm builds] → Pass the existing `DrawerSearchState` values through `DrawerListInputs`; keep the derived model cheap and avoid rebuilding rows on every keystroke beyond the visibility change.
- [Search restyle alters morph layout] → Keep `DrawerSearchPill`'s existing shape morph and field paddings; only change Surface fill/border/radius/elevation, then verify open/close/resize states and cancel button.
- [New Session grey icon loses primary emphasis] → Neutral card fill + semi-bold label still distinguish it from Archived; verify in light/dark/high-contrast and 140% text screenshots.
