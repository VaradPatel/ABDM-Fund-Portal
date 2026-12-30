# Functional Requirements Specification (FRS)
## ABDM/NHA Grant Access Portal

| | |
|---|---|
| **Document Version** | 1.0 |
| **Date** | September 28, 2026 |
| **System** | ABDM NHA Grant Access API (Spring Boot backend) |
| **Base Package** | `abdm_nha_grant_access.example.nha_grant` |
| **API Base Path** | `http://localhost:8090/abdm/v1/api` (see `docs/api.yaml`) |

---

## 1. Introduction

### 1.1 Purpose
This document specifies the functional requirements of the ABDM/NHA Grant Access Portal, a backend system that manages the lifecycle of central government grant funds released to State Health Agencies under the ABDM / PM-JAY program. It covers user onboarding, proposal submission and review, expenditure tracking, fund breakup management, and PFMS expenditure reporting.

### 1.2 Scope
The system is a REST API (Spring Boot, JPA/PostgreSQL, Redis, JWT-based auth) consumed by a frontend portal. This FRS covers the functionality implemented in the current codebase as of this document's date. Where documentation elsewhere in the repository describes functionality that is **not present in the current source code**, this is explicitly called out in Section 8 (Known Gaps).

### 1.3 Intended Audience
Business analysts, QA, project stakeholders, and developers who need a functional (not purely technical) view of the system.

### 1.4 Definitions

| Term | Meaning |
|---|---|
| NHA | National Health Authority |
| ABDM | Ayushman Bharat Digital Mission |
| PFMS | Public Financial Management System |
| UC | Utilization Certificate |
| State Nodal Officer | State-level user who records expenditure |
| NHA State Coord | NHA-level reviewer for a state's proposals |
| OTP | One-Time Password |

---

## 2. Overall Description

### 2.1 System Roles

| Role (id) | Description | Scope |
|---|---|---|
| State Nodal Officer (1) | Records/reports expenditure for their assigned state(s) | Own state(s) only |
| NHA State Coord (2) | Reviews and acts on proposals for a state | All states |
| NHA State Coord – Finance (3) | Finance-side coordinator | All states |
| NHA Manager (4) | Managerial oversight | All states |
| NHA Admin (5) | Approves/activates users, full access | All states |

A user can be assigned different roles for different states via a many-to-many `UserStateRole` mapping.

### 2.2 High-Level Modules

1. User Onboarding & Access Management
2. OTP Service (registration, login, password reset)
3. Grant Proposal Workflow
4. Expenditure Recording
5. State Fund Breakup Management
6. Legacy Fund Breakup Report (Excel upload)
7. PFMS Expenditure Report (Excel upload)
8. Reference Data (States & Roles)
9. Static Document Downloads

---

## 3. Functional Requirements

### FR-1: User Onboarding & Access Management

| ID | Requirement |
|---|---|
| FR-1.1 | A prospective user shall register via `POST /signup`, providing profile details and a mobile number that has a **verified OTP transaction** attached (see FR-2). |
| FR-1.2 | A newly registered user shall be created in an inactive, unapproved state and shall not be able to log in until an NHA Admin approves them. |
| FR-1.3 | An NHA Admin shall be able to list pending registrations via `GET /adm-user-management/0` and processed ones via `GET /adm-user-management/{status}` (non-zero). |
| FR-1.4 | An NHA Admin shall approve or reject a pending user via `POST /user-approval`. On approval, the system shall assign a default password (`Nha@123`) and deliver it to the user's mobile via SMS. |
| FR-1.5 | An NHA Admin shall be able to activate/deactivate any user via `POST /user-activate/{userId}/{status}`. |
| FR-1.6 | Only users with the NHA Admin role shall be permitted to call FR-1.3–1.5 (enforced via `@PreAuthorize("@accessGuard.isAdmin()")`). |
| FR-1.7 | A user shall be able to log out via `POST /user/logout`, and any client shall be able to validate a bearer token via `GET /validate-token`. |

### FR-2: OTP Service

