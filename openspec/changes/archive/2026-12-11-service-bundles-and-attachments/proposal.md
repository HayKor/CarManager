# Proposal

## Why

Currently a `ServiceRecord` supports only a single service category and at most one `photoUri`, which forces drivers to either lump multi-item maintenance visits (such as oil, filters, and brake pads from one shop trip) into a single category or re-enter date, mileage, and attachments multiple times. Establishing **Service Bundles** and multi-attachment support (images and PDFs) now locks down the core local data model before defining v1.0 ZIP backup/restore, Cost Analytics, and PDF/Excel export.

## What Changes

- Introduce **Service Bundles** (`ServiceBundle`): a grouped service visit associating one or more `ServiceRecord`s under a shared `carId`, `date`, `atMileage`, optional `title`, optional `note`, and optional `totalPriceOverride` (supporting either itemized per-record prices or a single lump-sum visit total). Standalone `ServiceRecord`s (`bundleId == null`) remain supported.
- **BREAKING**: Replace single `ServiceRecord.photoUri` with first-class **Attachments** (`Attachment`) supporting multiple images and PDF documents owned by either a standalone `ServiceRecord` or a `ServiceBundle` (`Car.photoUri` remains unchanged).
- Add Room3 schema migration v3 -> v4 (`MIGRATION_3_4`) creating `service_bundles`, `bundles_fts`, and `attachments`, adding `service_records.bundleId`, and losslessly migrating existing non-null `service_records.photoUri` values into `attachments`.
- Add a new `feature/bundleEditor` module for creating and editing Bundles, update `feature/serviceEditor` for multi-attachments, update `feature/car` timeline and batch selection to display and delete unified timeline items (standalone records and Bundles), update `feature/search` to index and match Bundle titles and notes, and update `PhotoViewer` for multi-image swiping plus external PDF viewing via `FileProvider`.
- Fix attachment file cleanup across `DeleteServiceRecordsUseCase`, `DeleteServiceBundleUseCase`, and `DeleteCarUseCase` so deleting records, bundles, or cars removes associated local files without leaking storage.
- Out of scope: reusable Bundle **Presets** (Phase 2), RuStore billing/paywall UI (Phase 1 later; this change only adds an injectable default-unlimited `AttachmentPolicy` seam), ZIP backup/restore, Cost Analytics, PDF/Excel export, cloud sync, and OCR.

## Capabilities

### New Capabilities
- `service-bundles`: Creating, editing, viewing, searching, and deleting grouped service visits with itemized or lump-sum pricing while preserving per-category reminder anchoring and chronological mileage validation.
- `record-attachments`: Attaching, migrating, viewing, saving, opening (images and PDFs), and cleaning up multiple ordered attachments on standalone service records and service bundles, with an injectable attachment limit policy seam.

### Modified Capabilities

## Impact

- `core/domain`: New IDs (`ServiceBundleId`, `AttachmentId`), models (`ServiceBundle`, `ServiceBundleDraft`, `ServiceBundleDetails`, `ServiceTimelineItem`, `Attachment`, `AttachmentKind`), `AttachmentPolicy` seam, updated `ServiceRecord` and `ServiceRecordDetails`, `ServiceBundleRepository`, `AttachmentRepository`, and use cases (`SaveServiceBundleUseCase`, `DeleteServiceBundleUseCase`, `ObserveCarTimelineUseCase`, updated `DeleteServiceRecordsUseCase`, updated `DeleteCarUseCase`).
- `core/data`: `AppDatabase` version 4, `MIGRATION_3_4`, new entities/DAOs/FTS5 (`service_bundles`, `bundles_fts`, `attachments`), updated `ServiceRecordDao`, `CarDao`, and search queries.
- `core/ui` & `core/resources`: Shared `AttachmentStrip` component, bundle card components, and localized strings in `core/resources/composeResources/values/strings.xml`.
- `feature/bundleEditor` (new module in `project.yaml` & `app/module.yaml`), `feature/serviceEditor`, `feature/car`, `feature/search`.
- `app`: Root navigation routes (`BundleEditor`, updated `PhotoViewer`), `FileProvider` manifest/paths configuration for external PDF opening, and Metro bindings.
- `app/test` & `app-debug/test`: Unit tests for use cases/reducers/components and Room `Migration3To4Test` / FTS tests.
