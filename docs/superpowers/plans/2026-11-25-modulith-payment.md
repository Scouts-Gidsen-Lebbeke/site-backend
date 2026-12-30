# Modulith Payment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract a `payment` module that owns one `payment` table, the checkout providers and the Mollie webhook. It publishes `PaymentCompleted`, `PaymentCanceled` and `PaymentRefunded`, and the legacy membership, activity and event code reacts to them through listener use cases. `PaymentService<T>` goes away.

**Architecture:** Same layout as plans 1–4. `payment` is a strict module that depends only on `shared`. Owners are identified by a free-string `ownerType` plus an `ownerId`, so `payment` knows none of its callers. Owners keep their own `paid` flag and `price`, because their queries, limits, certificates and Belcotax all filter on them. `payment` holds the provider-side state: amount, description, provider id and status. Events go through the Spring Modulith JPA publication registry, and listeners run async after commit.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Modulith 2.1.3 (+ `spring-modulith-starter-jpa`), Hibernate, Flyway, MariaDB, Mollie client 4.6.4, JUnit 5, Mockito (BDD), AssertJ, Awaitility (already transitive through `spring-modulith-test`), Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-25-modulith-ddd-design.md` (rollout step 5). Read `docs/superpowers/handover/2026-11-25-modulith.md` too.

## Global Constraints

- No code comments except `// TODO:`. Drop KDoc from files you move.
- Tests follow `.claude/rules/testing.md`:
  - backtick `should … when …` names, with `// given` / `// when` / `// then`
  - BDDMockito, AssertJ and test mothers
  - no per-class `@MockitoBean` and no extra contexts
  - test classes go in the production class's package, and mothers move with their entity into `<module>/domain`
- REST contract unchanged. The three legacy webhook paths keep working (spec: "Keep the Mollie webhook URL unchanged so in-flight payments still resolve").
- Schema changes only through new Flyway migrations: `V2__payment_table.sql`, `V3__event_publication.sql`. Table names stay as they are, and owners' `payment_id` columns stay in place (unmapped) until a later migration drops them after prod is verified.
- `payment` → `allowedDependencies = ["shared"]`.
- Strict modules import only their own packages, other modules' **root** packages and `shared`.
- `ModularityTest` fails on violations whose source is a strict module, on cycles through one, and on unrecognised wording. Add `"payment"`.
- Event listeners never call authenticated Groepsadmin endpoints (spec). The only Groepsadmin call reachable from a payment listener is the public `LidAanvraag` one.
- Maven: `/c/Users/robin/.m2/wrapper/dists/apache-maven-3.9.11-bin/6mqf5t809d9geo83kj4ttckcbc/apache-maven-3.9.11/bin/mvn.cmd`. Docker must be running. Run `mvn clean` after moves. Run the full suite once per task. It's memory heavy, so if it's killed, report that and don't loop.
- Branch `refactor/modulith-payment`, based on `refactor/modulith-people`.
  - Stage by explicit path and never push.
  - Never stage `images/`, `src/main/resources/openapi/_merged_spec.yaml` or the owner's `groepsadmin.yaml` change.
  - Use `git mv`.
  - Don't sed-rewrite string literals in `ViolationFilterTest.kt`.

## Decisions made in this plan (open to owner correction)