| ID | Requirement |
|---|---|
| FR-2.1 | The system shall generate an OTP for a given mobile number via `POST /send-otp`, limited to a maximum of 5 concurrent pending OTPs per mobile number. |
| FR-2.2 | OTPs shall be delivered via an external SMS gateway and stored transiently in Redis with an associated transaction ID. |
| FR-2.3 | A user shall verify an OTP via `POST /verify-otp`, supplying the transaction ID and code. |
| FR-2.4 | If the verification request flags `islogin=true` and the OTP is valid, the system shall look up the user by mobile number and return a full login response (including a JWT), enabling OTP-based login without a password. |
| FR-2.5 | Verified OTP transactions shall be usable as proof-of-ownership for the signup (FR-1.1), change-password, and forgot-password flows. |

### FR-3: Authentication

| ID | Requirement |
|---|---|
| FR-3.1 | A user shall log in via `POST /login` using their email and an RSA-encrypted password. The server shall decrypt the password and verify it against a stored BCrypt hash. |
| FR-3.2 | Login shall be rejected if the user account is not activated. |
| FR-3.3 | On successful login, the system shall issue a signed JWT (HS256) containing the user's roles, mobile, and email, valid for a fixed expiry window. |
| FR-3.4 | The system shall expose `POST /encrypt` and `POST /decrypt` utility endpoints to support client-side RSA password encryption. |
| FR-3.5 | An authenticated user shall be able to change their password via `POST /change-password`, subject to a verified OTP tied to their own mobile number. |
| FR-3.6 | A user who has forgotten their password shall be able to reset it via `POST /forgot-password` using the same OTP-verification mechanism, without needing to be logged in. |

### FR-4: Grant Proposal Workflow

| ID | Requirement |
|---|---|
| FR-4.1 | A State Nodal Officer (or authorized state user) shall submit a grant proposal via `POST /proposal/upload` (multipart), specifying state, financial year, quarter, tranche, category, and requested amount. |
| FR-4.2 | A proposal submission shall require at least one uploaded **Utilization Certificate (UC)** file. Supporting documents may additionally be attached under headings: UC, Reconcile, Fund Allocation, Unspend Balance, Others. |
| FR-4.3 | The system shall generate a unique, human-referenceable `requestId` for every submitted proposal. |
| FR-4.4 | On submission, the proposal status shall be set to **Pending at NHA State Coord**, and the system shall notify NHA State Coord users associated with that state. |
| FR-4.5 | An NHA State Coord shall act on a pending proposal via `POST /proposal/action`, choosing one of: **ACCEPT**, **RAISE_QUERY**, or **MOVE_TO_FILE**, subject to the status transition rules in FR-4.6. |
| FR-4.6 | Proposal status shall follow this state machine: <br>• `PENDING_AT_NHA_STATE_COORD` --ACCEPT--> `ACCEPTED_BY_NHA_STATE_COORD` <br>• `PENDING_AT_NHA_STATE_COORD` --RAISE_QUERY--> `PENDING_AT_STATE` (remarks required) <br>• `ACCEPTED_BY_NHA_STATE_COORD` --MOVE_TO_FILE--> `MOVED_TO_FILE` (file reference required) |
| FR-4.7 | When a proposal is queried back to the state (`PENDING_AT_STATE`), the submitting state shall be able to edit and resubmit it via `POST /proposal/edit`, replacing only the file headings that were changed. Editing shall only be allowed while status is `PENDING_AT_STATE`. |
| FR-4.8 | Every status-changing action on a proposal shall be recorded in an immutable workflow history log (actor, action, remarks, resulting status, timestamp), retrievable via `GET /proposal/{requestId}/timeline`. |
| FR-4.9 | Proposals shall be searchable/filterable by state, financial year, quarter, category, and status via `GET /proposal/summary`. |
| FR-4.10 | Any uploaded proposal file shall be downloadable via `GET /proposal/download/{fileId}`. |
| FR-4.11 | Access to submit a proposal or act on it shall be restricted to users authorized for the proposal's state (state-scoped users) or to NHA-level roles (state-unrestricted), per the role matrix in Section 2.1. |

