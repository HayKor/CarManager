# Design

## Context

See `proposal.md` for motivation and `specs/service-bundles/spec.md` and `specs/record-attachments/spec.md` for behavior contracts.

Current state in the codebase:
- `AppDatabase` (`core/data/src/local/AppDatabase.kt`) is at schema `version = 3` (`exportSchema = true`).
- `ServiceRecordEntity` stores `categoryId`, `price`, `note`, `photoUri`, `date`, `atMileage`, `nextDueKm`, `nextDueDate`, and has FTS5 content-sync triggers into `records_fts` (added in `MIGRATION_1_2`).
- `DefaultPhotoRepository` copies images into app-private `filesDir/photo/<uuid>.<ext>` and exposes `save`, `delete`, and `saveToGallery`. `DeleteCarUseCase` currently has a `TODO` and does not delete record attachment files before cascading `DELETE FROM cars`.
- `ReminderCalculator` computes per-category reminders from `ServiceRecord` anchors (`anchorOf`, `nextDueKm`, `nextDueDate`) and estimates daily mileage from `ServiceRecord` odometer points.
- `CarDao.searchCarsAndRecords` joins `cars`, `service_records`, and `service_categories` with FTS5 matches on `cars_fts` and `records_fts`.

## Goals / Non-Goals

**Goals:**
- Model grouped service visits (`ServiceBundle`) cleanly on top of `ServiceRecord` so per-category reminder anchoring, mileage estimation, and chronological mileage ordering continue to work with minimal disruption.
- Replace `ServiceRecord.photoUri` with first-class ordered `Attachment` rows supporting multiple images and PDFs for both standalone records and bundles.
- Provide a lossless Room3 migration `MIGRATION_3_4` (`version = 3 -> 4`) including FTS5 trigger rebuild safety.
- Establish clean module and component boundaries (`feature/bundleEditor`, shared `AttachmentStrip` in `core/ui`, `AttachmentPolicy` DI seam, `FileProvider` PDF opener).

**Non-Goals:**
- Reusable Bundle Presets (`bundle-presets` in Phase 2).
- Paywall UI or RuStore billing integration (`rustore-pro-paywall` in Phase 1 later).
- ZIP backup/restore, Cost Analytics, PDF/Excel export, cloud sync, or OCR.

## Decisions

### 1. Bundle Data Model: `service_bundles` + Nullable `service_records.bundleId`
- **Decision**: Keep every line item inside a Bundle as a normal `ServiceRecord` row with a nullable foreign key `bundleId` referencing `service_bundles(id) ON DELETE CASCADE`, rather than creating a separate `bundle_items` table.
- **Rationale**:
  - `ReminderCalculator`, `ReminderLogEntity.anchorRecordId`, and `ServiceRecordDao.mileageBounds` / `latestDate` already operate over `service_records`. Keeping bundled items as `ServiceRecord` rows means per-category reminder rules, `nextDueKm`/`nextDueDate`, and mileage estimation work out of the box.
  - Shared bundle fields (`carId`, `date`, `atMileage`) are stored on `service_bundles` and mirrored onto each child `ServiceRecord` atomically inside `ServiceBundleDao`'s `@Transaction` save method.
- **Alternatives Considered**: Separate `bundle_items` table -> rejected because it would force every reminder query, anchor FK, and mileage-bounds calculation to union two tables.

### 2. Bundle Pricing: Itemized Sum vs. `totalPriceOverride`
- **Decision**: `ServiceBundle` has `totalPriceOverride: Long?`. When `null`, the visit total is the sum of non-null child `ServiceRecord.price` values (or `null` if all item prices are `null`). When non-null, `totalPriceOverride` is the canonical visit total (and item prices may remain `null` or informational).
- **Rationale**: Drivers often receive a single lump-sum bill (e.g., "15,000 RUB за ТО") without per-filter breakdown, while others enter itemized prices. Making `totalPriceOverride` explicit prevents double-counting in future Cost Analytics and PDF/Excel exports.

