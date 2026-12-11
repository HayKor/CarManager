# Karyto — UI Design System & Conventions

Reference guide for building and modifying Compose UI in Karyto.

---

## 1. Core Principles

- **Material 3 Expressive:** All screens and `@Preview` composables MUST be wrapped in `AppTheme` (`MaterialExpressiveTheme` + `MotionScheme.expressive()`).
- **Design System First:** Prefer primitives from `core/design-system` and `core/ui` over raw Material 3 widgets.
- **No Hardcoded Strings:** All user-visible strings belong in `core/resources/composeResources/values/strings.xml` and are loaded via `stringResource(Res.string.*)` or `getString(...)`.
- **Icons:** Use Compose vector drawables (`painterResource(Res.drawable.*)`) from `core/resources`, never `material-icons`.

---

## 2. Surface & Elevation Hierarchy

| Layer | Surface / Color Role | Usage |
| --- | --- | --- |
| Screen canvas | `surface` / `background` | Top-level Scaffold background |
| Grouped list rows & cards | `surfaceContainerHigh` | `CmNavRow`, `CmChoiceRow`, `CarCard`, `ServiceRecordRow` separated by `CmSegmentedGap` |
| Editor form sections | `surfaceContainer` | `CmFormSection` containers (`MaterialTheme.shapes.extraLarge`, `padding(spacing.md)`, `spacedBy(spacing.sm)`), preceded by `CmSectionHeader` |
| Nested controls | `surfaceContainer` inside `surfaceContainerHigh` (or vice versa) | Inactive `ToggleButton`s inside `CmChoiceRow`, tappable summary rows inside `CmExpandableSection` |
| Primary summary hero | `primaryContainer` / `onPrimaryContainer` | `CarSummaryCard` |
| Callout / note card | `tertiaryContainer` / `onTertiaryContainer` | `CarNoteCard` |
| Semantic status chips | `reminderLevelColors(level)` | `ReminderStatusChip` |

**Rules:**
- **Never** place `HorizontalDivider` between segmented rows or cards. Use `CmSegmentedColumn` or `CmSegmentedGap` (`ListItemDefaults.SegmentedGap`) with segmented `ListItemShapes`.

---

## 3. Shapes, Spacing & Component Matrix

### Spacing Tokens
Always read `val spacing = LocalSpacing.current` in composables for paddings, gaps, and spacers:
- `default` (`0.dp`), `xxs` (`4.dp`), `xs` (`8.dp`), `sm` (`12.dp`), `md` (`16.dp`), `lg` (`20.dp`), `xl` (`24.dp`), `xxl` (`32.dp`).
- Component dimensions, strokes, radii, and icon sizes (e.g., `52.dp`, `20.dp`, `2.dp`) stay literal.

### Use X, Not Y

| Need | Use | Do Not Use |
| --- | --- | --- |
| Non-lazy grouped rows / stacked cards | `CmSegmentedColumn` | Manual `cmSegmentedShape(index, count)` + `CmSegmentedGap` |
| Lazy grouped list items (`LazyColumn`) | `cmSegmentedShape(index, list.size)` (or `cmSegmentShape`) + `CmSegmentedGap` + stable `key` | Unshaped `Card`s or dividers |
| 2–4 mutually exclusive options | `CmChoiceRow` (connected `ToggleButton` group with `ButtonGroupDefaults.connected*ButtonShapes()`) | `RadioButton` rows or dropdowns |
| Multi-select / filter toggles | `CmFilterChip` | Custom toggle boxes |
| Primary / action buttons | Expressive `Button(shapes = ButtonDefaults.shapes(), ...)` | Legacy unshaped buttons without `ButtonDefaults.shapes()` |
| Empty-state CTA | `OutlinedButton` (or `TextButton` for `NotFound` back action) | Heavy filled primary CTA when secondary suffices |
| Secondary / dialog actions | `TextButton` (destructive confirm text tinted `MaterialTheme.colorScheme.error`) | Unstyled destructive buttons |
| Editable text inputs | `FormTextField` + `CmKeyboardOptions` / `digitsOnly()` | Raw `OutlinedTextField` / `TextField` or per-screen `KeyboardOptions` |
| Read-only dropdown pickers | `CmDropdownField` (domain wrapper: `CategoryPicker` in `core/ui`) | Duplicated `ExposedDropdownMenuBox` + `OutlinedTextField` |
| Date / range picking | `CmDatePickerField` (`CmDatePickerDialog` / `CmDateRangePickerDialog`) | Platform Android date dialogs or custom date field wrappers |
| Collapsible form panels | `CmExpandableSection` (domain wrapper: `NextDuePanel` in `core/ui`) | Hand-rolled rotating chevron + `AnimatedVisibility` |
| Selection-flippable list avatars | `CmFlippableAvatar` (`core/ui`) | Duplicated `rotationY` + checkmark flip boxes |
| Contextual action sheets | `CmActionSheet` | Hand-rolled `ModalBottomSheet` + `CmSegmentedColumn` |

