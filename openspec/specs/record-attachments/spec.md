# record-attachments Specification

## Purpose

Replaces single-photo record storage with ordered multi-attachment support for images and PDF work orders across both standalone service records and Service Bundles, including lossless schema migration and orphan file cleanup.

## Requirements

### Requirement: Multi-Attachment Ownership and Ordering
The system SHALL allow attaching zero or more ordered image or PDF attachments to either a standalone service record or a Service Bundle, with each attachment owned by exactly one parent.

#### Scenario: Attaching multiple images and PDFs to a visit
- **WHEN** a user attaches two photos and one PDF receipt to a service record or bundle and saves
- **THEN** all three attachments are stored in app-private storage and remain linked to that parent in their chosen order

#### Scenario: Exclusive single-parent ownership is enforced
- **WHEN** persistence stores an attachment
- **THEN** the attachment references either a service record or a service bundle, never both and never neither

### Requirement: Lossless Migration from Legacy Single Photo
The system SHALL migrate all existing single-photo service record references to the multi-attachment model during database upgrade without losing records or image files.

#### Scenario: Upgrading database with existing service record photos
- **WHEN** an existing installation upgrades from schema version 3 to version 4 with service records that have legacy photo paths
- **THEN** each non-null legacy photo path becomes an ordered attachment entry for that service record pointing to the existing file on disk

#### Scenario: Upgrading records without legacy photos
- **WHEN** an existing installation upgrades with service records that have no legacy photo path
- **THEN** those records remain intact with zero attachments

### Requirement: Viewing Images and Opening PDFs
The system SHALL let users inspect image attachments in an in-app multi-image viewer with gallery export and open PDF attachments in an external viewer application.

#### Scenario: Swiping through multiple image attachments
- **WHEN** a user taps an image attachment on a record or bundle that has multiple images
- **THEN** the in-app image viewer opens at the tapped image and allows swiping between all images of that parent and saving any image to the device gallery

#### Scenario: Opening a PDF attachment
- **WHEN** a user taps a PDF attachment
- **THEN** the system grants read access via a content URI and launches an external PDF viewer

#### Scenario: No PDF viewer installed on device
- **WHEN** a user taps a PDF attachment on a device with no application capable of viewing PDFs
- **THEN** the system catches the missing handler and shows a user-facing error notification without crashing

### Requirement: Orphan Attachment File Cleanup
The system SHALL delete local attachment files from app-private storage when their parent is deleted, when removed attachments are saved, or when an editor is dismissed without saving newly imported files.

#### Scenario: Deleting a car cleans up all attachment files
- **WHEN** a user deletes a car that has standalone records and bundles with local attachments
- **THEN** the system deletes the car, cascades database deletions, and performs best-effort deletion of the car's photo and all record and bundle attachment files

#### Scenario: Removing an attachment and saving cleans up after commit
- **WHEN** a user removes an existing attachment in an editor and saves
- **THEN** the attachment row is removed and its local file is deleted only after the database transaction succeeds

#### Scenario: Cancelling an edit cleans up newly imported files only
- **WHEN** a user imports a new attachment in an editor and discards changes without saving
- **THEN** the newly imported unpersisted file is deleted while previously saved attachments remain untouched

### Requirement: Attachment Policy Seam
The system SHALL evaluate attachment count and media type limits through an injectable domain policy so future subscription tiers can enforce limits without rewriting editors.

#### Scenario: Default policy permits unlimited images and PDFs
- **WHEN** no paid restriction policy is active in this change
- **THEN** the default attachment policy allows adding multiple image and PDF attachments without an artificial count cap