### 3. Unified Attachments Table with Exclusive Parent Check
- **Decision**: Introduce `attachments` table with nullable `recordId` (`ON DELETE CASCADE` -> `service_records`) and nullable `bundleId` (`ON DELETE CASCADE` -> `service_bundles`), indices on both columns, `sortOrder`, `mimeType`, `displayName`, `sizeBytes`, `relativePath`, `createdAt`, plus a SQLite `CHECK` constraint:
  `((recordId IS NOT NULL AND bundleId IS NULL) OR (recordId IS NULL AND bundleId IS NOT NULL))`.
- **Alternative Considered**: Two join tables (`record_attachments`, `bundle_attachments`) -> unnecessary indirection since an attachment never has multiple parents.
- **Storage Layout**: Keep existing migrated `photo/<uuid>.<ext>` relative paths untouched on disk; store newly imported attachments (images and PDFs) under `filesDir/attachments/<uuid>.<ext>`. `AttachmentRepository` resolves any stored relative path directly against `filesDir`, so both legacy `photo/...` and new `attachments/...` paths work uniformly.
- **Car photo**: `Car.photoUri` stays as-is on `cars` because cars only hold a single cover photo.

### 4. Room3 Migration `MIGRATION_3_4` and FTS5 Safety
- **Decision**: Rebuild `service_records` cleanly inside `MIGRATION_3_4` while migrating `photoUri` into `attachments` and adding `service_bundles` + `bundles_fts`:
  1. Create `service_bundles` and `bundles_fts` (`USING FTS5(title, note, tokenize='unicode61', content='service_bundles')`) with its 4 content-sync triggers (`BEFORE UPDATE`, `BEFORE DELETE`, `AFTER UPDATE`, `AFTER INSERT`).
  2. Create `attachments` with indexes and exclusive-parent `CHECK` constraint.
  3. Insert into `attachments` from `SELECT id, photoUri, createdAt FROM service_records WHERE photoUri IS NOT NULL`, generating stable UUID-formatted IDs and inferring `mimeType` from file extension (defaulting to `image/jpeg`), `sortOrder = 0`.
  4. Drop the 4 `records_fts` triggers on `service_records`, create `service_records_new` (adding `bundleId TEXT REFERENCES service_bundles(id) ON DELETE CASCADE` and omitting `photoUri`), copy rows with `bundleId = NULL`, drop `service_records`, rename `service_records_new` -> `service_records`, recreate indexes (`carId`, `categoryId`, `bundleId`), recreate the 4 `records_fts` triggers, and run `INSERT INTO records_fts(records_fts) VALUES('rebuild')`.
- **Rationale**: Dropping and recreating `records_fts` triggers around a SQLite table rebuild guarantees FTS5 rowid alignment and removes the deprecated `photoUri` column cleanly.

### 5. Mileage Validation & Car Odometer Sync for Bundles
- **Decision**: Generalize `ServiceRecordDao.mileageBounds(carId, date, excludeRecordId, excludeBundleId)` and `latestDate(carId, excludeRecordId, excludeBundleId)` so editing a bundle ignores all child records currently in `excludeBundleId`.
- **Save flow**: `SaveServiceBundleUseCase` mirrors `SaveServiceRecordUseCase` (`MileageResolution.ASK | UPDATE_CAR | KEEP_CAR`) and writes the bundle, child records, attachments, and optional car odometer update in one `@Transaction` in `ServiceBundleDao`, then invokes `ReminderScheduler.requestImmediateCheck()`.

### 6. Orphan File Cleanup Lifecycle
- **Decision**:
  - Editor components track `newlyImportedPaths: Set<String>` created during the editing session.
  - On cancel / back discard (`exit()`), delete all `newlyImportedPaths` best-effort (`AttachmentRepository.delete(...)`).
  - On successful save, compute `removedPaths = initialAttachmentPaths - persistedAttachmentPaths` and delete `removedPaths` only after the DB transaction returns `DataResult.Success`.
  - On delete (`DeleteServiceRecordsUseCase`, `DeleteServiceBundleUseCase`, `DeleteCarUseCase`), DAO `@Transaction` methods collect all affected `relativePath`s (and `Car.photoUri` for car delete) *before* executing `DELETE`, then delete local files best-effort after commit.