---

## 4. Motion & Animation Rules (Mandatory)

- **Lazy Lists:** Every item inside a `LazyColumn` MUST apply `.cmAnimateItem()` (from `core/design-system/src/LazyItemAnimations.kt`) alongside a stable `key`.
- **Conditional UI Visibility:** Avoid abrupt `if (visible) { ... }` popping for expandable sections, inline banners, secondary controls, or FAB show/hide. Wrap them in `AnimatedVisibility` with at least a fade:
  - Vertical panels: use `CmMotion.ExpandVertical` (`expandVertically(expandFrom = Alignment.Top) + fadeIn()`) and `CmMotion.CollapseVertical` (`shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()`).
  - Rotating chevrons: use `CmRotatingChevron` (`CmMotion.CHEVRON_COLLAPSED_DEGREES` / `CmMotion.CHEVRON_EXPANDED_DEGREES`).
  - Selection avatar flips: use `CmFlippableAvatar` (`CmMotion.AVATAR_FLIP_DEGREES` / `AVATAR_FLIP_MIDPOINT_DEGREES` / `AVATAR_FLIP_CAMERA_DISTANCE_FACTOR`).
  - Floating / inline controls: `fadeIn()` / `fadeOut()` (or scale + fade).
- **State-to-State Content Swaps** (e.g., Loading / Empty / List): Use `AnimatedContent` with `fadeIn(ScreenTransition.springSpec) togetherWith fadeOut(ScreenTransition.springSpec)` and a stable `contentKey`.
- **Expressive `MotionScheme` Specs:**
  - Spatial motion (rotation, expansion, flips, movement): `MaterialTheme.motionScheme.fastSpatialSpec()` or `defaultSpatialSpec()`.
  - Visual effects (color, alpha, tint): `MaterialTheme.motionScheme.fastEffectsSpec()` or `defaultEffectsSpec()`.
- **Shared Transitions & `LookaheadScope`:** Use `sharedBounds` / `sharedElement` + `aboveSharedElements(CmZIndex.FAB / SHARED)` + `transitionAnimation()`. Never animate layout `padding` inside `SharedTransitionLayout`; animate `Modifier.width` inside `BoxWithConstraints` instead (see `SearchBar.kt`).

---

## 5. Screen Anatomy & Layout Conventions

- **Standard horizontal screen margin:** `spacing.md` (`16.dp`).
- **Editor Screens** (`CarEditor`, `ServiceEditor`, `BundleEditor`):
  - `CmEditorTopAppBar` (`TopAppBarDefaults.pinnedScrollBehavior()`, `Res.drawable.chevron_left` back button, optional `Res.drawable.delete` icon action in edit mode).
  - Scrollable `Column` or `LazyColumn` structured with `CarContextSection`, `CmFormSection`, `CategoryPicker`, `CmDatePickerField`, `NextDuePanel`, and `AttachmentStrip` + `rememberAttachmentPickers` (keep `rememberAttachmentPickers` hoisted above `LazyColumn`).
  - **Sticky bottom Save bar** (`Scaffold.bottomBar`): `CmSaveBar` (`Surface(tonalElevation = 3.dp)` containing one full-width expressive `Button`, enabled when `!isBusy && isDirty`, showing a `20.dp` `CircularProgressIndicator` while busy).
  - Guard dirty back navigation with `UnsavedChangesDialog` and mileage mismatches with `MileageConflictDialog`.
