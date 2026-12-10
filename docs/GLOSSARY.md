# Karyto — Domain Glossary

Canonical definitions of domain terms used across Karyto code, specs, and roadmap.

---

## Core Terms

- **Garage**: The user's collection of tracked vehicles in Karyto (capped at 2 cars on the Free tier, unlimited on Pro).
- **Car** (`Car`): A tracked vehicle with identifying metadata (`brand`, `model`, `year`, optional `vin`, `plateCountry`, `plate`, `note`, `photoUri`) and its current odometer reading (`mileage`, `mileageUpdatedAt`).
- **Record (Service Record)** (`ServiceRecord`): A distinct part of a car's service history representing a single maintenance or repair work item for one **Category** (`categoryId`), recorded at a specific `date` and odometer reading (`atMileage`), with optional `price`, `note`, attachments, and per-record next-due overrides (`nextDueKm`, `nextDueDate`). Can exist standalone (`bundleId = null`) or as an item inside a **Bundle**.
- **Category (Service Record Category)** (`ServiceCategory`): A named classification (e.g., *Oil Change*, *Brake Pads*, *Tires*) that labels a **Record**, powers search/analytics filtering, and acts as the target for **Reminder** rules. Ships with seeded defaults and supports custom user categories; a category cannot be deleted if it is referenced by any service record or is the last remaining category.
- **Service Timeline (Service History)**: A car's unified chronological maintenance history combining standalone **Records** and **Bundles**, kept separate from the **Fuel Log**.
- **Reminder** (`ReminderRule`, `ReminderStatus`): A proactive maintenance schedule tracking when a car's next service for a **Category** is due by mileage (`intervalKm`), time (`intervalMonths`), or both. Defined by a **Reminder Rule** (`Default / Custom / Off`), anchored to the **Reminder Anchor** (with optional per-record `nextDueKm`/`nextDueDate` overrides), and evaluated against the car's current or **Estimated Mileage** into `OK`, `SOON`, or `OVERDUE` status. Push notifications can be suppressed via **Reminder Snooze** without changing the underlying status. *(Phase 2 extends reminders with pure date-based **Document Reminders** for OSAGO, KASKO, road tax, inspection, and warranties.)*
- **Reminder Rule** (`ReminderRule`): Interval configuration (`intervalKm`, `intervalMonths`, `enabled`) attached to a **Category** as either a global default (`carId = null`) or a per-car override (`carId != null`), resolved with per-car taking precedence (`Default / Custom / Off`).
- **Reminder Anchor**: The latest **Record** for a given **Category** on a **Car** (by `date`, then `createdAt`, then `id`) from which the next due mileage and/or due date is computed unless overridden by the record's `nextDueKm`/`nextDueDate`.
- **Reminder Snooze**: A temporary per-car suppression of reminder push notifications (e.g., 7 days) that cancels active notifications and delays new ones without altering the underlying `OK` / `SOON` / `OVERDUE` status shown in the UI.
- **Mileage Point & Estimated Mileage** (`MileagePoint`): Dated odometer observations (from manual car mileage updates, **Records**, and later **Fuel Entries** and **Mileage Check-ins**) used by `ReminderCalculator` over a rolling 12-month window (minimum 2 distinct dates ≥30 days apart) to estimate daily driving rate and current mileage between manual updates.

---

## Planned Terms

- **Bundle (Service Bundle)** (`ServiceBundle`) *(Phase 1)*: A grouped service visit (e.g., TO-60 or a single repair shop visit) linking one or more `ServiceRecord`s under a shared `carId`, `date`, `atMileage`, optional `title`, optional `note`, optional lump-sum price override (`totalPriceOverride`), and shared attachments. Standalone `ServiceRecord`s (`bundleId = null`) remain first-class.
- **Attachment** (`Attachment`) *(Phase 1)*: An image or PDF document (receipt, work order / заказ-наряд) attached to either a standalone `ServiceRecord` or a `ServiceBundle`.
- **Backup Archive (`.zip`)** *(Phase 1)*: A full-garage local backup package containing a versioned JSON manifest (`backup.json` with `schemaVersion`) and an `attachments/` directory; always free to build user trust.
- **Cost & Ownership Analytics (TCO)** *(Phase 1)*: Ownership cost metrics covering total spend, cost per km/mile, spend breakdown by category and year, and upcoming maintenance budget forecasts driven by `ReminderCalculator`.
- **Resale Dossier («Сервисная книжка»)** *(Phase 1)*: A formatted PDF or XLSX export of a car's service history containing the maintenance timeline, cost summary, and receipt appendix for personal review or vehicle resale.
- **Subscription Tiers (Free, Pro, Pro+ Cloud)** *(Phase 1–3)*: Entitlement levels gating product capabilities — **Free** (up to 2 cars, unlimited records/bundles/categories/fuel, FTS5 search, smart reminders, local ZIP backup, 1 photo per record/bundle), **Pro** (v1.0 Annual/Lifetime via RuStore: unlimited cars, PDF/Excel resale dossier, TCO analytics, unlimited multi-photo & PDF attachments, Phase 2 home widget), and **Pro+ Cloud** (v2.0: Ktor + PostgreSQL + S3 offline-first sync across Android/iOS and AI receipt/work-order OCR).
- **Preset (Bundle Preset)** *(Phase 2)*: A reusable template of service categories (e.g., "Standard TO") that pre-fills a new **Bundle** in one tap.
- **Fuel Entry & Fuel Log** *(Phase 2)*: A lightweight per-car refueling log (liters, price, full tank flag, L/100km consumption) kept separate from the **Service Timeline** while automatically feeding `MileagePoint`s into `ReminderCalculator` and TCO analytics.
- **Parts & Specs («Артикулы и расходники»)** *(Phase 2)*: A per-car consumables and specifications cheat sheet storing oil spec and volume, OEM/aftermarket part numbers with 1-tap copy, tire/wiper/battery specs, and 1-tap VIN/plate copy.
- **Car Document & Document Reminder** *(Phase 2)*: Pure date-based vehicle obligations, coverage, and document storage (OSAGO, KASKO, road tax, technical inspection, seasonal tire swap, part/repair warranties) with expiry reminders independent of odometer mileage.
- **Mileage Check-in** *(Phase 2)*: A periodic, low-friction odometer confirmation prompt (paired with the home-screen widget) to keep car mileage and reminder estimates accurate.
- **Car Transfer Package (`.karyto`)** *(Phase 2)*: A portable single-car export/import package containing one vehicle's service history for buyer handoff on resale platforms (Avito, Auto.ru, Drom).
