## What this is
The Kotlin/Spring Boot 4 backend (Java 21, Maven) for the Scouts & Gidsen Lebbeke website. It handles members, memberships, activities/events and their registrations and payments, calendars, news, and Belcotax tax forms. The REST API runs under the `/api` context path, and Swagger UI is served at `/api/` (API docs at `/api/api-docs`).

## Commands
There is no `mvnw` script (only `.mvn/wrapper`), so use a system `mvn`.

- Build: `mvn clean package` (this is what CI runs, tests included)
- Regenerate code only: `mvn generate-sources` (see "Generated code")
- All tests: `mvn test`. Integration tests use Testcontainers (MariaDB), so **Docker must be running**.
- One test class: `mvn test -Dtest=ValidateAndCreateActivityRegistrationTest`
- One test method: `mvn test -Dtest=ValidateAndCreateActivityRegistrationTest#methodName`
- Local infrastructure: `docker compose up -d` (from `compose.yaml`: MariaDB on host port 3308, MailHog SMTP on 1025 with UI on 8025, Keycloak on 8090)
- Run locally: `mvn spring-boot:run -Dspring-boot.run.profiles=local`. The `local` profile points at the compose services; Flyway builds the schema and Hibernate only validates it. `init/init.sql` only creates the databases. A local schema that has tables but no Flyway history makes startup fail: drop and recreate the local `application` database.
- `compose-local.yml` runs the backend plus MariaDB in Docker. `compose-prod.yml` is the production deploy file.