> Note: A `REJECTED_BY_NHA_STATE_COORD` status is defined in the system but there is currently no action that transitions a proposal into it — see Section 8, Gap G-1.

### FR-5: Expenditure Recording

| ID | Requirement |
|---|---|
| FR-5.1 | A State Nodal Officer shall record incremental (delta) expenditure against a state and category (HR / IEC-CB / Admin) via `POST /expenditure` (multipart, with optional proof document), where the delta must be a positive amount. |
| FR-5.2 | An authorized state-level user shall be able to set the exact resulting cumulative total for a state/category via `POST /expenditure/set-total`; the system shall compute the implied delta automatically (which may be negative, to support corrections). |
| FR-5.3 | Expenditure records shall support standard retrieval (`GET /expenditure`, `GET /expenditure/{id}`), update (`PUT /expenditure/{id}`), and deletion (`DELETE /expenditure/{id}`). |
| FR-5.4 | Proof documents attached to an expenditure record shall be downloadable via `GET /expenditure/{id}/proof-document`. |

### FR-6: State Fund Breakup Management

| ID | Requirement |
|---|---|
| FR-6.1 | The system shall maintain, per state, a fund breakup covering three sub-domains — HR, IEC-CB, Admin — each tracking released amount, expenditure amount, and balance, plus derived totals across sub-domains. |
| FR-6.2 | The latest fund breakup per state shall be retrievable via `GET /state-fund-breakup`. |
| FR-6.3 | A State Nodal Officer shall submit delta-based expenditure-only updates via `POST /state-fund-breakup`, for one or more states they are authorized for. |
| FR-6.4 | An NHA State Coord shall submit absolute-value corrections (released and/or expenditure) via `POST /state-fund-breakup/edit`; the resulting delta shall be computed automatically. |
| FR-6.5 | A State Nodal Officer shall record expenditure together with an optional proof document per sub-domain via `POST /state-fund-breakup/record` (multipart). |
| FR-6.6 | Every fund breakup update shall be persisted as a new, timestamped record (append-only history); the most recent record per state shall be treated as authoritative for current balances. |
| FR-6.7 | Proof documents for each sub-domain shall be individually downloadable (`.../hr-proof-document`, `.../iec-cb-proof-document`, `.../admin-proof-document`). |
| FR-6.8 | The current fund breakup data shall be exportable as an Excel workbook via `GET /state-fund-breakup/download`, replicating the layout of the original "ABDM Fund Breakups" template. |
| FR-6.9 | Access to submit or edit fund breakup data for a given state shall be restricted per the role matrix in Section 2.1. |

### FR-7: Legacy Fund Breakup Report (Excel Upload)

| ID | Requirement |
|---|---|
| FR-7.1 | An authorized user shall upload a Fund Breakup Excel report, which the system shall parse (Apache POI), fuzzy-matching state names against the master States list to tolerate naming variations. |
| FR-7.2 | Parsed report rows shall be upserted per (report date, state). |
| FR-7.3 | The system shall expose endpoints to retrieve the latest report, a date-range summary, and a "latest two days" comparison (optionally aggregated across states via a `sumStates` flag). |

### FR-8: PFMS Expenditure Report (Excel Upload)

| ID | Requirement |
|---|---|
| FR-8.1 | An authorized user shall upload a PFMS TSA Expenditure Excel report, parsed and upserted per (report date, state), analogous to FR-7. |
| FR-8.2 | The system shall expose equivalent retrieval endpoints: latest report, date-range summary, and latest-two-days comparison. |

### FR-9: Reference Data

| ID | Requirement |
|---|---|
| FR-9.1 | The system shall expose a public list of all states (`GET /all-states`) and a lookup by ID (`GET /state/{id}`). |
| FR-9.2 | The system shall expose a public list of all roles (`GET /all-roles`). |

### FR-10: Static Document Downloads

