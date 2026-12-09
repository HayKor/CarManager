# Code Review: Batch Delete Service Records (`feat/057-batch-delete-records` vs `origin/main`)

**Date:** 2026-12-09  
**Scope:** 12 modified files and 9 new files comparing `feat/057-batch-delete-records` against `origin/main`.

## Summary

Overall the architecture and layering are very clean: atomic chunked deletion in `ServiceRecordDao` (500-ID chunks, FTS-safe), a pure `DeleteServiceRecordsUseCase` in `core/domain`, a dedicated child `RecordSelectionComponent` with a pure `RecordSelectionReducer`, and strong unit + in-memory Room/FTS test coverage across all layers.

There is one high-severity state/UI bug during deletion, plus medium and low findings around accessibility semantics, main-thread I/O, and animation recomposition.

---

## Findings

### 1. High — Top bar exits selection mode and re-enables Back/Edit/Delete mid-deletion

- `feature/car/src/component/selection/RecordSelectionContract.kt` (lines 65–73)
- `feature/car/src/component/selection/DefaultRecordSelectionComponent.kt` (lines 46–50)
- `feature/car/src/ui/CarScreen.kt` (lines 169–290)

**What happens:** When `deleteSelected()` runs, `deleteState` becomes `DeleteRecordsState.Deleting`. As soon as `recordRepository.deleteAll(ids)` commits in Room — *before* `photoRepository.delete(...)` and `scheduler.requestImmediateCheck()` finish — `observeByCar` emits the updated list without the deleted IDs. `DefaultCarComponent` updates `availableRecordIds`, which dispatches `PrunedToAvailable`. The reducer empties `selectedIds` while keeping `deleteState = Deleting`.

At that moment `selectionState.isSelectionMode` (`selectedIds.isNotEmpty()`) becomes `false` while `isDeleting` is still `true`:
- `CarContent` accounts for this on the FAB (`!selectionState.isSelectionMode && !selectionState.isDeleting` at `feature/car/src/ui/CarScreen.kt` line 117), but `CarTopBar` only checks `selectionState.isSelectionMode`.
- Mid-delete, `CarTopBar` flashes back to normal mode (car title, default container color) and exposes enabled Back (`CarIntent.BackClicked`), Edit, and Overflow (Reminder Rules / Delete Car) actions.
- Tapping the top-bar Back icon bypasses `backCallback` (which intentionally blocks back while `isDeleting`), popping `CarComponent` and cancelling `scope` before photo cleanup / reminder rescheduling completes.

**Suggestion:** In `RecordSelectionReducer.reduce`, keep `selectedIds` untouched on `PrunedToAvailable` while `state.deleteState == DeleteRecordsState.Deleting` (so `isSelectionMode` and `selectedCount` stay consistent until `DeleteSucceeded` clears both atomically; on `Failure`, re-prune against the latest `availableRecordIds`). Also consider gating `CarTopBar` on `selectionState.isSelectionMode || selectionState.isDeleting` defensively.

---

### 2. Medium — `CmNavRow` / `ServiceRecordRow` exposes toggleable (`checked`) semantics outside selection mode

- `core/design-system/src/CmListRows.kt` (lines 80–110)
- `core/ui/src/ServiceRecordRow.kt` (lines 48–71)

**What happens:** `CarScreen` always calls the selectable `ServiceRecordRow` overload (`feature/car/src/ui/CarScreen.kt` lines 518–529), which unconditionally delegates to `CmNavRow(selected = ...)` -> `SegmentedListItem(checked = selected, onCheckedChange = { onClick() }, ...)`.
- When `isSelectionMode == false`, every service record row still carries Material3 toggleable (`ToggleableState.Off`) semantics for accessibility services, even though tapping navigates to the Service Editor.
- `onLongClickLabel = stringResource(Res.string.selection_select_record)` is also attached even when `selected == true` (where long-clicking is a no-op).

**Suggestion:** Material3 `1.5.0-beta02` already supports `onLongClick` and `onLongClickLabel` on the plain clickable `SegmentedListItem(onClick = ..., onLongClick = ...)` overload (as well as `SegmentedListItem(selected = ..., onClick = ...)`). Expose `onLongClick`/`onLongClickLabel` on the clickable `CmNavRow` overload and only use the checkable/selectable variant when `isSelectionMode` is `true` (and omit `onLongClickLabel` when `selected` is already `true`).

---

### 3. Medium — Batch photo file deletion runs on the main thread

- `core/domain/src/usecase/DeleteServiceRecordsUseCase.kt` (lines 26–28)
- `feature/car/src/component/selection/DefaultRecordSelectionComponent.kt` (lines 29–30)
- `core/data/src/repository/DefaultPhotoRepository.kt` (lines 42–49)

**What happens:** `DefaultRecordSelectionComponent` launches `deleteServiceRecords(ids)` on `createComponentScope()` (`Dispatchers.Main.immediate`). After `recordRepository.deleteAll(ids)` returns from Room's IO dispatcher, execution resumes on the main thread and calls `photoRepository.delete(result.data)`. `DefaultPhotoRepository.delete` executes synchronous `File(...).delete()` in a loop without switching to `Dispatchers.IO`. While negligible for a single record, batch-deleting many records with photos performs blocking disk I/O on the UI thread.

**Suggestion:** Wrap `DefaultPhotoRepository.delete` in `withContext(Dispatchers.IO)`.

---

### 4. Low — `ServiceAvatar` recomposes on every frame of the flip animation

- `core/ui/src/ServiceRecordRow.kt` (lines 106–145)

**What happens:** `val rotation by animateFloatAsState(...)` is read directly during composition (`val showCheckmark = rotation > 90f`), causing `ServiceAvatar` to recompose every frame while animating.

**Suggestion:** Keep `val rotationState = animateFloatAsState(...)`, derive `val showCheckmark by remember { derivedStateOf { rotationState.value > 90f } }`, and read `rotationState.value` inside `Modifier.graphicsLayer { rotationY = rotationState.value }` so recomposition happens only once at the 90° midpoint.

---

### 5. Low — Minor polish

- **Pluralization (`core/ui/src/DeleteRecordsDialog.kt` lines 25–34, `core/resources/composeResources/values/strings.xml` lines 183–186):** Using `if (selectedCount == 1)` works for English, but `<plurals>` + `pluralStringResource` would avoid rework if languages with multiple plural categories (e.g., Russian) are added.
- **Non-record actions during selection/deletion (`feature/car/src/ui/CarScreen.kt` lines 328–352):** `CarSummaryCard` (mileage edit) and `remindersDetails` ("Edit rules", snooze) remain clickable during selection mode and while `isDeleting` is true; tapping "Edit rules" while deleting could navigate away mid-delete.

---

## Verification Note

`./kotlin check` could not run inside this environment's sandbox because Amper attempts to create `/home/arthur/.android` on a read-only filesystem. Everything else was verified by static inspection; please run `./kotlin check` locally before committing.