### 7. Feature & UI Architecture
- **New module `feature/bundleEditor`**: Follows the standard feature `module.yaml` (`kmp/lib`, `platforms: [android]`, Decompose + Compose + Metro + ktlint), registered in `project.yaml` and `app/module.yaml`. Implements `BundleEditorContract` (with `BundleEditorState`, `BundleEditorIntent`, `BundleEditorEvent`, `BundleEditorMutation`, pure `BundleEditorReducer`), `BundleEditorComponent`, `DefaultBundleEditorComponent`, and stateless `BundleEditorScreen` / `BundleEditorContent`.
- **Shared `AttachmentStrip` in `core/ui`**: Reusable stateless composable displaying ordered image thumbnails and PDF chips, add buttons (gallery image picker / FileKit PDF picker), remove action, and policy-limit disabled/message hook. Used by both `ServiceEditorScreen` and `BundleEditorScreen`.
- **`CarScreen` & Selection (`feature/car`)**:
  - `ObserveCarTimelineUseCase` combines standalone records (`bundleId == null`) and bundles into `List<ServiceTimelineItem>` (`SingleRecord` | `Bundle`) sorted by `date DESC, createdAt DESC`.
  - Bundle cards display title (or fallback category summary), date, mileage, canonical total cost, attachment badge/count, and expandable/collapsible child items.
  - `RecordSelectionComponent` tracks `TimelineSelectionKey` (`Record(ServiceRecordId)` | `Bundle(ServiceBundleId)`) so batch delete handles mixed selections atomically.
- **Search (`feature/search` & `core/data`)**:
  - Extend `CarSearchResult` (or add matched bundles alongside standalone matched records) and query `bundles_fts` alongside `cars_fts` and `records_fts`, honoring `SearchFilters` (`carIds`, `categories` matching any child record's category, `period` matching bundle `date`).
- **Viewers & `FileProvider` (`app`)**:
  - `RootComponent.Config.PhotoViewer` accepts `paths: List<String>` and `initialIndex: Int`; `PhotoViewerScreen` uses `HorizontalPager` with per-page save-to-gallery.
  - Add `androidx.core.content.FileProvider` in Android manifest + `res/xml/file_paths.xml` exposing `filesDir/photo` and `filesDir/attachments` for launching `Intent.ACTION_VIEW` (`application/pdf`, `FLAG_GRANT_READ_URI_PERMISSION`), wrapped in `try/catch (ActivityNotFoundException)` emitting a user-visible event.
- **Policy Seam (`core/domain`)**:
  - Define `AttachmentPolicy` (`maxCount: Int?`, `allowedKinds: Set<AttachmentKind>`) with `UnlimitedAttachmentPolicy` bound via `@ContributesBinding(AppScope::class)`. Future `rustore-pro-paywall` replaces or overrides this binding without touching editors.

## Risks / Trade-offs

- **Risk**: `MIGRATION_3_4` table rebuild with FTS5 triggers could fail or desync `records_fts` rowids on existing user databases.
  → **Mitigation**: Explicitly drop and recreate `records_fts` triggers, run `rebuild`, and verify with a dedicated `Migration3To4Test` in `app-debug/test` covering populated v3 rows with and without `photoUri`.
- **Risk**: Editing a bundle that already has 3 items and changing 1 category or deleting 1 item leaves stale `reminder_logs` if not handled cleanly.
  → **Mitigation**: Reconcile child `ServiceRecord` IDs stably where kept (preserve existing `ServiceRecordId` for kept items, delete removed ones so `ON DELETE CASCADE` cleans `reminder_logs.anchorRecordId`), and trigger `ReminderScheduler.requestImmediateCheck()` after commit.
- **Risk**: Device lacks an installed PDF viewer app when opening a PDF attachment.
  → **Mitigation**: Catch `ActivityNotFoundException` in the platform opener and emit a one-shot `Event` mapped to a localized `strings.xml` message.
- **Risk**: Reordering or adding many large photos/PDFs copies files eagerly on pick.
  → **Mitigation**: Copy into `filesDir/attachments/` on pick via `Dispatchers.IO` with an `isImporting` busy state, track `newlyImportedPaths` for cleanup on cancel, and clean removed files post-save.