- **Detail Screens** (`CarScreen`):
  - `MediumTopAppBar` with `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`, primary edit action + overflow `DropdownMenu` (`Res.drawable.more_vert`, destructive option tinted `MaterialTheme.colorScheme.error`).
  - Batch selection mode animates TopAppBar container colors (`fastEffectsSpec()`) to `surfaceContainerHighest` with `close` and `delete` actions.
- **Top-Level Tab Screens:**
  - `Garage` uses `TopAppBar` (`enterAlwaysScrollBehavior()`) + `SearchBar` + `FloatingActionButton`.
  - `Settings` uses `statusBarsPadding()` + scrollable `CmSectionHeader` and `CmSegmentedColumn` sections.
- **FAB Clearance:** Scrollable lists on screens with a FAB or `ExtendedFloatingActionButton` MUST ensure sufficient bottom `contentPadding` so the last row is never permanently obscured.

---

## 6. Modals: `AlertDialog` vs. `ModalBottomSheet` vs. Full Screen

Follow Google Material 3 guidelines when choosing a surface:

- **`AlertDialog`** — Urgent interruptions, explicit confirmations, or compact single-decision prompts:
  - Destructive confirmations (`DeleteDialog`, `DeleteRecordsDialog`)
  - Unsaved changes or data conflict resolution (`UnsavedChangesDialog`, mileage mismatch)
  - Single-field quick edit (`MileageEditDialog`) or short single-choice text list (`<= 5` plain options, e.g., `CurrencyPickerDialog`)
  - Date pickers (`CmDatePickerDialog`, `CmDateRangePickerDialog`)
- **`ModalBottomSheet`** — Lightweight, thumb-reachable contextual panels that keep underlying screen context visible:
  - Multi-option action pickers with icons/descriptions (e.g., choosing attachment source: Photo vs. PDF, or Create Record vs. Create Bundle)
  - Filter/sort panels combining multiple controls (chips, date ranges, toggles)
  - Rich or longer selection lists (`5+` items or items with subtitles/icons)
- **Full Decompose Screen** — Multi-field forms, deep browsing/editing flows, or any flow requiring independent back-stack retention and unsaved-changes protection.

---

## 7. States & Feedback Patterns

- **Loading:** For fast local Room reads, render `Unit` to avoid brief spinner flicker; for genuinely slow or blocking operations, use `CmCenteredLoading`.
- **Empty / NotFound:** Use `CmEmptyState` (centered `Column` with `padding(spacing.xxl)`, `titleLarge` message, optional `bodyMedium` description, and optional `OutlinedButton` / `TextButton` action).
- **Validation & One-Shot Events:**
  - Inline field validation errors belong in `FormTextField(error = ...)`; map `MileageOutOfSequence` via `MileageOutOfSequence.toUiMessage()`.
  - Transient errors (storage, delete, import, missing PDF viewer) flow via `Channel<Event>` + `ObserveAsEvents` to `Toast` (`getString(error.toUiText())`); never store transient events in `State`.

---

## 8. Previews & UI Review Checklist

Every screen and shared UI component SHOULD include `@Preview` composables wrapping `Content(fakeState, {})` inside `AppTheme` (never instantiate Decompose components or repositories in previews).

Before finishing any UI change, verify:
1. Segmented groups (`CmSegmentedColumn` or `cmSegmentedShape` + `CmSegmentedGap`) are used instead of dividers.
2. All layout spacing/padding uses `LocalSpacing.current`.
3. `LazyColumn` items use `.cmAnimateItem()` + stable `key`, and conditional UI uses `AnimatedVisibility` (with `CmMotion.ExpandVertical` / `CollapseVertical` or fade) / `AnimatedContent`.
4. Editors use `CmEditorTopAppBar`, `CmSaveBar`, `CmFormSection`, and `FormTextField`.
5. Zero hardcoded user-visible strings or `material-icons` imports exist.
