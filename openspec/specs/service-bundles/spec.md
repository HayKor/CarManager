# service-bundles Specification

## Purpose

Allows drivers to group multiple service items performed during a single shop visit into one Service Bundle with shared date, odometer reading, attachments, and pricing while keeping per-category maintenance reminders accurate.

## Requirements

### Requirement: Service Bundle Creation and Editing
The system SHALL allow users to create and edit a Service Bundle containing one or more service items that share a car, visit date, visit odometer reading, optional title, and optional note.

#### Scenario: Creating a valid bundle
- **WHEN** a user selects a car, enters a valid visit date and odometer reading, adds two or more service items with distinct or repeated categories, and saves the bundle
- **THEN** the system persists the bundle and all child service records with the shared car, date, and odometer reading

#### Scenario: Editing shared visit fields propagates to child items
- **WHEN** a user edits an existing bundle and changes its visit date or odometer reading and saves
- **THEN** the system updates the bundle and propagates the updated date and odometer reading to every child service record in that bundle

#### Scenario: Standalone records remain supported
- **WHEN** a user creates or edits an individual service record outside of a bundle
- **THEN** the system saves it as a standalone record with no bundle association

#### Scenario: Bundle requires at least one service item
- **WHEN** a user attempts to save a bundle that has zero service items
- **THEN** the system rejects the save and displays a validation error indicating at least one item is required

### Requirement: Bundle Itemized and Lump-Sum Pricing
The system SHALL support both itemized per-item prices and an optional lump-sum visit total override on a Service Bundle.

#### Scenario: Itemized pricing sums child item prices
- **WHEN** a bundle has no lump-sum total override and its items have individual prices
- **THEN** the displayed bundle total equals the sum of all non-empty item prices

#### Scenario: Lump-sum total override takes precedence
- **WHEN** a user enables a lump-sum total override on a bundle and enters a visit total
- **THEN** the system treats that lump-sum value as the canonical visit total without double-counting any child item prices

### Requirement: Chronological Mileage Ordering and Car Odometer Sync
The system SHALL enforce chronological mileage consistency across all records of a car when saving a Service Bundle and SHALL synchronize the car odometer following the same resolution rules as standalone records.

#### Scenario: Sibling records in the edited bundle are excluded from bounds
- **WHEN** a user edits an existing bundle and changes its odometer reading within the bounds of earlier and later visits on the same car
- **THEN** the system validates the new odometer reading against records outside the bundle rather than conflicting with the bundle's own previous child records

#### Scenario: Out-of-sequence mileage is rejected
- **WHEN** a user enters a bundle odometer reading lower than an earlier visit or higher than a later visit on the same car
- **THEN** the system blocks the save and shows a mileage sequence validation error

#### Scenario: Latest visit lower than car odometer prompts resolution
- **WHEN** a user saves a bundle whose date is the latest visit on the car and whose odometer reading is lower than the car's current odometer
- **THEN** the system prompts the user to either update the car odometer to match the bundle or keep the car odometer unchanged

### Requirement: Per-Category Reminder Compatibility
The system SHALL preserve independent per-category reminder anchoring and next-due overrides for every service item inside a Service Bundle.

#### Scenario: Bundled items act as category reminder anchors
- **WHEN** a user saves a bundle containing an oil change item and a cabin filter item
- **THEN** each item acts as an independent anchor for its respective service category reminder rule and triggers an immediate reminder evaluation

#### Scenario: Deleting a bundle triggers reminder re-evaluation
- **WHEN** a user deletes an existing bundle
- **THEN** the system removes the bundle and its child records and schedules an immediate reminder check

### Requirement: Unified Timeline Display and Batch Deletion
The system SHALL display standalone service records and Service Bundles together on the car timeline sorted newest-first without duplicating bundled child items as flat rows, and SHALL support selecting and deleting both in batch mode.

#### Scenario: Bundle collapses child items into one timeline card
- **WHEN** a user opens a car's timeline containing standalone records and a bundle with three items
- **THEN** the timeline displays the bundle as a single grouped card showing its title or category summary, date, odometer reading, total cost, and expandable or inspectable item list

#### Scenario: Batch deletion removes mixed standalone records and bundles
- **WHEN** a user selects both a standalone service record and a bundle in selection mode and confirms deletion
- **THEN** the system deletes the selected standalone record, the selected bundle, all child records belonging to that bundle, and all associated local attachments

### Requirement: Bundle Search Integration
The system SHALL index Service Bundle titles and notes for full-text search alongside car fields and service record notes, and SHALL respect category and date range filters.

#### Scenario: Searching by bundle title matches the bundle
- **WHEN** a user searches for a term that appears only in a bundle's title or visit note
- **THEN** the search results include that car and the matching bundle

#### Scenario: Category filter matches bundles containing that category
- **WHEN** a user applies a category filter in search
- **THEN** the search results include bundles that contain at least one child item in that category