- **`ownerType` is a free `String`.** The constants live with the owners: `Membership.PAYMENT_OWNER = "MEMBERSHIP"`, `ActivityRegistration.PAYMENT_OWNER = "ACTIVITY_REGISTRATION"`, `EventRegistration.PAYMENT_OWNER = "EVENT_REGISTRATION"`. The backfill uses the same strings.
- **Owners keep `paid` and `price`.** A listener flips `paid` when the event arrives. That keeps every repository query (`where paid ...`), the registration limit, certificates and Belcotax untouched, and matches the spec's `membership.markPaid()`.
- **The legacy `entity.Payment` superclass is renamed `entity.Purchase`** (id, paid, price, `getDescription()`, `markPaid()`, `markRefunded()`) and loses `paymentId`. That avoids two classes called `Payment`. The membership and activity steps inline it. `PaymentTestMother` keeps its name and drops `paymentId`.
- **Free registrations stay synchronous and create no payment row.** The owner marks the registration paid, sends the confirmation in the request and redirects to `PaymentApi.confirmationUrl(...)`, as today. The backfill skips rows without a `payment_id`.
- **The refund amount travels in `PaymentRefunded.refundedAmount`** (`amount - refundCost`, at least 0), so owners no longer call `getRefundCost`. When the provider refuses a refund, the owner removes the registration right away and mails a refunded amount of `0.0`, which is what today's formula yields on that path.
- **Payment rows are kept with their final status** (`CANCELED`, `REFUNDED`) instead of being deleted, so a repeated webhook is a no-op rather than a "not found".
- **New checkouts call back on `/api/payments/updatePayment`.** `/memberships/updatePayment`, `/activities/updatePayment` and `/events/updatePayment` map onto the same handler, which looks payments up by provider id only. Refunds of old payments call back on the URL the payment was created with, so these aliases stay until no pre-migration payment can be refunded any more.
- **`MarkMembershipPaid` calls `acceptRegistration` (the `LidAanvraag` call) last, just before the mail.** `MailService.send()` swallows its own errors, so a redelivery can only follow a failure before or inside that call. A recorded "request sent" flag (the spec's idempotency rule) is left to the membership step.
- **`@EnableAsync` is added to `AppConfig`**, otherwise `@ApplicationModuleListener` runs in the publishing thread. `spring.modulith.events.republish-outstanding-events-on-restart: true` goes in the base `application.yml`.

## Review Focus

1. **Repeated or out-of-order webhooks.** A second `PAID` for a paid payment publishes nothing, a `CANCELLED` for a paid payment fails with 400, and an unknown provider id returns 200 and changes nothing. Pinned in `UpdatePaymentStatusTest` (Task 2).
2. **Backfill correctness.** Paid rows become `PAID` and unpaid rows with a provider id become `OPEN`. Rows without a provider id are skipped, and amounts and owner ids match. Pinned in `PaymentBackfillMigrationTest` (Task 1).
3. **Legacy webhook paths still resolve.** A Mollie callback on `/activities/updatePayment` for a backfilled payment still marks the registration paid. Pinned in `PaymentWebhookControllerTest` (Task 2).
4. **Listener redelivery.** `MarkActivityRegistrationPaid`, `MarkEventRegistrationPaid` and `MarkMembershipPaid` do nothing for an owner that's already paid, and every listener ignores other owner types and missing owners. Pinned in each listener's test (Task 2).
5. **Mocked provider ids are unique.** Two checkouts in one test context don't hit `uk_payment_provider_payment_id`. Pinned in `PaymentApiImplTest` via `MockedCheckoutProvider` (Task 2).

---

### Task 1: `payment` table, backfill and event registry

**Files:**
- Create: `src/main/resources/db/migration/V2__payment_table.sql`, `src/main/resources/db/migration/V3__event_publication.sql`
- Create: `payment/PaymentModule.kt` (`allowedDependencies = ["shared"]`), `payment/domain/Payment.kt`, `payment/domain/PaymentStatus.kt`, `payment/domain/PaymentRepository.kt`
- Modify: `pom.xml` (+ `org.springframework.modulith:spring-modulith-starter-jpa`, version from the BOM), `shared/config/AppConfig.kt` (+ `@EnableAsync`), `src/main/resources_filtered/application.yml` (+ `spring.modulith.events.republish-outstanding-events-on-restart: true`), `ModularityTest.STRICT_MODULES` (+ `"payment"`)
- Test: `src/test/kotlin/be/sgl/backend/shared/config/PaymentBackfillMigrationTest.kt` (`@IntegrationTest`), `payment/domain/PaymentTestMother.kt`, `payment/domain/PaymentRepositoryTest.kt`. Update `FlywayBaselineTest` so it expects versions `1`, `2`, `3` applied.

**Interfaces:**
- Produces:
  ```kotlin
  enum class PaymentStatus { OPEN, PAID, REFUNDING, REFUNDED, CANCELED }
  @Entity class Payment : Auditable {
      id: Int?; ownerType: String; ownerId: Int; amount: Double; description: String
      providerPaymentId: String?; status: PaymentStatus  // @Enumerated(STRING)
  }
  interface PaymentRepository : JpaRepository<Payment, Int> {
      fun findByProviderPaymentId(providerPaymentId: String): Payment?
      fun findByOwnerTypeAndOwnerId(ownerType: String, ownerId: Int): Payment?
  }
  ```
- `V2__payment_table.sql`:
  - creates `payment` with the `Auditable` columns (`created_by`, `created_date`, `last_modified_by`, `last_modified_date`, `version int not null`), `owner_type varchar(50) not null`, `owner_id int not null`, `amount double not null`, `description varchar(255) not null`, `provider_payment_id varchar(255) null`, `status varchar(20) not null`, plus `uk_payment_owner unique (owner_type, owner_id)` and `uk_payment_provider_payment_id unique (provider_payment_id)`
  - inserts from `membership` (`'MEMBERSHIP'`, description `concat('Lidgeld ', <period start> , ' - ', <period end>)` with dates formatted like `belgian()`), `activity_registration` (`'ACTIVITY_REGISTRATION'`, description = `activity.name`) and `event_registration` (`'EVENT_REGISTRATION'`, description = `event.name`)
  - copies the audit columns and `version`; `status = if(paid, 'PAID', 'OPEN')`
  - only rows `where payment_id is not null`
  - plain `insert … select`, no `ignore`, so a duplicate provider id fails the migration loudly
- `V3__event_publication.sql`: the table `JpaEventPublication` maps in Modulith 2.1.3 (`id`, `listener_id`, `event_type`, `serialized_event`, `publication_date`, `completion_date`, `status`, `completion_attempts`, `last_resubmission_date`, plus an index on `completion_date`). Take the column types from the entity in the `spring-modulith-events-jpa` jar, and adjust until `ddl-auto: validate` passes in the test context.

- [ ] **Step 1: Write the failing tests:**
  - `PaymentBackfillMigrationTest`: connect as root to the test MariaDB container (inject the `MariaDBContainer<*>` bean; the root password equals the container password), create a fresh database `payment_backfill`, run `Flyway.configure().dataSource(...).target("1")`, seed it with JDBC, then migrate to `"2"`.
    - `should create paid payment when membership was paid`
    - `should create open payment when registration has provider id but is unpaid`
    - `should skip rows without provider id`
    - `should copy amount owner id and description when backfilling activity registrations`
    - `should fail when two registrations share a provider id`
  - `PaymentRepositoryTest` (`@IntegrationTest`): `should find payment by provider id` and `should find payment by owner`
  - `FlywayBaselineTest`: `should run every migration when the database is empty` now expects `1`, `2`, `3`
- [ ] **Step 2: Run.** Command: `mvn test -Dtest='PaymentBackfillMigrationTest,PaymentRepositoryTest,FlywayBaselineTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** the migrations, entity, repository, dependency, `@EnableAsync` and property. Add `"payment"` to `STRICT_MODULES`.
- [ ] **Step 4: Verify.** Command: `mvn clean test -Dtest='PaymentBackfillMigrationTest,PaymentRepositoryTest,FlywayBaselineTest,ModularityTest'`. Expected: PASS. Then run `mvn test`. Expected: all green, and the context starts with `validate` against `payment` and `event_publication`.
- [ ] **Step 5: Commit.** Message: `Add payment table with backfill and event registry`.

---

### Task 2: Payment module API, webhook and owner listeners

**Files:**
- Create in `payment/` (root, public): `PaymentApi.kt`, `CheckoutRequest.kt`, `Customer.kt`, `PaymentUrl.kt`, `PaymentEvents.kt` (`PaymentCompleted`, `PaymentCanceled`, `PaymentRefunded`)
- Create: `payment/application/PaymentApiImpl.kt`, `payment/application/UpdatePaymentStatus.kt`, `payment/web/PaymentWebhookController.kt`
- Move to `payment/application/`: `service/payment/CheckoutProvider.kt`, `MollieCheckout.kt`, `PayconiqCheckout.kt`, `entity/SimplifiedPaymentStatus.kt`. Move `config/PaymentConfig.kt` to `payment/application/PaymentConfig.kt`.
- Delete: `service/payment/PaymentService.kt`, `repository/PaymentRepository.kt`, `dto/Customer.kt`, `dto/PaymentUrl.kt`
- Rename: `entity/Payment.kt` → `entity/Purchase.kt` (drop `paymentId`)
- Create (legacy, `@Usecase`, each listener method `@ApplicationModuleListener` and filtering on its owner's `PAYMENT_OWNER`):
  - `service/membership/MarkMembershipPaid.kt`, `service/membership/RemoveCanceledMembership.kt`
  - `service/registrable/activity/MarkActivityRegistrationPaid.kt`, `RemoveCanceledActivityRegistration.kt`, `RemoveRefundedActivityRegistration.kt`
  - `service/registrable/event/MarkEventRegistrationPaid.kt`, `RemoveCanceledEventRegistration.kt`, `RemoveRefundedEventRegistration.kt`
  - `dto/Customers.kt`: `fun customerOf(user: User) = Customer(user.getFullName(), user.email, user.customerId)`
- Modify:
  - `MembershipService`, `ActivityRegistrationService`, `EventRegistrationService`: stop extending `PaymentService`, rename `paymentRepository` to the owner's repository name, take `PaymentApi`, and delegate the old `handlePayment*` bodies to the new use cases
  - the three owner repositories drop `PaymentRepository<T>` / `getByPaymentId`
  - `MembershipController`, `ActivityRegistrationController`, `EventRegistrationController`: drop their `updatePayment` endpoints and import `PaymentUrl` from `be.sgl.backend.payment`
  - `Membership`, `ActivityRegistration`, `EventRegistration`: add `companion object { const val PAYMENT_OWNER = "…" }`
  - `src/test/.../shared/config/MockedCheckoutProvider.kt` and `TestConfigurations.kt`: implement the new `CheckoutProvider`. Provider ids become `"PAID-<uuid>"`, and `getPaymentStatusById` parses the part before the first `-`.
- Tests:
  - move `MollieCheckoutTest` to `payment/application` and retarget it to `payment.domain.Payment`
  - replace `PaymentServiceTest` with `UpdatePaymentStatusTest`
  - new: `PaymentApiImplTest`, `payment/web/PaymentWebhookControllerTest` (`@IntegrationTest`), and one test per new legacy use case
  - in `MembershipServiceTest`, `ActivityRegistrationServiceTest` and `EventRegistrationServiceTest`, move the `handlePayment*` cases into the use-case tests and stub `PaymentApi` instead of `CheckoutProvider`

**Interfaces:**
- Consumes: `Payment`, `PaymentStatus`, `PaymentRepository` (Task 1).
- Produces (root package `be.sgl.backend.payment`):
  ```kotlin
  interface PaymentApi {
      fun startCheckout(request: CheckoutRequest): String
      fun checkoutUrlOf(ownerType: String, ownerId: Int): String
      fun confirmationUrl(domain: String, payableId: Int?, ownerId: Int): String
      fun refund(ownerType: String, ownerId: Int): Boolean
  }
  data class CheckoutRequest(val ownerType: String, val ownerId: Int, val amount: Double, val description: String,
                             val customer: Customer, val domain: String, val payableId: Int?)
  data class Customer(val name: String, val email: String, val id: String? = null)
  data class PaymentUrl(val url: String)
  data class PaymentCompleted(val ownerType: String, val ownerId: Int)
  data class PaymentCanceled(val ownerType: String, val ownerId: Int)
  data class PaymentRefunded(val ownerType: String, val ownerId: Int, val refundedAmount: Double)
  ```
- `CheckoutProvider` (internal to `payment.application`):
  ```kotlin
  interface CheckoutProvider {
      fun createRedirectUrl(domain: String, payableId: Int?, ownerId: Int): String
      fun createCheckoutUrl(customer: Customer, payment: Payment, domain: String, payableId: Int?): String  // sets payment.providerPaymentId
      fun getCheckoutUrl(payment: Payment): String
      fun getPaymentStatusById(providerPaymentId: String): SimplifiedPaymentStatus
      fun refundPayment(payment: Payment): Boolean
      fun getRefundCost(payment: Payment) = 1.0
  }
  ```
  `MollieCheckout`: the redirect is `$baseUrl/$domain/confirmation.html?id=<payableId>&order_id=<ownerId>`, the metadata is `order_id = ownerId`, the webhook is `$publicBaseUrl/api/payments/updatePayment`, and `refundPayment` checks `status == PAID` in place of `paid`.
- `PaymentApiImpl`:
  - `startCheckout` checks that no payment exists for the owner, saves an `OPEN` payment, asks the provider for the checkout URL, saves the provider id and returns the URL
  - `checkoutUrlOf` throws `IllegalStateException` when the owner has no payment
  - `confirmationUrl` delegates to `createRedirectUrl`
  - `refund` returns false when the owner has no payment, checks `status == PAID`, and on a provider `true` sets `REFUNDING`
- `UpdatePaymentStatus.execute(providerPaymentId: String)`, `@Transactional`, publishes through `ApplicationEventPublisher`:
  - unknown id: log a warning, return
  - `PAID`: skip if already `PAID`, else set `PAID` and publish `PaymentCompleted`
  - `CANCELLED`: `check(status != PAID) { "This payment should never have been marked as paid!" }`, skip if already `CANCELED`, else set `CANCELED` and publish `PaymentCanceled`
  - `REFUNDED`: skip if already `REFUNDED`, else set `REFUNDED` and publish `PaymentRefunded(…, (amount - checkoutProvider.getRefundCost(payment)).coerceAtLeast(0.0))`
  - `ONGOING`: nothing
- `PaymentWebhookController`: `@Public`, `@PostMapping(["/payments/updatePayment", "/memberships/updatePayment", "/activities/updatePayment", "/events/updatePayment"], consumes = [APPLICATION_FORM_URLENCODED_VALUE])` with `@RequestParam id: String`. It returns 200 with no body and carries over the OpenAPI docs from the old endpoints.
- Legacy use cases. Each listener method loads its owner by id and returns when the owner is missing. Each `execute` holds the old `handlePayment*` body.
  - `MarkActivityRegistrationPaid.execute(registration: ActivityRegistration)`: returns if already paid; otherwise `markPaid()`, save, and the confirmation mail when `sendConfirmation`. Also called by the free-registration path in place of `handlePaymentPaid`. The same shape applies to `MarkEventRegistrationPaid`.
  - `RemoveCanceledActivityRegistration` / `RemoveCanceledEventRegistration`: delete the registration.
  - `RemoveRefundedActivityRegistration.execute(registration, refundedAmount: Double)`: delete the registration and send the cancel mail with `price = refundedAmount`. Also called by `refundOrRemove` when there is no refund or the provider refuses one, with `0.0`. The same shape applies to the event version.
  - `MarkMembershipPaid.execute(membership: Membership)`: returns if already paid; otherwise `markPaid()`, save, start the branch's sync role through `RoleAssigner`, call `acceptRegistration` when the user has no username, then send the mail. Same templates and parameters as today.
  - `RemoveCanceledMembership`: delete the membership, then delete the user when `username == null`.
- Owner services:
  - `createMembershipForUser` and both registration flows call `paymentApi.startCheckout(CheckoutRequest(Membership.PAYMENT_OWNER, membership.id!!, membership.price, membership.getDescription(), customerOf(user), "memberships", currentPeriod.id))`, and the same with `"activities"` / `"events"`
  - the free path returns `paymentApi.confirmationUrl(...)`
  - `getCheckoutUrl(...)` becomes `paymentApi.checkoutUrlOf(...)`
  - `refundOrRemove`: `if (price > 0 && paymentApi.refund(OWNER, id)) { markRefunded(); save } else removeRefunded.execute(registration, 0.0)`

- [ ] **Step 1: Write the failing tests:**
  - `UpdatePaymentStatusTest`
    - `should publish completed and mark paid when provider reports paid`
    - `should publish nothing when paid payment is reported paid again`
    - `should publish canceled when provider reports cancelled`
    - `should throw when paid payment is reported cancelled`
    - `should publish refunded with amount minus refund cost when provider reports refunded`
    - `should clamp refunded amount to zero when refund cost exceeds amount`
    - `should do nothing when provider id is unknown`
    - `should do nothing when payment is ongoing`
  - `PaymentApiImplTest`
    - `should save open payment with provider id when starting checkout`
    - `should throw when owner already has a payment`
    - `should give different provider ids when starting two checkouts` (with `MockedCheckoutProvider`)
    - `should mark refunding when provider refunds`
    - `should return false when owner has no payment on refund`
    - `should throw when refunding unpaid payment`
    - `should throw when owner has no payment on checkout url`
  - `PaymentWebhookControllerTest` (`@IntegrationTest`; await with Awaitility up to 10 s)
    - `should mark activity registration paid when legacy activities path reports paid`
    - `should mark membership paid when payments path reports paid`
    - `should return 200 when provider id is unknown`
  - one class per legacy use case:
    - the old `handlePayment*` assertions (mail template and parameters, role started, `acceptRegistration` only for a user without a username, user deleted on cancel only without a username)
    - `should do nothing when owner is already paid`
    - `should ignore events for other owner types`
    - `should do nothing when owner no longer exists`
  - `ActivityRegistrationServiceTest` / `EventRegistrationServiceTest`:
    - `should remove and mail zero refund when provider refuses refund`
    - `should mark refunded when provider accepts refund`
- [ ] **Step 2: Run.** Command: `mvn test -Dtest='UpdatePaymentStatusTest,PaymentApiImplTest,PaymentWebhookControllerTest,Mark*PaidTest,Remove*Test'`. Expected: FAIL.
- [ ] **Step 3: Implement** the moves, the API, the webhook, the use cases and the service changes above.
- [ ] **Step 4: Verify the boundary.** Command: `mvn clean test -Dtest=ModularityTest`. Expected: PASS. Then run `grep -rn "import be.sgl.backend\.\(controller\|service\|repository\|entity\|dto\)\." src/main/kotlin/be/sgl/backend/payment`. Expected: no matches. Then run `grep -rn "PaymentService\|getByPaymentId\|paymentId" src/main/kotlin`. Expected: only `providerPaymentId` in `payment/`.
- [ ] **Step 5: Run the full suite.** Command: `mvn test`. Expected: all green.
- [ ] **Step 6: Commit.** Message: `Extract payment module with payment events`.

---

### Task 3: Docs and full build

**Files:** `CLAUDE.md` and `docs/superpowers/handover/2026-11-25-modulith.md`.

`CLAUDE.md` changes:
- migrated modules list + `payment`
- the Payments bullet: providers now live in `payment.application`, and owners react to payment events
- `TestConfigurations` now replaces `CheckoutProvider` with `MockedCheckoutProvider`, whose provider ids carry the status

The handover update covers:
- plan 5 status, branch and commits
- rollout step "payment" marked done
- the decisions above
- PR notes: the new webhook path `/payments/updatePayment` with the three legacy aliases kept; listeners are now async after commit, so confirmation mails and role assignment arrive moments after the webhook returns; payment rows are kept with their final status
- still open:
  - a later migration that drops `payment_id` from `membership`, `activity_registration` and `event_registration` once prod is verified
  - the `LidAanvraag` idempotency record for the membership step
  - `Purchase` and `Payable` to be inlined by the membership and activity steps
- before deploy: prod's DB user also needs CREATE TABLE for `payment` and `event_publication`
- next action: plan 6 (membership)

- [ ] **Step 1: Update both docs.**
- [ ] **Step 2: Run the full build.** Command: `mvn clean package`. Expected: BUILD SUCCESS.
- [ ] **Step 3: Commit.** Message: `Update docs for payment module`.
