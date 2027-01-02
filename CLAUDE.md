# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Backend for a state-government MDA (Ministries, Departments, Agencies) portal: citizens apply for registrations, permits and certificates; officers inspect and approve them. Spring Boot 3.4.5, Java 17, PostgreSQL 18 (`postgres` profile) or MySQL 8 (no profile).

## Commands

Build with JDK 17 (Lombok annotation processing fails on JDK 25 with mass "cannot find symbol" errors for getters, `builder()` and `log`). On macOS: `export JAVA_HOME=$(/usr/libexec/java_home -v 17)`.

- **Build**: `./mvnw clean package` (add `-DskipTests` to match CI)
- **Run**: `./mvnw spring-boot:run` (port 8082, Swagger at `/swagger-ui.html`)
- **All tests**: `./mvnw test`
- **Single test**: `./mvnw test -Dtest=ApplicationTrackingServiceImplTest` (or `-Dtest=ClassName#methodName`)

Running needs `DB_HOST` (the full JDBC URL, not a hostname), `DB_USERNAME`, `DB_PASSWORD`, `EMAILPASSWORD` and `GITHUB_TOKEN`. Payments also need `PAYSTACK_SECRET_KEY` and `PAYSTACK_CALLBACK_URL`; saving Paystack keys in the portal needs `SETTINGS_ENCRYPTION_KEY`. The other optional variables and their defaults are in `application.properties`. With `SPRING_PROFILES_ACTIVE=postgres` the `DB_*` variables are replaced by `POSTGRES_URL` (a JDBC URL without credentials), `POSTGRES_USER` and `POSTGRES_PASSWORD`. Tests need none of these: most are Mockito unit tests, and the repository and migration tests (`PermitRecordRepositoryTest`, `PaymentRepositoryDateTest`, `PermitRegistryMigrationTest`) run on in-memory H2 in MySQL mode. `PostgresApplicationTest` starts the whole application with the `postgres` profile on an embedded PostgreSQL (no Docker). `PermitRegistryMigrationTest` (5 tests) fails with `FileNotFoundException` as long as `V5__permit_registry.sql` is missing from the repository (see Database); that is not caused by your change.

`settings.xml` (GitHub Packages, `GITHUB_ACTOR`/`GITHUB_TOKEN`) is only used if passed with `-s settings.xml`; normal builds and CI don't need it.

## Workflow & Branching Policy

- Verify the current branch before any code changes. Do not apply changes directly to `main`, `master`, `staging`, `development` or `pre-development`; use `feature/description` or `fix/issue-name` branches.
- **Pushing to `feature-update` deploys to the live server** (`.github/workflows/deploy.yml`, and `app.yaml` for DigitalOcean App Platform), with tests skipped.
- `app.yaml` and the `Dockerfile` (which uses JDK 21) expect port 8080, but `server.port` is 8082.
- `docs/frontend-*-prompt.md` describe each feature's API for the separate frontend project.

## Architecture

Code lives in `com.automation`. Each domain under `core/` (`abiaid`, `basepa` (environment), `commerce`, `education`, `health`, `lands`, `revenue`, `wardactivity`, ...) has `controller`, `service`, `repository`, `model` and `dto.request`/`dto.response`. Put new DTOs in those two sub-packages. `bauchiplanningboard`, `highcourt`, `yankarireserve` and `document` are empty folders that git does not track. Service package naming varies by domain (`service/serviceImpl`, `service/XServiceImpl/`, or flat); follow the domain you are in.

### Application lifecycle and payment

`ApplicationWorkflowService` (`core/inspection/service`) is the only place that opens an application, marks it paid, changes its status or issues a permit (`getPermit` rebuilds the PDF if the stored file is gone): submitted (`UNPAID`) → `PAID` → reviewed by an officer → approved by a super admin → permit PDF. Domain services save their entity and call `open(...)`; their approve/reject methods delegate to `changeStatus(...)`. Never set an entity's status directly, as that bypasses the payment and role checks.

