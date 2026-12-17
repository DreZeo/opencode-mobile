# Tasks

## 1. Quick-action list model and New Session card

- [x] 1.1 Extend `DrawerListInputs` and `DrawerListModel` with search-active and new-session-enabled state, add a stable `DrawerListItem.NewSession` quick action ordered directly after `Archived` (or at the end of the top shortcut block when Archived is hidden), hide it while search is active, and update the list key/content-type `when` branches. Verify by extending the existing model tests in `feature/drawer/src/test` (`DrawerSessionPagesReviewTests`, `DrawerPerfGateTests`) for ordering, search hiding and disabled state and running `./gradlew :feature:drawer:testDebugUnitTest --tests '*DrawerSessionPagesReviewTests*' --tests '*DrawerPerfGateTests*'`.
- [x] 1.2 Add one shared flat New Session primary-card composable (neutral fill, hairline border, small control radius, secondary-grey square-and-pencil icon, semi-bold label, 48 dp target, press feedback, disabled semantics, `drawer-new-session` tag) and wire it into both `DrawerListView` and `InboxSidebarList` using the existing `startNewSessionFromDrawer` behavior and disconnected guard. Verify the module compiles with `./gradlew :feature:drawer:compileDebugKotlin` and existing New Session tests (`NewSessionDraftTests`, `SelectedTranscriptCancellationTests`) still pass.
- [x] 1.3 Update the drawer parity rows for the moved New Session action and model/list changes in `android/docs/parity/drawer.md` (`HomeView+Drawer.swift`, `DrawerListController.swift`, `DrawerListModel.swift`, `InboxSidebarList.swift` relevant notes) and verify the diff mentions the move in the Android notes.

## 2. Bottom-left Settings footer and call button

- [x] 2.1 Remove New Session from the footer, restore Settings as its original icon-only gear square at the bottom-left (existing `Surface` presentation, no text label, ≥ 48 dp, `drawer-settings` tag), and keep the optional call button at the trailing/right edge in its original square `Surface` presentation with the existing enter/exit animation and `Modifier.floatingCallDrawerButton()` target. Verify with `./gradlew :feature:drawer:testDebugUnitTest --tests '*DrawerCallTests*' --tests '*DrawerActivityTests*'` and a manual call-start/end check that the orb breaks out of and lands in the trailing call slot.
- [x] 2.2 Verify the retained footer wash and measured controls height keep the full list bottom padding/clearance correct after removing the pill, including search-focus fades and touch swallowing. Verify with `./gradlew :feature:drawer:testDebugUnitTest --tests '*TuningTests*'` and a manual scroll-to-last-row check on phone and tablet.
- [x] 2.3 Update the drawer parity rows for `HomeView+Drawer.swift` footer/Settings/call changes and `DrawerBackdrops.swift` in `android/docs/parity/drawer.md`, noting the Android-only bottom-left icon-only Settings and trailing call layout.

## 3. Flat drawer control styling

- [x] 3.1 Restyle `DrawerSearchPill`, cancel button and New Session card onto the flat control treatment using existing core tokens (neutral fill, hairline border, `OpenCodeShape.control`, no raised shadow/glass), keeping Settings and the call button in their original square `Surface` presentation. Preserve search morph, 48 dp targets, test tags and Reduce Motion press feedback. Verify with `./gradlew :feature:drawer:testDebugUnitTest --tests '*DrawerTitleFadeTests*' --tests '*ThemePaletteTests*'` and a manual open/close/focus/cancel search check.
- [x] 3.2 Verify accessibility labels/roles/state, high-contrast/light/dark tokens and 140% font scaling for Archived, neutral-grey New Session, icon-only Settings, call and search controls; update `android/docs/parity/drawer.md` rows for `DrawerStyle.swift`/`DrawerSearchPill.swift`/`Archived` entries where they describe the new flat styling and placement.

## 4. Integration and visual verification

- [x] 4.1 Run the full drawer module unit tests (`./gradlew :feature:drawer:testDebugUnitTest`) after all model/footer/styling changes and fix any regressions in ordering, search focus, selection mode or call expectations.
- [x] 4.2 Capture temporary Robolectric screenshots (outside Git, remove the temporary test before finishing) of the drawer at 360 × 800 dp phone and 1280 × 800 dp tablet in light and dark themes with 140% text size, covering Archived present/absent, Search idle/focused, connected/disconnected New Session and call button shown; save to `/data/workspace/output/drawer-redesign/` and confirm no clipped/overlapped controls or text.
- [x] 4.3 Run `android/scripts/check.sh` with the project JDK/SDK environment, save the log to `/data/workspace/logs/sidebar-redesign-check.log`, and confirm translations, assembleDebug, lintDebug and all unit tests pass with no `ios/` or `.github/` changes.

## Workflow follow-up

- Archive the change after review and verification are complete.
