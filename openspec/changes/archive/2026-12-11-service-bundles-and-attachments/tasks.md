# Tasks

## 1. Domain Models, Policies, and Use Cases (`core/domain`)

- [x] 1.1 Add `ServiceBundleId` and `AttachmentId` value-class IDs, `Attachment`, `AttachmentKind`, `ServiceBundle`, `ServiceBundleDraft`, `ServiceBundleItemDraft`, `ServiceBundleDetails`, `BundleEditorMode`, and `ServiceTimelineItem` in `core/domain`, and update `ServiceRecord` (`bundleId: ServiceBundleId?`, removing `photoUri`) and `ServiceRecordDetails` (`attachments: List<Attachment>`). Verify `./kotlin build -m core/domain` compiles.
- [x] 1.2 Add `AttachmentPolicy` with default `UnlimitedAttachmentPolicy` (`@ContributesBinding(AppScope::class)`), `ServiceBundleRepository`, and `AttachmentRepository` interfaces, plus updated `ServiceRecordRepository` / `CarRepository` contracts. Verify `./kotlin build -m core/domain` compiles.
- [x] 1.3 Implement `ServiceBundleDraftParser`, `SaveServiceBundleUseCase` (reusing chronological mileage validation with `excludeBundleId` and `MileageResolution`), `DeleteServiceBundleUseCase`, `ObserveCarTimelineUseCase`, and update `DeleteServiceRecordsUseCase` and `DeleteCarUseCase` for attachment cleanup. Add unit tests with repository fakes in `app/test` covering itemized vs. `totalPriceOverride` validation, mileage bounds excluding sibling items, and file cleanup on delete.

## 2. Database Schema, Migration v3 -> v4, and Repositories (`core/data`)

- [x] 2.1 Add `ServiceBundleEntity`, `ServiceBundleFtsEntity` (`bundles_fts`), `AttachmentEntity` (exclusive parent `CHECK` constraint), and update `ServiceRecordEntity` (`bundleId` FK, drop `photoUri`) and `AppDatabase` (`version = 4`). Verify `./kotlin build -m core/data` compiles and exported schema `4.json` is generated.
- [x] 2.2 Implement `MIGRATION_3_4` in `Migrations.kt` (creating `service_bundles`, `bundles_fts` + triggers, `attachments`, migrating `service_records.photoUri` rows into `attachments`, rebuilding `service_records` cleanly with `records_fts` triggers rebuilt) and register it in `DatabaseModule`. Add `Migration3To4Test` in `app-debug/test` verifying populated v3 records with and without `photoUri` migrate losslessly and FTS search still matches.
- [x] 2.3 Implement `ServiceBundleDao`, `AttachmentDao`, updated `ServiceRecordDao` (with `excludeBundleId` in `mileageBounds`/`latestDate`), updated `CarDao` (`deleteCarCollectingAttachments` and FTS search including `bundles_fts`), `DefaultServiceBundleRepository`, `DefaultAttachmentRepository`, and updated `DefaultSearchRepository`. Add Room/FTS JVM tests in `app-debug/test` covering bundle save/reconcile, cascade delete + attachment path collection, and bundle FTS5 search.

## 3. Shared UI Components and Resources (`core/ui`, `core/resources`)

- [x] 3.1 Add localized strings in `core/resources/composeResources/values/strings.xml` for bundle creation/editing, lump-sum total override, multi-attachment actions (add photo, add PDF, remove, missing PDF viewer error), and batch deletion of mixed timeline items. Verify `./kotlin build -m core/resources` succeeds.
- [x] 3.2 Add shared stateless `AttachmentStrip` and `ServiceBundleCard` composables (with Compose `@Preview`s using `AppTheme`) in `core/ui`. Verify `./kotlin build -m core/ui` compiles.

## 4. Service Editor Multi-Attachment Upgrade (`feature/serviceEditor`)

- [x] 4.1 Update `ServiceEditorContract`, `ServiceEditorReducer`, `DefaultServiceEditorComponent`, and `ServiceEditorScreen` to use `List<Attachment>` via `AttachmentRepository` and `AttachmentPolicy`, preserving newly imported file cleanup on cancel and removed-file cleanup after save commit. Update existing `ServiceEditor` unit tests in `app/test` and verify they pass.

## 5. Bundle Editor Feature Module (`feature/bundleEditor`)

- [x] 5.1 Scaffold `feature/bundleEditor/module.yaml` following the feature template and register `:feature/bundleEditor` in `project.yaml` and `app/module.yaml`. Verify `./kotlin show modules` lists `bundleEditor`.
- [x] 5.2 Implement `BundleEditorContract` (including `BundleEditorReducer`), `BundleEditorComponent`, `DefaultBundleEditorComponent` (with `BackCallback`, `isExitHandled`, and orphan attachment cleanup), and stateless `BundleEditorScreen` (with itemized vs. lump-sum toggle, dynamic item rows with per-item category/`nextDue` overrides, and `AttachmentStrip`). Add reducer and component unit tests in `app/test` and verify they pass.

## 6. Car Timeline, Batch Deletion, and Search Integration (`feature/car`, `feature/search`)

- [x] 6.1 Update `CarContract`, `DefaultCarComponent`, `RecordSelectionComponent`, and `CarScreen` to render `ServiceTimelineItem` (`SingleRecord` and collapsible `Bundle` cards), provide create Record / create Bundle actions, and support batch selection/deletion of mixed standalone records and bundles. Update `Car` and `RecordSelection` unit tests in `app/test` and verify they pass.
- [x] 6.2 Update `SearchContract`, `DefaultSearchComponent`, and `SearchScreen` to display matching bundles alongside standalone records and navigate to `BundleEditor` when a bundle result is tapped. Update `Search` unit tests in `app/test` and verify they pass.

## 7. App Navigation, Multi-Image Viewer, and PDF `FileProvider` (`app`)

- [x] 7.1 Update `RootComponent` / `DefaultRootComponent` / `RootContent` with `Config.BundleEditor(mode: BundleEditorMode)` and multi-image `Config.PhotoViewer(paths: List<String>, initialIndex: Int)`, and upgrade `PhotoViewerScreen` to swipe across images with `HorizontalPager` and save individual images to gallery. Verify `./kotlin build -m app-debug` compiles.
- [x] 7.2 Configure `androidx.core.content.FileProvider` (`file_paths.xml` exposing `filesDir/photo` and `filesDir/attachments`) and implement external PDF opening with `ActivityNotFoundException` handling and user-facing toast event. Verify manual launch on an emulator or device opens both an image in `PhotoViewer` and a PDF via `FileProvider`.

## 8. Final Integration Verification

- [x] 8.1 Run `./kotlin check` (all unit tests, Room/FTS tests, and `ktlintCheck`) and confirm zero errors or formatting violations.