Every application form carries a `description` and `declarationAccepted` (`DeclarationRequest`). Call `IndemnityDeclaration.accept(...)` (`core/declaration`) first in the service method, before anything is saved, and pass the result to `open(...)` (stored on the tracking record, with the description copied to the inspection). Forms without tracking (CofO, ground rent, statutory upload) embed `ApplicationDeclaration` in their entity. Change `IndemnityDeclaration.VERSION` whenever its text changes. `GET /api/declaration` serves the text to the forms.

A global admin can decide a pending application in one step (`POST /inspection/{id}/override`, `ApplicationWorkflowService.override`), which skips only the officer review; `changeStatus` and `override` share the private `decide`. "Pending" (paid or null `paymentStatus`, and `PENDING`, `UNDER_REVIEW`, `REVIEWED` or `VERIFIED`) is defined once in `PendingApproval`, with `InspectionRepository.findPendingApproval` and `countPendingApproval` to match; change both together. `Inspection.stageEnteredAt` is set on open, on payment and on every decision.

Staff review an application with `GET /inspection/{id}/review` and open its documents with `GET /inspection/{id}/documents/{documentId}` (`ApplicationReviewService`). Each application type has one `ApplicationReviewMapper` bean in `core/inspection/service/review` that lists its submitted fields and documents; give a new payable type one too (`ReviewMappersTest` checks every `ServiceType.applications()` value has one). Never put ids, file paths, payment references or account details in a review. Files stored as a disk path are read only through `StoredFileReader`, which refuses anything outside `uploads.root`. The three land uploads without an inspection have their own review (`LandUploadReviewController`, `GET /api/lands/{certificate-of-occupancy|ground-rent|statutory-allocation}/{id}/review` and `.../documents/{documentId}`), which needs `INSP_R` as well as the type's read permission, because citizens hold `COO_R`, `GR_R` and `STAT_ALLOC_R`.

To add a payable service: add a `ServiceType`, a relation on `Inspection`, and branches in `ApplicationWorkflowService` (`updateApplication`, `generateOtherPermit`). `core/transport` (Ministry of Transportation commercial vehicle licence, `/api/transport/vehicle-licence`, permissions `TRN_R`/`TRN_W`/`TRN_A`) is the most complete example: apply and renew as multipart (`data` JSON part plus one part per document, stored in `transport_document` through `TransportDocumentService`), the permit registry holder join, a review mapper, and migration `V8__transport_vehicle_licence.sql` for the permissions and the `payments.service_type` CHECK. The `ServiceType` name is both the tracking `serviceId` and the `revenueHeadCode` that holds its fee.

Payments (`core/payment`) use Paystack. `PaymentService` calls Paystack outside any database transaction; `PaymentSettlementService.settle` applies results under a row lock and is idempotent, since the webhook and the callback page race. A null `paymentStatus` means the record predates online payment and is exempt. See `docs/payment-flow.md` for the flow and setup.

Inspection relations are `@OneToOne` with unique indexes, so renewals reopen the existing inspection and get a new tracking record. CofO, ground rent and the document-upload statutory allocation flow have no inspection or tracking and do not take payment.

There are two status enums: `util.enums.Status` (entities, inspections) and `tracking.enums.ApplicationStatus` (tracking). Several entities store `Status` by ordinal, so only append new values. `core.global.model.Approval` is an empty placeholder.

Throw `ApiException(HttpStatus, message)` for expected failures; `GlobalException` and `CustomException` become HTTP 500.

### Approval levels

`core/approval` lets global admins set an ordered chain of levels (name and role) per `ServiceType` (`/api/settings/approval-levels`). The chain is copied onto the application when it is paid (`application_approval_step`, current level mirrored on `Inspection.approval*`), so later changes do not affect it. Levels are decided through `POST /inspection/{id}/approvals` (`ApplicationWorkflowService.decideLevel`): level role only, one level per person, never the applicant. The last approval sets `REVIEWED`, and final approval stays super admin only. With a chain, `changeStatus` refuses officer review; without one, the single officer review applies. Override skips remaining levels. Land uploads and demand notices have no levels.

### Demand notices

