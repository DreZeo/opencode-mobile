# drawer-layout Specification

## Purpose

Specifies the Android session drawer's quick actions and pinned footer controls, including placement, flat visual treatment, accessibility and responsive behavior.

## Requirements

### Requirement: New Session quick action placement
The drawer SHALL place New Session as a scrollable quick-action row directly below Archived when Archived is shown, before Pinned and Recents. When the server has no archived sessions and Archived is hidden, New Session MUST appear at the end of the top shortcut block, after Catch Up and What's New, before the session sections.

#### Scenario: Archived row is present
- **WHEN** the drawer opens for a server with archived sessions and an empty search
- **THEN** New Session appears directly below the Archived row, before any Pinned or Recents section

#### Scenario: No archived sessions
- **WHEN** the drawer opens for a server with no archived sessions
- **THEN** the Archived row is hidden and New Session appears after Catch Up and What's New, before the session sections

### Requirement: New Session action behavior
New Session SHALL remain a 48 dp minimum touch target with button semantics. Activating it while connected MUST close the drawer and start a new session; while disconnected it MUST be visibly disabled, expose a disabled state to accessibility services and perform no action.

#### Scenario: Starting a session
- **WHEN** the reader activates New Session while connected
- **THEN** the drawer closes and a new session starts

#### Scenario: Disconnected
- **WHEN** the connection is disconnected
- **THEN** New Session is disabled, announces its disabled state and activating it does nothing

### Requirement: New Session hides during search
New Session MUST be hidden while the drawer search is focused or contains a query, and MUST reappear after search ends or is cleared and focus leaves the search control.

#### Scenario: Search focused or query entered
- **WHEN** search becomes focused or the reader enters a query
- **THEN** New Session is not shown and cannot receive focus or taps

#### Scenario: Search dismissed
- **WHEN** search is cancelled or cleared and unfocused
- **THEN** New Session returns to its quick-action position

### Requirement: Both drawer list modes
New Session MUST appear in the quick-action area in both the regular session list and the Inbox Sidebar experiment, using the same placement, disabled and search rules.

#### Scenario: Inbox Sidebar enabled
- **WHEN** Inbox Sidebar is enabled and the drawer opens with archived sessions
- **THEN** New Session appears directly below Archived before the inbox rows

### Requirement: New Session primary card styling
New Session SHALL render as a flat primary action card within the list row edges: neutral fill, hairline border, small corner radius, secondary-grey square-and-pencil icon and semi-bold label, with no raised shadow or glass imitation. Disabled content MUST dim its icon and text while keeping the control legible in light, dark and high-contrast themes.

#### Scenario: Card appearance and press state
- **WHEN** New Session is displayed and pressed
- **THEN** it uses the flat neutral card style and plays press feedback that respects Reduce Motion

#### Scenario: Disabled card appearance
- **WHEN** the connection is disconnected
- **THEN** the icon and label dim to the tertiary tone and the disabled state remains readable in every theme

### Requirement: Settings footer placement
Settings SHALL be pinned to the bottom-left of the drawer as its original icon-only gear square control, at least 48 dp tall, without a text label. Activating it MUST open Settings. When a voice-call button is offered and shown, it MUST stay on the trailing (right) side of the footer rather than beside Settings.

#### Scenario: Opening Settings
- **WHEN** the reader activates the bottom-left gear Settings button
- **THEN** the Settings screen opens

#### Scenario: Call button offered
- **WHEN** voice is available and the call button is shown
- **THEN** the call button stays at the bottom-right trailing edge and its floating-call landing target tracks that trailing position

### Requirement: Drawer control styling
The search control at rest and cancel button SHALL use a flat neutral fill, hairline border, small control radius and no raised shadow or glass. New Session uses the flat primary card; Settings and the voice-call button keep their existing icon-only square drawer presentation and placement semantics (Settings now at the left, call trailing at the right). Every control MUST keep a 48 dp touch target and existing press feedback with Reduce Motion support.

#### Scenario: Search control restyled
- **WHEN** the drawer header is shown at rest
- **THEN** the search control uses the flat neutral fill and hairline border and retains its open-search behavior

#### Scenario: Settings keeps its original look
- **WHEN** the drawer footer is shown
- **THEN** Settings is a gear-only square control matching its previous appearance, anchored left, with no label

#### Scenario: Reduced motion press feedback
- **WHEN** Reduce Motion is enabled and a drawer control is pressed
- **THEN** press feedback follows the reduced-motion path without travel or scale animation

### Requirement: Footer padding and list clearance
The bottom footer wash and the session list's bottom content padding MUST be sized from the remaining Settings and call controls so the last session row can scroll clear of them and rows behind the footer remain non-interactive.

#### Scenario: Scrolled to the end
- **WHEN** the session list is scrolled to its last row
- **THEN** the last row is fully readable above the Settings and call controls and cannot be tapped through the footer

### Requirement: Accessible and responsive drawer controls
Every quick action and footer control SHALL expose its role, label and disabled state to accessibility services, remain reachable by touch, and display without clipped or overlapping text on a 360 × 800 dp phone and a 1280 × 800 dp tablet with font scaling up to 140%.

#### Scenario: Screen reader descriptions
- **WHEN** TalkBack focuses New Session, Archived or the gear-only Settings control
- **THEN** each announces its action, role and current value or disabled state

#### Scenario: Phone and tablet layouts
- **WHEN** the drawer is shown at 360 × 800 dp and 1280 × 800 dp with 140% app text size
- **THEN** labels, icons and footer controls fit without clipping or overlap
