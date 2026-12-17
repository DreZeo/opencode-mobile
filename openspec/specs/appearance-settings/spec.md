# appearance-settings Specification

## Purpose

Lets Android users personalise app-wide text size, UI and code fonts, reduced motion and preview appearance choices live, with the choices persisted across launches.

## Requirements

### Requirement: Global UI text size
Settings → Appearance SHALL provide a global UI text-size preference stored as a whole-number percentage from 80% to 140%, defaulting to 100%. Effective text scaling MUST multiply Android's system font scale by this preference and apply app-wide to Settings, drawer, session transcript, composer and code text.

#### Scenario: Default text size
- **WHEN** no text-size preference has been saved
- **THEN** the control shows 100% and effective text scaling equals the Android system font scale

#### Scenario: Adjusting text size
- **WHEN** the user selects 115%
- **THEN** sp-based text across the app scales by the system font scale multiplied by 1.15 and the preview updates immediately

#### Scenario: Text size persists
- **WHEN** the user changes the text size and relaunches the app
- **THEN** the saved percentage is restored and applied

### Requirement: Slider and numeric text-size controls stay mapped
The text-size control SHALL expose a slider and a numeric field with minus/plus stepper buttons bound to the same whole-percentage value. Changing either MUST update the other immediately. The numeric field MUST accept whole numbers within 80–140, clamp out-of-range commits to 80 or 140, and revert non-numeric input to the last valid value.

#### Scenario: Slider updates numeric field
- **WHEN** the user drags the slider to 112%
- **THEN** the numeric field shows 112 and the app and preview use 112%

#### Scenario: Numeric input moves slider
- **WHEN** the user enters 95 in the numeric field and confirms
- **THEN** the slider moves to 95 and the app and preview update to 95%

#### Scenario: Out-of-range and invalid numeric input
- **WHEN** the user commits 200, 50 or non-numeric text
- **THEN** 200 clamps to 140, 50 clamps to 80, and non-numeric text reverts to the previous valid percentage

#### Scenario: Stepper buttons
- **WHEN** the user taps the minus or plus button
- **THEN** the percentage changes in 5% steps within 80–140 and both the slider and numeric field update

### Requirement: Global UI font selection
Settings → Appearance SHALL let users choose the app-wide UI font from `Inter` (default), `System Default`, `OpenMono` and `Commit Mono`. Choosing a font MUST update app UI typography and the live preview without restart and MUST persist across launches. Commit Mono MUST be bundled with its OFL licence.

#### Scenario: Choosing a UI font
- **WHEN** the user selects Commit Mono
- **THEN** app UI text using UI typography and the preview render with Commit Mono and the choice persists

#### Scenario: Choosing the system sans-serif
- **WHEN** the user selects System Default
- **THEN** app UI text uses Android's system sans-serif family

#### Scenario: Default UI font
- **WHEN** no UI font preference has been saved
- **THEN** UI text uses Inter

### Requirement: Global code font selection
Settings → Appearance SHALL let users choose a code font separately from the UI font: `OpenMono` (default), `System Monospace` and `Commit Mono`. It MUST apply to code blocks, inline code and tool or shell output and persist across launches.

#### Scenario: Choosing a code font
- **WHEN** the user selects Commit Mono as the code font
- **THEN** markdown code blocks, inline code and tool or shell output render with Commit Mono and the preview updates

#### Scenario: UI and code fonts are independent
- **WHEN** the user changes the UI font while leaving the code font unchanged
- **THEN** code and tool output keep rendering with their previous code-font choice

#### Scenario: Default code font
- **WHEN** no code font preference has been saved
- **THEN** code and tool output use OpenMono

### Requirement: Live appearance preview
Settings → Appearance SHALL show a live preview containing a user message, an assistant reply and a code block. The preview MUST use the current theme, color mode, UI font, code font and text size, update immediately when any of those changes, and expose an accessible description of the preview and its key values.

#### Scenario: Preview follows theme and mode
- **WHEN** the user changes the theme or color mode
- **THEN** the preview card immediately renders with the selected theme and mode

#### Scenario: Preview follows fonts and size
- **WHEN** the user changes text size, UI font or code font
- **THEN** the preview card immediately shows the new type scale and font families

### Requirement: Reduce Motion override
Settings → Appearance SHALL provide Reduce Motion choices `System` (default), `On` and `Off`. The effective value MUST follow Android's system setting for System, be enabled for On and disabled for Off, apply app-wide to motion decisions, and persist across launches.

#### Scenario: Forcing reduced motion on
- **WHEN** the user selects On while Android's system reduce-motion setting is off
- **THEN** app motion runs with reduce-motion behavior

#### Scenario: Forcing reduced motion off
- **WHEN** the user selects Off while Android's system reduce-motion setting is on
- **THEN** app motion follows the normal motion path

#### Scenario: Following the system and persisting
- **WHEN** the user leaves Reduce Motion on System or changes the choice and relaunches
- **THEN** the effective value matches the system setting for System and the saved choice is restored after relaunch

### Requirement: Appearance sections and reset defaults
Settings → Appearance SHALL group controls into Appearance (Mode, Theme), Text (preview, text size, UI font, code font) and Motion (Reduce Motion, Reset Appearance to Defaults). Reset Appearance to Defaults MUST restore Theme `OpenCode`, Mode `System`, text size 100%, UI font `Inter`, code font `OpenMono` and Reduce Motion `System` without changing unrelated settings.

#### Scenario: Resetting appearance
- **WHEN** the user activates Reset Appearance to Defaults
- **THEN** all appearance preferences return to their defaults and the preview updates

#### Scenario: Reset leaves other settings untouched
- **WHEN** the user resets appearance after changing Sessions or transcript settings
- **THEN** those unrelated settings keep their values

### Requirement: Appearance controls are accessible and responsive
Every Appearance control SHALL have a touch target of at least 48 dp and an accessibility label and state describing its current value. The page MUST remain usable on phones and on a 1280 × 800 dp tablet in landscape without clipped controls or overlapping text.

#### Scenario: Screen reader reads current values
- **WHEN** a screen reader focuses the text-size slider, numeric field, font rows or Reduce Motion row
- **THEN** it announces the control's role, label and current value

#### Scenario: Tablet landscape layout
- **WHEN** the Appearance page is shown at 1280 × 800 dp in landscape
- **THEN** sections, preview, sliders, fields and dialogs fit without clipping or overlapping text