`core/demandnotice` (`/api/demand-notices`, payer side `/api/demand-notices/mine`) bills a payer (a portal `User`, optionally one of their `BusinessRegistration`s) for liabilities, one line each: an MDA (`mdaModel`), a revenue item (`RevenueHead`, which must list that MDA if it lists any), a period, the legal basis, and principal, penalty and interest. A `STANDARD` notice is for one MDA; a `CONSOLIDATED` one (CDN) bundles at least two MDAs or revenue items. Payer details and names are copied onto the notice, so later edits elsewhere never change one.

The lifecycle is DRAFT → PENDING_APPROVAL → APPROVED (or REJECTED, editable again) → ISSUED (numbered `DN-`/`CDN-<year>-<6 digits>`, PDF stored with its SHA-256) → SERVED (the payment and objection periods run from service, `demand-notice.*` properties) → PART_PAID → SETTLED; also CANCELLED and SUPERSEDED. Rules:
- An issued notice is never edited. A revision (`-R1`, `-R2`) goes through approval and, once issued, takes over what was paid and closes the original as SUPERSEDED; later payments on the old number follow it.
- Staff with `DN_W` prepare, submit, issue, serve, revise, request waivers, concessions and cancellations, record objections, and send reminders and the final notice.
- Only super admins and global admins (`IS_SUPER_ADMIN` with `DemandNoticeDecisionDeniedHandler`, plus `requireSuperAdmin` in the service) approve or reject notices and adjustments, decide objections, and authorise enforcement. Nobody decides on what they prepared, submitted or requested.
- `DemandNoticeRules` holds the due-process checks and computes the `actions` list returned to the portal. Enforcement needs service, both periods over, no pending or upheld objection, nothing pending, and for authorisation a final notice whose period has passed. Change rules there, not in callers.
- The same payer, revenue item and overlapping period cannot be on two billing notices (checked on submit and approval).
- Payments reuse Paystack: `Payment` rows with `ServiceType.DEMAND_NOTICE` and the notice number as `trackingReference`. `PaymentSettlementService` hands them to `DemandNoticeSettlement`, which applies them to the lines in order and records any excess for refund. `DEMAND_NOTICE` is not an application: use `ServiceType.applications()` wherever application types are listed.
- Payer emails use the `demand-notice` event type and `demandNotice.ftl`, and are sent after commit.

### Permit registry

An issued permit is an `ApplicationTracking` row with `currentStatus` APPROVED; `core/permit` (`/api/permits`) lists them with the holder name joined from the application by `serviceId` + `applicationId`. Approval (`ApplicationWorkflowService.changeStatus`) calls `PermitRegistryService.recordIssued` (permit `ACTIVE`, `ISSUED` history) and emails the owner. Officers flag; only a super admin dismisses flags or suspends, reinstates and revokes (revocation is final). A suspended or revoked permit is not downloadable by the applicant, staff get it stamped, and business verification reports it as not valid. Every permit download must go through `ApplicationWorkflowService.getPermit` (by tracking reference) or `getLatestPermit` (by application, used by `GET /business/{businessNumber}/permit` and `GET /api/environment/{id}/permit`); never serve `permitUrl` directly. A null `permitStatus` on an approved record counts as active. Permit emails use the `permit` event type and `permitNotification.ftl`.

### Portal settings

`core/settings` (`/api/settings`) stores branding (application name, tagline, and the logo and favicon as database blobs) and Paystack settings in `system_setting` and `branding_asset`. Only the branding `GET`s are public; everything else is global admin only (super admins and `SYS_CFG` included are refused). Payment code must read Paystack values through `PaymentSettingsService.effective()`, which uses saved values and falls back to `PaystackProperties`. It is cached for 60 s and cleared on save. Never read `PaystackProperties` directly, except `reconcile`. The saved secret key is AES-GCM encrypted with `SETTINGS_ENCRYPTION_KEY` and never returned. After a key change, the old key still verifies payments and webhook signatures for `paystack.reconcile.lookback-hours`. Global admins also manage the signatory of each authority that signs permits (`SignatoryController`, `/api/settings/signatories`, one per `SignatoryKey`, created at start-up by `SignatoryInitializer` with the old default titles): its title, name and signature image (`permit_signatory`, `permit_signature_image`). `ApplicationWorkflowService` reads it through `SignatoryService.signatureFor` each time it generates a permit PDF and passes it to `PermitUtil`; already generated PDFs are not changed. The signature image is never public.