## Configuration
- Application YAML lives in `src/main/resources_filtered/` (Maven-filtered, so `@project.version@` is substituted). Profiles: `local`, `dev`, `prod`; tests use `test` (`src/test/resources/application-test.yml`).
- Base config leaves secrets blank and expects env vars: `SPRING_DATASOURCE_*`, `SPRING_MAIL_*`, `SPRING_APPLICATION_BASE-URL`, `KEYCLOAK_RESOURCE`, `ORGANIZATION_EXTERNAL_ID`, `ORGANIZATION_API-KEY_MOLLIE`, `BELCOTAX_PRIVATE_KEY` (base64 PKCS#8 RSA key; when set, its public key is served at `/api/belcotax/oauth/jwks`), `BELCOTAX_CLIENT_ID`, `BELCOTAX_ENVIRONMENT` (`acceptance` by default, or `production`), `BELCOTAX_API_URL` (required for production).
- **Feature switching by property presence** (`shared/util/Conditionals.kt`): `@WhenNotBlank("prop")` registers a bean only when the property is set. Two modes are built on it:
  - `@ForExternalOrganization` (when `organization.external.id` is set): Groepsadmin (Scouts en Gidsen Vlaanderen) is the master of user data. The `groepsadmin` module plugs into three SPIs in other modules' root packages, and its sync use cases in `groepsadmin/application/usecase` are annotated `@ExternalUsecase`:
    - people `RegistrationAcceptor`: `GroepsadminRegistrationAcceptor` (external), `InternalRegistrationAcceptor` (internal)
    - people `CheckForInitialRun`: implemented in `groepsadmin` (external) and in `access` (internal)
    - access `ExternalRoleSync`: `GroepsadminRoleSync` (external), `NoExternalRoleSync` (internal)
  - `@ForInternalOrganization` (when it is blank): user data stays local through the internal implementations of those SPIs.
  - Payments: `MollieCheckout` is active when `organization.api-key.mollie` is set (a Mollie `Client` bean exists). `PayconiqCheckout` is a stub. Both implement `CheckoutProvider` and live in `payment.application`. The `payment` module owns the `payment` table and the Mollie webhook, and publishes `PaymentCompleted`, `PaymentCanceled` and `PaymentRefunded`. Memberships and registrations react in listener use cases (async, after commit) and keep their own `paid` flag.
  When you add behavior that depends on the external/internal mode or on a payment provider, use these annotations rather than runtime `if` checks.

## Architecture
Package root: `be.sgl.backend`. The code is a Spring Modulith modular monolith (design: `docs/superpowers/specs/2026-11-25-modulith-ddd-design.md`).

- **Modules** (`shared`, `setting`, `news`, `organization`, `access`, `calendar`, `shop`, `people`, `payment`, `membership`, `activity`, `groepsadmin`, `belcotax`): each direct sub-package of `be.sgl.backend` is a module. Its root package is the public API (interfaces such as `SettingApi`, shared enums, events); the sub-packages are internal: `web` (controllers, with their request/response DTOs in `web.dto`), `application` (services, API implementations and helpers, with the use cases in `application.usecase`) and `domain` (enums, module exceptions and non-entity models, with entities and mapped superclasses in `domain.entity` and repositories in `domain.repository`). Other modules use only the root package, reference other modules' aggregates by ID, and never touch their entities or repositories. Each module declares its permitted dependencies in a `<Name>Module.kt` (`@PackageInfo @ApplicationModule(allowedDependencies = [...])`); `ModularityTest` fails when a module lacks it.
- **`shared`** is an open module for cross-cutting code (config, security, util, exceptions, alerts, mail, images, SSE, `Auditable`, `RoleLevel`), including the technical controllers for backgrounds, images, mails and streams. It must not depend on any domain code; it asks for what it needs through SPIs that domains implement (`UserLevelProvider`, `DefaultSenderProvider`).
- **Boundaries are tested**: `ModularityTest` runs Modulith's `verify()` on every module, without exceptions. Never work around a violation with an allow-list. It also regenerates the module documentation in `docs/modules/`, so commit those changes when module dependencies change.
- **Schema**: Flyway owns the schema. Every change is a new `V<n>__<description>.sql` in `src/main/resources/db/migration` (V1 is the prod baseline); `ddl-auto` is `validate` in every profile. Only `dev` and `prod` baseline an existing schema at V1.

- **Use-case classes**: Besides `*Service` classes, business logic is split into single-purpose classes annotated `@Usecase` (a `@Component` alias in `shared/util/Usecase.kt`). Each one has an `execute(...)` method and a verb-phrase name, for example `ValidateAndCreateMembership` or `CreateCertificateForActivityRegistration`. Services orchestrate these. Follow this pattern for new non-trivial logic.
- **Security** (`shared/security/`): The app is a JWT resource server backed by Keycloak (Scouts en Gidsen Vlaanderen login). `SecurityConfig` permits every request at the filter level, so authorization is done **per endpoint** with the meta-annotations in `LevelSecurityService.kt`: `@Public`, `@OnlyAuthenticated`, `@OnlyStaff`, `@OnlyAdmin`. They compare the user's `RoleLevel`, looked up through `UserLevelProvider`. Every new endpoint needs one of these annotations.
- **Groepsadmin client**: Generated from `src/main/resources/openapi/*.yaml` into `be.sgl.backend.groepsadmin.client` (internal to the `groepsadmin` module) and wired in `groepsadmin/application/GroepsAdminConfig.kt` (`DynamicAuthApiClient` forwards the caller's bearer token).
- **Organization**: `OrganizationProvider` returns the cached OWNER and CERTIFIER organizations from the DB. Many flows (certificates, Belcotax) throw `IncompleteConfigurationException` if these are missing.
- **Documents and mail**: Certificates and forms fill the PDF templates in `src/main/resources/forms/` with PDFBox (`shared/util/PdfUtils.kt`). Emails are Thymeleaf templates in `src/main/resources/templates/`, sent by `MailService`. The Belcotax export (`belcotax/application/usecase/CreateDispatchLines` and `CreateFicheLine`) is a JSON Lines file, validated by `ValidateDispatchLines` against the unchanged official schemas in `src/main/resources/belcotax/`. A new schema version only needs a new `<year>/fiche_86.json`; a new income year also needs its year in `DispatchSchemas`. Submission through the Belcotax API exists only when `belcotax.api.client-id` is set: an admin logs in with FPS Finance (`BelcotaxLoginClient`, tokens stay in memory in `BelcotaxLogins`) and `CompleteSubmission` sends the file from the login callback. In the `acceptance` environment only uploaded test files can be sent, never member data.
- **i18n and errors**: Messages are in `messages.properties` / `messages_nl_BE.properties`. Throw `LocalizedException(messageKey, params)` for user-facing errors. `error-handling-spring-boot-starter` maps exceptions to HTTP statuses (`IllegalStateException` and `check(...)` failures become 400, `TODO()` becomes 418), as configured in `application.yml`.
- **Alerts**: `shared/alert/AlertLogger` emails operational alerts (`sgl.alert.*`, disabled in `local`).
- **Long-running admin operations** (such as user/member sync) stream progress with `SseEmitter` (`SseService`).

## Generated code
`mvn generate-sources` (which also runs on any build) produces:
- The Groepsadmin REST client: packages `be.sgl.backend.groepsadmin.client` (`ApiClient`), `.client.api` and `.client.model` (Java, RestClient, Jackson 3), from `src/main/resources/openapi/`

These end up under `target/`. Don't edit them. Change the spec and regenerate.

`src/main/openapi-templates/` overrides generator templates: required, non-nullable spec fields get JSpecify `@NonNull`, which Kotlin enforces (it ignores the generator's default `jakarta.annotation` ones). Optional fields stay platform types. To make a Groepsadmin field non-null in Kotlin, add it to the schema's `required` list in the YAML.

## Tests
- `@IntegrationTest` (`src/test/kotlin/.../shared/util/IntegrationTest.kt`) = `@SpringBootTest` + `test` profile + MockMvc + MariaDB and mail Testcontainers.
- `TestConfigurations` replaces `CheckoutProvider` with `MockedCheckoutProvider`, whose provider ids carry the status (`PAID-<uuid>`), so the webhook resolves to that status.
- Test data is built with Object Mothers in `*TestMother.kt` files, in the package of the class they build (entities: `<module>/domain/entity`). `PersistedUsers` saves users with or without an admin role for security tests. Reuse or extend them instead of building entities inline.

## Deployment
On a push to `main`, `.github/workflows/multi-env-build-push-deploy.yml` builds the jar, pushes a multi-arch image to `ghcr.io/<owner>/backend:latest`, then copies a generated `.env` and `compose-prod.yml` to the prod server over SSH and restarts it with `podman compose`. The Cloud Run steps in README.md (and its badge) are outdated.
