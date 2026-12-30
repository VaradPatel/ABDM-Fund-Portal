---
inclusion: always
---

# ABDM/NHA Grant Access Portal — Project Memory

Spring Boot REST backend (package `abdm_nha_grant_access.example.nha_grant`) that manages central government grant funds released to State Health Agencies under ABDM/PM-JAY. Stack: JPA/PostgreSQL, Redis, JWT auth (HS256), Apache POI for Excel, MinIO client configured but currently unused.

Full functional spec: `docs/FRS.md`. Low-level API contract: `docs/api.yaml` (OpenAPI 3.0.3).

## Modules
1. User onboarding & approval (signup → OTP verify → NHA Admin approval → activation)
2. OTP service (login, signup, password reset) — Redis-backed, SMS/email gateway delivery
3. Grant proposal workflow (submit → NHA State Coord review → accept/query/file)
4. Expenditure recording (per state/category delta + set-total)
5. State fund breakup management (HR/IEC-CB/Admin sub-domains, append-only history)
6. Legacy fund breakup report (Excel upload)
7. PFMS expenditure report (Excel upload)
8. Reference data (states, roles)
9. Static document downloads

## Roles (id → name, scope)
1. State Nodal Officer — own assigned state(s) only
2. NHA State Coord — all states
3. NHA State Coord – Finance — all states
4. NHA Manager — all states
5. NHA Admin — full access, user approval/activation

Users can hold different roles per state via `UserStateRole` (many-to-many).

## Proposal status state machine
`PENDING_AT_STATE`(1) → `PENDING_AT_NHA_STATE_COORD`(2) --ACCEPT--> `ACCEPTED_BY_NHA_STATE_COORD`(3) --MOVE_TO_FILE--> `MOVED_TO_FILE`(5)
`PENDING_AT_NHA_STATE_COORD`(2) --RAISE_QUERY--> `PENDING_AT_STATE`(1) (remarks required)
`REJECTED_BY_NHA_STATE_COORD`(4) exists as an enum value but is unreachable — no action transitions to it.

Proposal categories: HR(1), IEC-CB(2), Admin(3). Upload headings: UC (required, ≥1 file), Reconcile, Fund Allocation, Unspend Balance, Others.

## Key files
- Controllers: `src/main/java/.../controllers/` (LoginController, OtpController, ProposalController, ExpenditureController, StateFundBreakupController, FundBreakupReportController, PfmsExpenditureReportController, stateController)
- Security: `security/AccessGuard.java` (role/state checks used in `@PreAuthorize` SpEL), `filter/JwtFilter.java`, `utils/JwtUtil.java`, `config/SecurityConfig.java`
- Enums: `enums/ProposalStatus.java`, `ProposalAction.java`, `ProposalCategory.java`, `WorkflowAction.java`, `UploadHeading.java`
- File storage: `service/FileStorageService.java` (local disk, allow-listed extensions: pdf/xls/xlsx/doc/docx)

## Known gaps (from FRS Section 8 — do not "fix" silently, flag/confirm first)
- G-1: No proposal action reaches `REJECTED_BY_NHA_STATE_COORD`.
- G-2: `SecurityConfig` has `anyRequest().permitAll()` — access control relies entirely on method-level `@PreAuthorize`. Many endpoints (expenditure CRUD, fund-breakup-report, PFMS-report, proposal summary/timeline/download) have none and are reachable without a JWT.
- G-3: Logout doesn't invalidate JWTs server-side; Redis blacklist mechanism exists but is hardcoded to a no-op.
- G-4: MinIO (`MinioConfig`/`MinioClient`) is configured but not wired into any active code path; files go to local disk or DB byte columns instead.
- G-5: Root-level docs (`CRON_JOB_README.md`, `QUICK_START.md`, `CODE_REFERENCE.md`, `DOCUMENTATION_INDEX.md`) describe an hourly NHA/PMJAY token-refresh scheduled job (`TokenRefreshAndDataFetchService` + `SchedulerController`) that **does not exist** in current source — only a leftover `TokenRefreshLogDTO` remains. Treat those docs as describing removed/unimplemented functionality, not current behavior.
- G-6: `OtpService` email-sending path trusts all SSL certs (disabled TLS validation).
- G-7: JWT signing secret is hardcoded in source.