### Notifications

`NotificationService` routes `EmailNotificationEvent` by its `type` string (`request`, `welcome`, `password`, `welcome-admin`, `permit`, `demand-notice`); any other type, including the `default` set by the two-argument constructor, is silently dropped. The `request` handler passes every event field to `applicationSubmitted.ftl`, so publish it with the seven-argument constructor, which fills all the variables that template needs. The `welcome` and `password` handlers copy only `name` and `url`, so a new variable in their templates must be added there too; the others pass every field. The SMS handler is commented out, so `SmsNotificationEvent` does nothing. `@EnableAsync` is not set, so `@Async` handlers run synchronously on the request thread.

### Security

Stateless JWT. `WebSecurityConfig` lists the few public endpoints; everything else needs a signed-in user, so add to that list only what anonymous visitors need. What a user may do is decided by `@PreAuthorize` on the controllers, normally `hasAnyAuthority('ROLE_SUPERADMIN', '<PERMISSION>')`; `SecurityUtils` has constants for common cases. Check permissions, not role names, because global admins can edit what each role holds. Exceptions that stay `SUPERADMIN` only: final approval (every path that sets `APPROVED`, including the land CofO, statutory and ground rent approvals), changing fees (`/revenue` writes), creating admins, deleting users, and giving or removing user roles. Use `@PreAuthorize(SecurityUtils.IS_SUPER_ADMIN)` with `@HandleAuthorizationDenied(handlerClass = FinalApprovalDeniedHandler.class)` or `FeeChangeDeniedHandler`, which give the 403 its message, and guard the service method with `SecurityUtils.requireSuperAdmin(...)`. `GLOBALADMIN` sits above `SUPERADMIN`: `CustomUserDetailsService` also grants its holders `ROLE_SUPERADMIN`, so every super admin check passes for them, and so role-value checks (such as `WardActivityServiceImpl.ALL_WARDS_ROLES`) must list it. Only a global admin may manage system settings, create or change roles and permissions (`SecurityUtils.IS_GLOBAL_ADMIN` with `RoleChangeDeniedHandler` or `SettingsChangeDeniedHandler`, plus `requireGlobalAdmin(...)` in the service), give or remove the two `SecurityUtils.TOP_ROLES` (including via `/auth/register/admin`), and edit or delete accounts that hold one. The first global admin is set by `docs/sql/global_admin_role.sql` (the earliest-created super admin); nothing grants it automatically. Authorities are read from the database on every request, so role changes apply at once; the token's `roles` and `permissions` are only hints for the frontend, and `GET /auth/me` returns current ones.

Users get permissions through their roles (`User.roles`); `User.role` and `User.permissions` do not grant anything. Self-registered users always get `USER`. `DefaultAccessInitializer` runs at startup: it creates missing built-in roles, gives defaults to built-in roles that have no permissions, and gives `USER` to accounts without a role. To add a permission, insert it in the `permission` table and add it to the defaults there; roles that already have permissions are not changed, except `GLOBALADMIN`, which always gets all, and `SUPERADMIN`, which always gets all but `ROLE_W` (changing roles). `SecurityUtils.canViewAllApplications()` (`INSP_R`) decides whether lists return everyone's records or only the caller's.

Accounts created by a super admin have `mustChangePassword` set: `CustomUserDetailsService` gives them no roles and `JwtAuthenticationFilter` refuses everything except changing the password. CORS origins and methods are hardcoded in `WebSecurityConfig`; `PATCH` is not allowed, so use `PUT` or `POST` for updates called from the browser.

### Reporting

`ReportingDispatcher` maps `ReportSource` to `ReportProvider` beans. A provider only returns a `ReportTable` (columns and rows); `ReportRenderer` turns any table into PDF, Excel, CSV or JSON. To add a report, add an enum value and a `@Service` provider in `core/reporting/provider/impl`, backed by a paged query whose selected fields are in column order.

