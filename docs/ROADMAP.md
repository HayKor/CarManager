# Karyto — Product Roadmap

## Product Vision & Target Audience

- **App name:** Karyto
- **Positioning:** Fast, clean, offline-first digital service book for personal car owners, enthusiasts, and family/friend helpers maintaining ~1–7 cars.
- **Target market:** Russia first (RuStore), then CIS.
- **Core principle:** Offline-first always. Room3 + SQLite + FTS5 remain the single local source of truth; cloud sync is an optional layer built later on top of the local data model.

---

## Domain Glossary

All Karyto domain terms are defined in [GLOSSARY.md](GLOSSARY.md).

---

## Monetization & Paywall Strategy

### Free Tier (Generous, High Trust)
- Up to **2 cars** in the garage
- Unlimited standalone service records, Bundles, custom categories, and basic Fuel entries
- Full FTS5 search + filters
- Full smart reminders (mileage/months rules, per-car overrides, daily mileage estimation)
- Full **local ZIP backup & restore** (always free so users trust putting years of history in Karyto)
- **1 photo** attachment per record/bundle

### Pro Tier — v1.0 (Annual subscription with 7–14 day free trial + Lifetime one-time unlock via RuStore)
- Unlimited cars (3+)
- Formatted **PDF & Excel** service history / resale dossier ("Сервисная книжка")
- **Cost & Ownership Analytics** (RUB/km, spend by category/year, upcoming maintenance budget forecast)
- Unlimited **multi-photo & PDF attachments** per record/bundle
- Home-screen Widget *(Phase 2)*

### Pro+ Cloud Tier — v2.0 (Monthly / Annual subscription once backend exists)
- Self-hosted **Ktor (RU) + PostgreSQL + S3** offline-first sync across Android & iOS
- **Receipt / Заказ-наряд OCR** (AI parsing into records/bundles)
- *Note:* v1.0 Lifetime Pro buyers retain all offline Pro features forever.

---

## Phased Roadmap

### Phase 1 — v1.0 Launch (Android, RuStore, Offline-First)
1. **`service-bundles-and-attachments`** — Multi-attachments (images + PDFs) and Service Bundles (foundation data model locked before export/analytics).
2. **`zip-backup-restore`** — Versioned JSON manifest (`backup.json` with `schemaVersion`) + `attachments/` directory inside `.zip`.
3. **`cost-analytics`** — Total spend, cost per km/mile, yearly/category breakdown, and upcoming spend forecast driven by `ReminderCalculator`.
4. **`pdf-excel-export`** — Clean PDF resale dossier (timeline + cost summary + receipts appendix) and XLSX spreadsheet export.
5. **`rustore-pro-paywall`** — 2-car Free limit, Pro feature gates, RuStore Annual (with free trial) + Lifetime purchase flow.

### Phase 2 — v1.1–v1.2 (Retention, Utility & iOS)
6. **`fuel-tracking`** — Lightweight per-car Fuel log (liters, price, full tank, L/100km) kept separate from the maintenance timeline while automatically feeding `MileagePoint`s into `ReminderCalculator` and TCO analytics.
7. **`car-parts-specs`** — Per-car "Артикулы и расходники" cheat sheet (oil spec & volume, OEM/aftermarket part numbers with 1-tap copy, tire/wiper/battery specs, 1-tap VIN/plate copy).
8. **`car-documents-reminders`** — Pure date-based reminders and storage for OSAGO, KASKO, road tax, inspection, seasonal tire swap, and part/repair warranties.
9. **`bundle-presets`** — Reusable category Presets to pre-fill a Bundle in one tap.
10. **`home-widget-and-mileage-checkin`** — Home-screen widget + low-friction periodic odometer confirmation prompt.
11. **`single-car-transfer`** — Export/import a single car's history as a `.karyto` package for Avito / Auto.ru / Drom resale handoff.
12. **`ios-launch`** — iOS app leveraging the existing KMP/CMP architecture.

### Phase 3 — v2.0 (Cloud & AI)
13. **`ktor-cloud-sync`** — Own Ktor server in Russia + PostgreSQL + S3 with offline-first change-log sync (Android <-> iOS).
14. **`receipt-ocr`** — AI receipt / work-order scanning to auto-fill records and bundles.

### Deferred / Post-MVP
- **Family / Shared Garage** — Explicitly out of MVP scope; revisit post-v2.0 based on user demand.

---

## Planned Design System & UI Components

**Promotion rule:** Build a new component private inside the first feature that needs it; promote it to `core/design-system` (generic UI) or `core/ui` (domain-aware UI) once a second screen needs it, and document it in `docs/DESIGN.md` only after it exists in code.

| Component | Target Module | Purpose | Status / Introduced With |
| --- | --- | --- | --- |
| `CmSaveBar` | `core/design-system` | Sticky bottom save bar shared by all editors | Promoted (`service-bundles-and-attachments`) |
| `CmFormSection` | `core/design-system` | `CmSectionHeader` + `surfaceContainer` `extraLarge` form card | Promoted (`service-bundles-and-attachments`) |
| `CmActionSheet` | `core/design-system` | `ModalBottomSheet` wrapper laying out actions via `CmSegmentedColumn` | Promoted (`service-bundles-and-attachments`) |
| `CmExpandableSection` | `core/design-system` | Reusable rotating-chevron + `AnimatedVisibility` collapsible block | Promoted (`service-bundles-and-attachments`) |
| `CmDatePickerField` | `core/design-system` | Read-only date field backed by `CmDatePickerDialog` | Promoted (`service-bundles-and-attachments`) |
| `CmDropdownField` | `core/design-system` | Generic exposed dropdown menu field | Promoted (`service-bundles-and-attachments`) |
| `CmEditorTopAppBar` | `core/design-system` | Pinned editor top bar with back navigation and optional delete action | Promoted (`service-bundles-and-attachments`) |
| `CmEmptyState` & `CmCenteredLoading` | `core/design-system` | Standardized centered empty / not-found and loading blocks | Promoted (`service-bundles-and-attachments`) |
| `AttachmentStrip` | `core/ui` | Multi-image & PDF attachment strip + `rememberAttachmentPickers` | Promoted (`service-bundles-and-attachments`) |
| `CmSwitchRow` | `core/design-system` | Segmented row with trailing `Switch` | Planned (`fuel-tracking`) |
| `CmMetricTile` | `core/design-system` | Expressive KPI / stat card for spend, cost/km, and L/100km | Planned (`cost-analytics` / `fuel-tracking`) |
| `CmProBadge` & `ProUpsellSheet` | `core/ui` | Pro indicator pill + Annual/Lifetime upgrade sheet | Planned (`rustore-pro-paywall`) |
| `CmCopyableRow` | `core/design-system` | Segmented row with 1-tap copy + feedback for VIN & part numbers | Planned (`car-parts-specs`) |
| `CmFabMenu` | `core/design-system` | Expressive `FloatingActionButtonMenu` for multi-create actions | Planned (`fuel-tracking` / `car` screen) |

---

## Cross-Cutting Architectural Guardrails

- Keep UUID string IDs (`CarId`, `ServiceRecordId`, `ServiceBundleId`, `AttachmentId`, `ServiceCategoryId`) and `createdAt`/`updatedAt` timestamps on all syncable entities so v2.0 Ktor sync and ZIP merge stay clean.
- Always version the ZIP export schema (`schemaVersion`) and keep Room as the local-first source of truth.
- Keep paywall checks behind injectable domain policy interfaces so offline features ship cleanly before RuStore billing is wired in.