| ID | Requirement |
|---|---|
| FR-10.1 | The system shall serve static reference documents (PM-JAY implementation guide, PM-JAY ADM guide, FRS, GIA calculation steps) via dedicated download endpoints under `/download/*`. |

---

## 4. Data Entities (Summary)

| Entity | Purpose | Key Fields |
|---|---|---|
| `User` | Portal user account | email, mobileNumber, password (hashed), roleId, isActivated, isVerified |
| `UserStateRole` | User ↔ State ↔ Role assignment | userId, stateId, roleId, designation |
| `Roles` | Role master | id, name |
| `States` | State/UT master | id, name |
| `Proposal` | Grant proposal | requestId, stateId, financialYear, quarter, tranche, categoryId, amountRequested, status |
| `ProposalFile` | Uploaded proposal document | proposalId, heading, storedFileName, filePath |
| `ProposalWorkflowHistory` | Audit trail of proposal actions | proposalId, userId, action, remarks, statusAfter, createdAt |
| `Expenditure` | Per-state/category expenditure record | stateId, categoryId, amountExpenditure, changeAmount |
| `StateFundBreakup` | Per-state fund breakup snapshot | stateId, HR/IEC-CB/Admin released/expenditure/balance fields, totals |
| `FundBreakupReport` / `FundBreakupReportFile` | Legacy Excel-derived fund breakup snapshot | reportDate, financialYear, quarter, stateId |
| `PfmsExpenditureReport` / `PfmsExpenditureReportFile` | PFMS Excel-derived expenditure snapshot | reportDate, financialYear, quarter, stateId |

### Reference Enumerations

- **Proposal Status**: `PENDING_AT_STATE` (1) → `PENDING_AT_NHA_STATE_COORD` (2) → `ACCEPTED_BY_NHA_STATE_COORD` (3) → `MOVED_TO_FILE` (5); `REJECTED_BY_NHA_STATE_COORD` (4) exists but is currently unreachable (see G-1).
- **Proposal Category**: HR (1), IEC-CB (2), Admin (3).
- **Proposal Action**: ACCEPT, RAISE_QUERY, MOVE_TO_FILE.
- **Workflow Action** (audit log): SUBMITTED, ACCEPTED, QUERY_RAISED, EDITED_RESUBMITTED, MOVED_TO_FILE.
- **Upload Heading**: UC, Reconcile, Fund Allocation, Unspend Balance, Others.

---

## 5. External Interfaces

| Interface | Direction | Purpose |
|---|---|---|
| SMS Gateway (`${sms.url}`) | Outbound | OTP delivery, default-password delivery on user approval |
| Email Gateway (`${email.url}`) | Outbound | Email-based notifications (OTP/credentials) |
| Redis | Internal | OTP transaction storage; JWT blacklist store (present in code but currently inactive — see G-3) |
| PostgreSQL | Internal | Primary relational data store (JPA) |
| MinIO | Configured, not wired in | Object storage client is configured but not used by any active file-handling code path; actual files are stored on local disk or as DB byte columns — see G-4 |

---

## 6. Non-Functional Requirements

| ID | Requirement |
|---|---|
| NFR-1 | The system shall rate-limit inbound requests per client IP (configured at 25 requests/second) to protect against abuse. |
| NFR-2 | The system shall support cross-origin requests (CORS) for the frontend portal, exposing custom headers (`access-token`, `refresh-token`, `X-Correlation-ID`, `x-hash`). |
| NFR-3 | The system shall run as a stateless service (no server-side session state) suitable for horizontal scaling, using JWTs for authentication context. |
| NFR-4 | Business-rule validation failures shall return HTTP 400 with a structured error payload; unexpected failures shall return HTTP 500 with a structured error payload. |
| NFR-5 | All proposal workflow actions shall be auditable via an immutable history log (FR-4.8). |
| NFR-6 | File uploads for proposals shall be restricted to an allow-list of extensions (pdf, xls, xlsx, doc, docx) and shall be protected against path-traversal in file names. |

---

## 7. Assumptions & Constraints

