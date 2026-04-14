# Tabby Hybrid Local-First Architecture

## Core Philosophy
Tabby uses a **Hybrid Local-First Architecture**. The goal is to provide a snappy, offline-capable experience for the user while maintaining strict server-side authority over financial calculations and multi-user agreements.

We **do not trust the client device** with final financial calculations, as local SQLite databases can be manipulated.

Therefore, the app is divided into two distinct communication patterns:
1. **The Sync Engine:** For drafting, standard CRUD, and offline reads.
2. **Server-Side APIs (REST):** For finalizing financial commitments, calculating splits, and transferring/verifying money.

---

## 1. Local-First (Offline Capable)
These features read/write directly to the mobile device's local database. Changes are lazily synced to the server via `/sync/push` and other users' updates are fetched via `/sync/pull`.

* **Drafting a Tab:** A user can create a Tab, add Items, and assign Participants while completely offline. This tab is treated as a "Draft" owned strictly by the creator.
* **Viewing Debts:** Debtors can view how much they owe and to whom. This is fast and offline because it simply reads `Settlement` records already synced to their local database.
* **Managing Friends/Profile:** Basic profile updates and friend list management.

---

## 2. Server-Side Actions (Online Only)
Actions that establish financial agreements between multiple users or require third-party verification MUST be done via explicit REST endpoints. Once the server processes these, the results are sent down to users via the next `/sync/pull`.

### A. Tab Calculation & Finalization
Endpoint: `POST /tabs/{id}/split` (or `/finalize`)
* **Why:** To prevent a malicious client from pushing fabricated split amounts.
* **Flow:** The user taps "Finalize Split". The server locks the tab, calculates the exact fractional splits, prevents rounding errors, and officially generates the `Settlement` records in the database.

### B. Payment via Slip / QR Code
Endpoint: `POST /settings/{id}/pay-via-slip` (and OCR components)
* **Why:** Needs to verify the bank slip validity and extract data.
* **Flow:** 
  1. The debtor uploads an image of the bank transfer slip (which contains a prompt-pay/bank QR code).
  2. The server reads the QR code/runs OCR to verify the amount, date, and recipient.
  3. If valid, the server changes the Settlement status to `PAID`. (Propagated to users via Sync).

### C. Payment via Cash
Endpoint: `POST /settings/{id}/mark-paid` (or analogous)
* **Why:** Cash cannot be digitally verified. The ultimate authority of whether a physical cash debt is settled belongs solely to the person who is owed the money (the Creditor/Main Payer).
* **Flow:**
  1. The debtor hands physical cash to the creditor.
  2. The creditor opens the app and taps "Mark as Paid" next to that user's name.
  3. The server changes the status to `PAID`. (Propagated to users via Sync).
* **Note:** Keeping this a single-party action (initiated by the Creditor) eliminates messy intermediate states like `PENDING_VERIFICATION` and vastly simplifies the UX.

---

## 3. Identity & Friend Management (Registered vs. Guest Users)

The system distinguishes between two types of participants in any shared tab:

### A. Registered Users (Account Holders)
* **Identity:** Have a unified, globally recognized account (`userId`) in the backend.
* **Propagation:** When a registered user updates their profile (e.g., changing their name or avatar, updating PromptPay details), this change propagates globally to the backend. The next time their friends or tab participants perform a `/sync/pull`, the updated profile information is automatically synced down to their local SQLite databases.
* **Capabilities:** They can log in on their own device, see tabs they are tagged in, view their own debt summaries, and initiate digital payments (like uploading a QR slip).

### B. Guest Users (Shadow/Offline Participants)
* **Identity:** Do not have a registered Tabby account and are NOT stored in the backend `users` table. They exist simply as local placeholder records (e.g., just a string `name` with a `null` `userId` in `TabParticipant` records).
* **Propagation:** Their data does not propagate globally as a source of truth. The main payer who created the guest manages their name or avatar locally. Since they don't have a global account, there is no global profile to sync outwards.
* **Capabilities & Limitations:** 
  * They **cannot** sync data (`/sync/push` or `/sync/pull` are forbidden).
  * They **cannot** establish persistent cross-device tabs.
  * They **can** perform stateless utility actions, such as calculating a bill split or performing OCR on a receipt, if they download the app without an account. These utility endpoints (`/guest/ocr`, `/guest/calculate`) must be completely stateless and **heavily rate-limited** (e.g., via IP).

---

## Security & Sync Enforcement
To make this work, the `/sync/push` endpoint on the backend must enforce strict authorization:
* **Draft Boundaries:** Reject any push payload that attempts to modify a `Tab` after it has been finalized/split.
* **Settlement Boundaries:** Reject any push payload that attempts to modify `Settlement` statuses. These statuses can ONLY be mutated by the explicit Payment via Slip/Cash endpoints.