`CentralReportingService` decides whose data is included: callers with `REPORT_GEN` and super admins see everyone's, all others only their own. Providers must apply the `ownerId` they receive, or return true from `isStaffOnly()`. Land Certificate of Occupancy, ground rent and statutory reports are separate (`/api/report/lands`).

### File storage

Uploads are limited to 1 MB per file and 10 MB per request (`spring.servlet.multipart.*`).

`FileStorageUtil` writes generated permit PDFs to the local `uploads/` directory. Customary land documents are stored in the database (`land_document`, via `LandDocumentService`) and served at `/api/land/customary/{formId}/documents/{field}`. The CofO, statutory allocation and ground rent uploads write to `/opt/uploads/...` on local disk. The statutory application methods still use `StorageService` (`CloudStorageService`), but their endpoints are commented out. `CloudStorageService` is not a bucket: it commits each file through the GitHub contents API to `feature-update`, the deploy branch of a public repo. Don't use it for new uploads.

### Database

There are two connections and one is used at a time, with nothing copied between them: MySQL (`application.properties`, the fallback) and PostgreSQL (`application-postgres.properties`). Each has its own migrations: `db/migration` for MySQL and `db/postgres` for PostgreSQL (`V1__schema.sql` is the whole schema, `V2__reference_data.sql` the permissions, LGAs and wards). Every entity change needs a migration in `db/postgres` (never edit one that has run); `PostgresApplicationTest` validates the entities against them and fails otherwise. A new permission or a new value in an enum column (PostgreSQL also has CHECK constraints, on ordinals too) needs one in both folders.

Code must work on both:
- No `columnDefinition` or `@Lob`; use `@Column(length = ...)` (16777215 for files, `Length.LONG32` for long text).
- In JPQL, write optional date filters as `CAST(:start AS LocalDateTime) IS NULL`; PostgreSQL rejects an untyped null date.
- PostgreSQL compares text case-sensitively, so look up emails with `lower(...)` on both sides.
- `user` is reserved in PostgreSQL (quoted by `hibernate.auto_quote_keyword`; write `"user"` in SQL).

The first global admin on PostgreSQL is set by `docs/sql/postgres_first_global_admin.sql`. The rest of this section is about MySQL.

Flyway (`src/main/resources/db/migration/`) and Hibernate `ddl-auto=update` are both active, so entity changes alter the schema even without a migration. `V5__permit_registry.sql`, the settings migration and V6 are referred to here but missing from the repository. The latest are `V7__demand_notice_permissions.sql` and `V8__transport_vehicle_licence.sql`, so number a new one V9 or higher even if those files are absent from your checkout. `validate-on-migrate` is on: a database that has already run V5 or V6 should fail validation at startup while a higher-numbered file is present and those two are missing. Both V7 and V8 also drop Hibernate's CHECK constraint on `payments.service_type`: Hibernate creates such checks for enum columns stored as text and `ddl-auto=update` never widens them, so a new value appended to such an enum (`ServiceType`, `SignatoryKey`, `VehicleCategory`) needs the same. Name migrations `V<n>__<description>.sql` with a **double** underscore, and create in the migration any column or table it backfills (as `V5__permit_registry.sql` does), since Hibernate only adds them after Flyway has run; `V4_insert_user_staff_role.sql` has a single one, so Flyway does not recognise it as a migration. `DefaultAccessInitializer` creates the roles it was meant to add. `BusinessCategoryInitializer` adds the default business categories (`BusinessType`) at startup when no category has a name. Role permissions are read from `roles_permissions` (Hibernate's join table), not the `role_permissions` table that V2 and V4 fill. User roles are in `user_roles` (`users_id`, `roles_id`, Hibernate's columns next to V1's unused `user_id`/`role_id`), which has a unique key on the pair since V6, so never add a role a user already holds. `docs/sql/` holds scripts that are run by hand, not by Flyway. An empty database cannot be migrated from scratch: V3 seeds tables that only Hibernate creates, after Flyway has run.