- The system assumes a single deployment environment per instance (no multi-tenancy beyond state-based data partitioning).
- Financial year/quarter/tranche values are supplied by the client and validated against expected formats/ranges by the service layer.
- The OpenAPI specification at `docs/api.yaml` is the authoritative low-level contract for request/response schemas and should be consulted alongside this FRS for field-level detail.

---

## 8. Known Gaps / Risks (as observed in current source code)

These are functional/security gaps identified while reviewing the codebase, included here because they affect what the system actually does versus what related documentation implies. They are flagged for stakeholder awareness, not automatically resolved by this document.

| ID | Gap | Detail |
|---|---|---|
| G-1 | Unreachable rejection status | `ProposalStatus.REJECTED_BY_NHA_STATE_COORD` exists but no `ProposalAction` transitions to it — proposals can currently only be accepted, queried back, or filed, never explicitly rejected. |
| G-2 | Broad endpoint exposure | Spring Security's HTTP filter chain permits all requests (`anyRequest().permitAll()`); access control relies entirely on method-level `@PreAuthorize` checks. Several endpoints have no `@PreAuthorize` at all (e.g. expenditure CRUD `GET/PUT/DELETE`, all fund-breakup-report and PFMS-report endpoints, proposal summary/timeline/download), meaning they are reachable without a valid JWT. |
| G-3 | Inactive token blacklist | Logout does not invalidate JWTs server-side; a Redis-backed blacklist mechanism exists in code but is hardcoded to a no-op. Tokens remain valid until natural expiry even after logout. |
| G-4 | MinIO configured but unused | `MinioConfig`/`MinioClient` bean exists, but no service currently stores or retrieves files through it; actual storage is local disk (proposal files) or inline database byte columns (expenditure/fund-breakup proof documents). |
| G-5 | NHA/PMJAY token-refresh integration not present | Root-level docs (`CRON_JOB_README.md`, `QUICK_START.md`, `CODE_REFERENCE.md`, `DOCUMENTATION_INDEX.md`) describe an hourly scheduled job (`TokenRefreshAndDataFetchService` + `SchedulerController`) that fetches a token from an NHA API and pulls "approved families" data. **This code does not exist in the current `src/main/java` tree** — only a leftover `TokenRefreshLogDTO` remains. Treat those four documents as describing a removed or unimplemented feature, not current functionality. |
| G-6 | TLS validation disabled for email delivery | The email-sending path in `OtpService` uses a custom `RestTemplate` configured to trust all SSL certificates, weakening transport security for that integration. |
| G-7 | Hardcoded JWT secret | The JWT signing secret is a hardcoded string in source rather than an externalized/rotated secret. |

---

## 9. Traceability to Source

| FR Group | Primary Source Files |
|---|---|
| FR-1, FR-3 | `controllers/LoginController.java`, `service` layer, `security/AccessGuard.java`, `config/SecurityConfig.java`, `utils/JwtUtil.java` |
| FR-2 | `controllers/OtpController.java`, `service/OtpService.java`, `redis/hash/Otp` |
| FR-4 | `controllers/ProposalController.java`, `service/ProposalService.java`, `enums/ProposalStatus.java`, `enums/ProposalAction.java`, `enums/WorkflowAction.java`, `enums/UploadHeading.java` |
| FR-5 | `controllers/ExpenditureController.java`, `service` layer, `entity/Expenditure.java` |
| FR-6 | `controllers/StateFundBreakupController.java`, `service` layer, `entity/StateFundBreakup.java` |
| FR-7 | `controllers/FundBreakupReportController.java` |
| FR-8 | `controllers/PfmsExpenditureReportController.java` |
| FR-9 | `controllers/stateController.java` |
| FR-10 | `controllers/OtpController.java` (download endpoints) |
| NFR-1, NFR-2 | `config/RateLimitingFilter.java`, `config/CorsConfig.java` |

Full endpoint-level request/response schemas are documented in `docs/api.yaml` (OpenAPI 3.0.3) and should be treated as the companion low-level reference to this FRS.
