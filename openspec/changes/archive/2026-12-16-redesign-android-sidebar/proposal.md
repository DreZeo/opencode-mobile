# Proposal

## Why

The Android session drawer mixes quick actions with bottom floating controls: New Session is a wide pill pinned to the bottom while Archived lives in the list, and Settings is a raised icon button on the right. The split hierarchy makes New Session compete with the session list, and the shadowed floating controls look inconsistent with the flat OpenCode desktop design system used by the rest of the app. A focused Android-only layout and styling pass will make the drawer clearer and more coherent.

## What Changes

- Move **New Session** from the pinned bottom footer into the drawer's quick-action area directly below **Archived**, as a flat primary action card with a hairline border, neutral fill, secondary-grey icon, semi-bold label and a 48 dp target. It scrolls with the list, closes the drawer and starts a new session, stays disabled while disconnected, and is hidden while searching (restored on search exit).
- Keep the existing **Archived** visibility rule: hide the Archived row when the server has no archived sessions. When it is hidden, New Session takes the first quick-action position after Catch Up/What's New and before the session sections.
- Apply the same New Session placement to both the regular drawer list and the Inbox Sidebar list.
- Move **Settings** to the bottom-left while keeping its original icon-only gear square appearance and 48 dp touch target (no text label). Keep the optional voice-call button on the trailing/right side of the footer, preserving its original presentation and floating-call landing target.
- Restyle the search control at rest and cancel button, plus the New Session card, to the flat OpenCode desktop style: neutral fill, hairline border, small control radius, no raised shadow or glass imitation, existing press feedback plus Reduce Motion. Settings and the call button keep their existing square drawer-control presentation.
- Keep the bottom footer wash and list bottom padding sized to the remaining footer controls so the last session row stays clear of Settings and the call button.

Out of scope: redesigning session rows or project tiles, changing navigation or session semantics, adding desktop-only controls, and any `ios/` changes.

## Capabilities

### New Capabilities

- `drawer-layout`: Android session drawer/sidebar layout and control behavior, covering quick-action placement, footer Settings/call controls, flat button styling, accessibility and responsive behavior.

### Modified Capabilities

- None.

## Impact

- Android `:feature:drawer`: drawer chrome, list model/rows, Inbox Sidebar list, archived entry, drawer metrics/backdrops and search pill styling.
- Existing drawer model/UI tests and `android/docs/parity/drawer.md`.
- No server API, shared persistence schema, `ios/` or `.github/` changes.
