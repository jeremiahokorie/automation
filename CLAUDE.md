# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Development Commands

- **Build project**: `./mvnw clean install` (Requires `GITHUB_ACTOR` and `GITHUB_TOKEN` env vars for GitHub Packages authentication via `settings.xml`)
- **Run application**: `./mvnw spring-boot:run`
- **Run all tests**: `./mvnw test`
- **Run a single test**: `./mvnw test -Dtest=ClassName`
- **Run tests in a package**: `./mvnw test -Dtest=com.automation.core.module.*`

## Architecture Overview

This is a Spring Boot 3.4.5 application using Java 17, organized with a domain-driven layered architecture.

### Project Structure
- `com.automation.core`: Contains business logic divided into domain modules (e.g., `abiaid`, `commerce`, `health`, `lands`, `revenue`, `education`, `inspection`, `tracking`, `wardactivity`, etc.).
    - **Layered Pattern**: Each domain strictly follows:
        - `controller`: REST API endpoints.
        - `service`: Business logic interfaces (Implementations in `serviceImpl` or alongside).
        - `repository`: Spring Data JPA interfaces.
        - `model`: JPA entities.
        - `dto`: Strictly split into `dto.request` and `dto.response` sub-packages.
- `com.automation.core.global`: Centralizes cross-cutting concerns:
    - **Auth & User Mgmt**: JWT-based authentication, Roles, and Permissions.
    - **Approval System**: A global `Approval` model used by various domains to manage workflow states.
    - **Verification**: Global verification services.
- `com.automation.core.reporting`: Implements a Provider pattern. `ReportingDispatcher` routes requests to `ReportProvider` implementations based on the `ReportSource` enum.
- `com.automation.config`: Global configuration (Security, JWT, Email, App settings).
- `com.automation.util`: Utility classes, constants, and integration clients (Feign).
- `com.automation.events`: Async notifications via Spring `@EventListener` (Email/SMS).

### Technical Stack
- **Framework**: Spring Boot 3.4.5 / Java 17
- **Database**: MySQL (8.0+) with Flyway migrations (`src/main/resources/db/migration/`).
- **Security**: Spring Security + JWT (`jjwt`).
- **API Docs**: SpringDoc OpenAPI / Swagger (`/swagger-ui.html`).
- **Storage**: File-based storage managed via `StorageService` (Local/Cloud implementations).
- **Libraries**: `iTextPDF` / `pdfbox`, `OpenFeign`, `Lombok`, `Thymeleaf` / `FreeMarker`.

## Common Development Tasks

### Adding a New Domain Module
1. Create a package under `com.automation.core.<module_name>`.
2. Implement the layers: `model` $\rightarrow$ `repository` $\rightarrow$ `service` $\rightarrow$ `dto` $\rightarrow$ `controller`.
3. **Crucial**: Place DTOs in `dto.request` or `dto.response`.

### Implementing a New Report
1. Add a new entry to the `ReportSource` enum.
2. Create a `ReportProvider` implementation defining `getSource()` and `generateReport()`.
3. `ReportingDispatcher` automatically detects the provider via Spring DI.

### Sending Notifications
1. Publish an `EmailNotificationEvent` or `SmsNotificationEvent` using `ApplicationEventPublisher`.
2. `NotificationService` handles the event via `@EventListener`.

### Database Migrations
- Use Flyway scripts in `src/main/resources/db/migration/` using the `V<Version>__<Description>.sql` format.

## Workflow & Branching Policy

- **Branch-First Development:** Verify the current branch before any code changes.
- **Constraint:** Do not apply changes directly to `main`, `master`, `staging`, `development`, or `pre-development`.
- **Requirement:** Use dedicated branches: `feature/description` or `fix/issue-name`.
- **Workflow:** Assess task $\rightarrow$ Check branch $\rightarrow$ Create/Switch branch $\rightarrow$ Implement.
