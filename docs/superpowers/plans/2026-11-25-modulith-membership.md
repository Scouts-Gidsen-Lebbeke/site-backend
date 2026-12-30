# Modulith Membership Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract the `membership` module (memberships, periods, restrictions, membership certificates). It references users and branches by ID only and publishes `MembershipPaid`, which `access` reacts to by assigning the branch's member role. Make the Groepsadmin registration request at-most-once.

**Architecture:** Same layout as plans 1–5. `membership` is a strict module with `allowedDependencies = ["shared", "people", "organization", "payment"]`. To make that possible, `people` and `organization` grow their root APIs first (Task 1). Legacy activity and Groepsadmin sync code switch from `MembershipRepository` to a small `MembershipApi`. The membership role assignment moves out of the payment listener into an `access` listener on `MembershipPaid`.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Modulith 2.1.3 (JPA event registry), Hibernate, Flyway, MariaDB, JUnit 5, Mockito (BDD), AssertJ, Awaitility, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-25-modulith-ddd-design.md` (rollout step 6, module map, example flow). Read `docs/superpowers/handover/2026-11-25-modulith.md` too.

## Global Constraints

- No code comments except `// TODO:`. Drop KDoc from files you move.
- Tests follow `.claude/rules/testing.md`:
  - backtick `should … when …` names, with `// given` / `// when` / `// then`
  - BDDMockito, AssertJ and test mothers
  - no per-class `@MockitoBean` and no extra contexts
  - test classes go in the production class's package, and mothers move with their entity into `<module>/domain`
- REST contract: JSON unchanged. The only allowed difference is the OpenAPI schema name of nested branch objects, which becomes `BranchSummary` (was `BranchBase`), as in plan 3.
- Modules reference each other's aggregates **by ID only**: `Membership.user`, `Membership.branch` and `MembershipRestriction.branch` become `userId` / `branchId`. Column names stay the same (`user_id`, `branch_id`), so no migration is needed for this.
- Schema changes only through new Flyway migrations. This plan adds exactly one: `V4__membership_registration_requested.sql`.
- Allowed dependencies:
  - `membership` → `["shared", "people", "organization", "payment"]`
  - `organization` → `["shared", "people", "setting"]`
  - `access` → `["shared", "organization", "people", "setting", "membership"]`
  - `people` stays `["shared"]`
- Strict modules import only their own packages, other modules' **root** packages and `shared`.
- Event listeners never call authenticated Groepsadmin endpoints. The public `LidAanvraag` call is allowed, and must happen at most once per membership.
- `ModularityTest`: add `"membership"`.
- Maven: `/c/Users/robin/.m2/wrapper/dists/apache-maven-3.9.11-bin/6mqf5t809d9geo83kj4ttckcbc/apache-maven-3.9.11/bin/mvn.cmd`. Docker must be running. Run `mvn clean` after moves. Run the full suite once per task. It's memory heavy, so if it's killed, report that and don't loop.
- Branch `refactor/modulith-membership`, based on `refactor/modulith-people` (which now contains the payment step).
  - Stage by explicit path and never push.
  - Never stage `images/`, `src/main/resources/openapi/_merged_spec.yaml` or the owner's `groepsadmin.yaml` change.
  - Use `git mv`.
  - Don't sed-rewrite string literals in `ViolationFilterTest.kt`.

## Decisions made in this plan (open to owner correction)

- **`UserDTO` moves to the `people` root package** as a public read model, built by `UserApi.findUserDtos`. `User.level` keeps its `@Formula` until the activity step, because legacy activity DTOs still build `UserDTO.of(user)` from the entity.
- **`OrganizationApi` arrives** with `owner()` and `representative()`. `GetRepresentativeForOwner` moves into `organization.application`. `Representative` moves to the `organization` root and holds `fullName` instead of the `User` entity. The legacy belcotax and activity certificate code switch to `representative.fullName`.
- **`MembershipPaid(membershipId, userId, branchId)` replaces the direct role assignment.** `access` assigns the branch's member role in `AssignMemberRoleOnMembershipPaid`, tolerating an existing assignment. This is the spec's example flow.
- **The registration request is at-most-once.** A new `membership.registration_requested` flag, backfilled from `paid`, is claimed by an atomic `update … where registration_requested = false` in its own transaction before the Groepsadmin call. A failed call raises the existing `MEMBERSHIP_REGISTRATION_REQUEST_FAILED` alert and is not retried automatically.
- **`Membership` stops extending the legacy `entity.Purchase`**, which a strict module may not import. It inlines `id`, `paid`, `price`, `markPaid()` and `getDescription()`. `Purchase` stays for the activity registrations.
- **No `setting` dependency for membership:** nothing in it reads settings. The spec lists `setting`; add it only when a caller appears.
- **Exceptions stay in `shared`:** `MembershipNotFoundException` and `MembershipPeriodNotFoundException` are already there.

## Review Focus

1. **Pricing is unchanged.** Reduction factor, sibling reduction (a sibling with a membership and no reduction) and the restriction precedence (time-branch > branch > time > base) give the same prices as before. Pinned by the moved `ValidateAndCreateMembershipTest`, unchanged in its assertions (Task 2).
2. **Payment to role.** A paid membership assigns the branch's member role through `access`, assigning twice is harmless, and a branch without a member role assigns nothing. Pinned in `AssignMemberRoleOnMembershipPaidTest` and an `@IntegrationTest` awaiting the role after the webhook (Task 2).
3. **The registration request runs at most once.** Redelivering `MembershipPaid` doesn't send a second `LidAanvraag`, a user with a username gets none, and a failure alerts. Pinned in `RequestRegistrationForNewMemberTest` and `MembershipRepositoryTest` (Task 3).
4. **JSON shape.** `GET /memberships/{id}` still returns `id`, `period{id,start,end}`, `branch{id,name,image}`, the full `user` object, `price`, `paid` and `createdDate`. A period's restrictions still carry `branch{id,name,image}`. Pinned in `MembershipControllerTest` and `MembershipPeriodControllerTest` (Task 2).
5. **Certificates.** Membership and activity certificates still carry the owner's name, address and email and the representative's full name and signature. Pinned in `CreateCertificateForMembershipTest`, `CreateCertificateForActivityRegistrationTest` and `OrganizationApiImplTest` (Tasks 1–2).

---

### Task 1: Widen the `people` and `organization` APIs

**Files:**
- Move: `people/web/UserDTO.kt` → `people/UserDTO.kt`. Update its imports in `people.web`, `dto/registrable/activity/ActivityRegistrationDTO.kt`, `dto/role/UserRoleDTO.kt` and `dto/membership/MembershipDTO.kt`.
- Create: `people/UserSummary.kt`, `people/NewUserRegistration.kt`
- Modify: `people/UserApi.kt`, `people/application/UserApiImpl.kt`
- Create: `organization/OrganizationApi.kt`, `organization/OrganizationSummary.kt`, `organization/application/OrganizationApiImpl.kt`
- Move: `service/organization/GetRepresentativeForOwner.kt` → `organization/application/GetRepresentativeForOwner.kt`, and `dto/organization/Representative.kt` → `organization/Representative.kt`
- Modify:
  - `organization/OrganizationModule.kt` (`allowedDependencies = ["shared", "people", "setting"]`)
  - `organization/BranchApi.kt`, `organization/application/BranchApiImpl.kt`, `organization/RoleApi.kt`, `organization/application/RoleApiImpl.kt`
  - `service/belcotax/DispatchService.kt`, `service/belcotax/FormService.kt`, `service/registrable/activity/CreateCertificateForActivityRegistration.kt`, `service/membership/CreateCertificateForMembership.kt` (`representative.user.getFullName()` → `representative.fullName`)
- Tests: extend `UserApiImplTest`; new `OrganizationApiImplTest`, `GetRepresentativeForOwnerTest` (moved if it exists); extend `BranchApiImplTest` and `RoleApiImplTest`; update the certificate and belcotax tests for `fullName`

**Interfaces:**
- Produces (root `be.sgl.backend.people`):
  ```kotlin
  data class UserSummary(val id: Int, val username: String?, val name: String, val firstName: String, val email: String,
                         val birthdate: LocalDate, val sex: Sex, val ageDeviation: Int, val hasReduction: Boolean,
                         val nis: String?, val homeAddress: Address?, val customerId: String?) {
      val fullName: String
      fun ageOn(date: LocalDate): Int
  }
  data class NewUserRegistration(val name: String, val firstName: String, val email: String, val birthdate: LocalDate,
                                 val mobile: String, val sex: Sex, val hasReduction: Boolean, val address: AddressDTO)
  interface UserApi {
      fun findIdByUsername(username: String): Int?
      fun findStaff(userIds: Collection<Int>, branchId: Int): List<StaffMember>
      fun findSummary(userId: Int): UserSummary?
      fun findSummaries(userIds: Collection<Int>): Map<Int, UserSummary>
      fun findUserDtos(userIds: Collection<Int>): Map<Int, UserDTO>
      fun findByNameAndBirthdate(name: String, firstName: String, birthdate: LocalDate): UserSummary?
      fun register(registration: NewUserRegistration): Int
      fun siblingIdsOf(userId: Int): List<Int>
      fun acceptRegistration(userId: Int)
      fun deleteUnregistered(userId: Int)
  }
  ```
  - `fullName` and `ageOn` mirror `User.getFullName()` and `User.getAge(date)`.
  - `acceptRegistration` delegates to `people.application.UserDataProvider`.
  - `deleteUnregistered` checks `username == null` and then deletes the user.
  - `register` builds the `User` exactly as `MembershipService.createMembershipForNewUser` does today (address via `AddressDTO.toEntity()`).
- Produces (root `be.sgl.backend.organization`):
  ```kotlin
  data class OrganizationSummary(val name: String, val address: Address, val email: String?)
  class Representative(val fullName: String, val title: String, val signature: File)
  interface OrganizationApi {
      fun owner(): OrganizationSummary
      fun representative(): Representative
  }
  interface BranchApi { /* existing */ fun findPossibleBranchId(sex: Sex, age: Int): Int? }
  interface RoleApi { /* existing */ fun findMemberRole(branchId: Int): RoleSummary? }
  ```
  - `owner()` comes from `OrganizationProvider.getOwner()` and throws `IncompleteConfigurationException` as before.
  - `representative()` is `GetRepresentativeForOwner.execute()`, with the same settings, cache name `"representative"` and exceptions. It gets the full name through `UserApi.findIdByUsername` + `findSummary`.
  - `findPossibleBranchId` is the first result of `getPossibleBranchesForSexAndAge`.
  - `findMemberRole` is `RoleRepository.getRoleToSyncByBranch` looked up by branch id.

- [ ] **Step 1: Write the failing tests:**
  - `UserApiImplTest`
    - `should map summary with full name and home address`
    - `should return null summary when user is unknown`
    - `should compute plain age on date when calling ageOn` (callers add `ageDeviation` themselves)
    - `should register user with address from registration`
    - `should return sibling ids`
    - `should delegate registration acceptance to user data provider`
    - `should delete user when unregistered`
    - `should refuse to delete user with username`
  - `OrganizationApiImplTest`
    - `should return owner summary with email`
    - `should throw when no owner is configured`
    - `should return representative with full name title and signature`
    - `should throw when representative username is not configured`
  - `BranchApiImplTest`
    - `should return first possible branch id for sex and age`
    - `should return null when no branch matches`
  - `RoleApiImplTest`
    - `should return member role of branch`
    - `should return null when branch has no member role`
- [ ] **Step 2: Run.** Command: `mvn test -Dtest='UserApiImplTest,OrganizationApiImplTest,BranchApiImplTest,RoleApiImplTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Verify.** Command: `mvn clean test -Dtest=ModularityTest`. Expected: PASS. Then run `mvn test`. Expected: all green.
- [ ] **Step 5: Commit.** Message: `Widen people and organization APIs for membership`.

---

### Task 2: Extract the `membership` module

**Files:**
- Create: `membership/MembershipModule.kt` (`allowedDependencies = ["shared", "people", "organization", "payment"]`), `membership/MembershipApi.kt`, `membership/MembershipSummary.kt`, `membership/MembershipPaid.kt`
- Move to `membership/domain/`: `Membership`, `MembershipPeriod`, `MembershipRestriction`, `MembershipRepository`, `MembershipPeriodRepository`
- Move to `membership/application/`: `MembershipService`, `MembershipPeriodService`, `ValidateAndCreateMembership`, `GenerateNewMembershipPeriod`, `NotifyMembersOfNewMembershipPeriod`, `CreateCertificateForMembership`, `MarkMembershipPaid`, `RemoveCanceledMembership`, `RemoveRefundedMembership`
- Create in `membership/application/`: `MembershipApiImpl`
- Move to `membership/web/`: `MembershipController`, `MembershipPeriodController` and all of `dto/membership/*`
- Create: `access/application/AssignMemberRoleOnMembershipPaid.kt`
- Modify:
  - `access/AccessModule.kt` (+ `"membership"`)
  - `service/registrable/activity/GetCurrentValidBranchesForUser.kt` (`MembershipApi.findCurrentMembership(user.id!!)?.branchId`, then `BranchRepository.findById`)
  - `service/user/sync/SyncService.kt` (`MembershipApi.findCurrentMemberships()`, users loaded by id)
  - `ModularityTest.STRICT_MODULES` (+ `"membership"`)
- Tests:
  - move every membership test and mother into the matching `membership/...` package
  - split `MembershipBuilder` out of `entity/PaymentTestMother.kt` into `membership/domain/MembershipTestMother.kt`
  - new: `MembershipApiImplTest`, `AssignMemberRoleOnMembershipPaidTest`, `membership/web/MembershipControllerTest` and `MembershipPeriodControllerTest` (`@IntegrationTest`)
  - update `GetCurrentValidBranchesForUserTest`, `SyncServiceTest` and `PaymentWebhookControllerTest`

**Interfaces:**
- Consumes (Task 1):
  - `UserApi`: `findSummary`, `findSummaries`, `findUserDtos`, `findByNameAndBirthdate`, `register`, `siblingIdsOf`, `deleteUnregistered`, `findIdByUsername`
  - `OrganizationApi.owner/representative`
  - `BranchApi.findSummaries/findPossibleBranchId`, `RoleApi.findMemberRole`
  - and `PaymentApi` (payment root)
- Produces (root `be.sgl.backend.membership`):
  ```kotlin
  data class MembershipSummary(val id: Int, val userId: Int, val branchId: Int, val periodId: Int)
  data class MembershipPaid(val membershipId: Int, val userId: Int, val branchId: Int)
  interface MembershipApi {
      fun findCurrentMembership(userId: Int): MembershipSummary?
      fun findCurrentMemberships(): List<MembershipSummary>
  }
  ```
  Both return only **paid** memberships in the current period, like `getCurrentByUser` / `getCurrent`.
- Entities:
  - `Membership`: `id`, `paid`, `price`, `userId: Int` (`@Column(name = "user_id")`), `branchId: Int` (`branch_id`), `@ManyToOne period`, `markPaid()`, `getDescription() = "Lidgeld $period"`, `PAYMENT_OWNER`
  - `MembershipRestriction.branchId: Int?`
  - `MembershipPeriod.getBranchRestriction(branchId: Int)` and `getLimitForBranch(branchId: Int)`
  - repository queries switch from `user = :user` / `branch = :branch` to `userId = :userId` / `branchId = :branchId`
- DTOs:
  - `MembershipDTO.branch` and `MembershipRestrictionDTO.branch` become `BranchSummary`. `toEntity` sets `branchId = branch?.id`.
  - `MembershipDTO.user` is `people.UserDTO`, from `UserApi.findUserDtos`. List endpoints batch both lookups: one `findUserDtos` and one `findSummaries` per call.
- `MarkMembershipPaid.execute(membership)`:
  - returns if already paid
  - otherwise `markPaid()`, save, publish `MembershipPaid` through `ApplicationEventPublisher`, then send the mail as today (template by `username == null`, params from `UserSummary` and the branch name from `BranchApi`)
  - no `AccessApi`, `RoleRepository` or `UserDataProvider` any more; the registration request moves to Task 3, so in this task keep it as a direct `userApi.acceptRegistration(userId)` inside the existing catch-and-alert
- `RemoveCanceledMembership`: delete the membership, then `userApi.deleteUnregistered(userId)` when the summary has no username.
- `AssignMemberRoleOnMembershipPaid` (`@Usecase`, `@ApplicationModuleListener fun on(event: MembershipPaid)`): `roleApi.findMemberRole(event.branchId)?.let { accessApi.assign(event.userId, it.id) }`. A `false` return logs a warning.
- `ValidateAndCreateMembership.execute(period: MembershipPeriod, user: UserSummary, at: LocalDate = LocalDate.now()): Membership`:
  - branch = `branchApi.findPossibleBranchId(user.sex, user.ageOn(period.end.with(lastDayOfYear())) + user.ageDeviation)` or the same `IllegalStateException`
  - sibling = the first of `userApi.findSummaries(userApi.siblingIdsOf(user.id)).values` that has `!hasReduction` and `membershipRepository.existsByPeriodAndUserId(period, it.id)`
- `MembershipService.createMembershipForNewUser`: `userApi.findByNameAndBirthdate(...)`, same branches and messages, then `userApi.register(NewUserRegistration(...))`. The `Customer` comes from `UserSummary` (`fullName`, `email`, `customerId`).

- [ ] **Step 1: Write the failing tests:**
  - `MembershipApiImplTest`
    - `should return current paid membership of user`
    - `should return null when user has no current paid membership`
    - `should return all current paid memberships`
  - `AssignMemberRoleOnMembershipPaidTest`
    - `should assign member role of branch when membership is paid`
    - `should do nothing when branch has no member role`
    - `should not fail when user already has the role`
  - `MarkMembershipPaidTest`
    - `should publish membership paid when marking paid`
    - `should publish nothing when already paid`
    - existing mail cases rewritten against `UserApi` / `BranchApi`
  - `MembershipControllerTest`
    - `should return membership with period branch and user when getting by id`
    - `should list current memberships of branch for staff`
    - `should refuse branch listing for user without role`
  - `MembershipPeriodControllerTest`
    - `should return period with restriction branches`
    - `should refuse period creation for non admin`
  - `PaymentWebhookControllerTest`: `should assign member role when membership payment completes` (await with Awaitility)
  - `ValidateAndCreateMembershipTest`: moved, with the same expected prices, now built from `UserSummary` and branch ids
- [ ] **Step 2: Run.** Command: `mvn test -Dtest='MembershipApiImplTest,AssignMemberRoleOnMembershipPaidTest,MarkMembershipPaidTest,MembershipControllerTest,MembershipPeriodControllerTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** the moves and changes above. Add `"membership"` to `STRICT_MODULES`.
- [ ] **Step 4: Verify the boundary.** Command: `mvn clean test -Dtest=ModularityTest`. Expected: PASS. Then run `grep -rn "import be.sgl.backend\.\(controller\|service\|repository\|entity\|dto\)\.\|people\.domain\|people\.application\|people\.web\|organization\.domain\|organization\.application\|organization\.web\|payment\.application\|payment\.domain\|access\." src/main/kotlin/be/sgl/backend/membership`. Expected: no matches.
- [ ] **Step 5: Run the full suite.** Command: `mvn test`. Expected: all green.
- [ ] **Step 6: Commit.** Message: `Extract membership module`.

---

### Task 3: At-most-once registration request

**Files:**
- Create: `src/main/resources/db/migration/V4__membership_registration_requested.sql`, `membership/application/RequestRegistrationForNewMember.kt`, `membership/application/RegistrationRequestClaim.kt`
- Modify: `membership/domain/Membership.kt` (+ `registrationRequested: Boolean = false`), `membership/domain/MembershipRepository.kt`, `membership/application/MarkMembershipPaid.kt` (drop the `acceptRegistration` call and its catch)
- Tests: `RequestRegistrationForNewMemberTest`, `RegistrationRequestClaimTest` or a `MembershipRepositoryTest` case (`@IntegrationTest`), and `FlywayBaselineTest` (expects versions 1–4)

**Interfaces:**
- `V4`: `alter table membership add column registration_requested bit not null default 0;` then `update membership set registration_requested = paid;`
- `MembershipRepository`:
  ```kotlin
  @Modifying @Query("update Membership set registrationRequested = true where id = :id and registrationRequested = false")
  fun claimRegistrationRequest(id: Int): Int
  ```
- `RegistrationRequestClaim` (a separate bean, so the proxy applies): `@Transactional(propagation = REQUIRES_NEW) fun claim(membershipId: Int): Boolean` = `claimRegistrationRequest(id) == 1`
- `RequestRegistrationForNewMember` (`@Usecase`, `@ApplicationModuleListener fun on(event: MembershipPaid)`):
  - return if the user summary has a username
  - return if `!claim(event.membershipId)`
  - otherwise `userApi.acceptRegistration(event.userId)`
  - catch `Exception` → `alertLogger.alert(AlertCode.MEMBERSHIP_REGISTRATION_REQUEST_FAILED) { … }`, with no rethrow

- [ ] **Step 1: Write the failing tests:**
  - `RequestRegistrationForNewMemberTest`
    - `should request registration once when user has no username`
    - `should skip when registration already claimed`
    - `should skip when user has a username`
    - `should alert and not rethrow when the request fails`
  - repository/claim test
    - `should claim registration request only once`
    - `should not claim when membership was backfilled as requested`
  - `FlywayBaselineTest`: expects 1–4
- [ ] **Step 2: Run.** Command: `mvn test -Dtest='RequestRegistrationForNewMemberTest,MembershipRepositoryTest,FlywayBaselineTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Verify.** Command: `mvn clean test -Dtest='ModularityTest,MarkMembershipPaidTest,PaymentWebhookControllerTest'`. Expected: PASS. Then run `mvn test`. Expected: all green.
- [ ] **Step 5: Commit.** Message: `Request external registration at most once`.

---

### Task 4: Docs and full build

**Files:** `CLAUDE.md` (migrated modules + `membership`) and `docs/superpowers/handover/2026-11-25-modulith.md`.

The handover update covers:
- plan 6 status, branch and commits
- rollout step "membership" marked done
- the decisions above
- PR notes: the branch schema name in membership responses; `V4`; role assignment now async through `MembershipPaid`; the registration request is at-most-once and alerts on failure
- "LidAanvraag idempotency" removed from still-open
- still open for activity: the `User.level` formula and `UserTestMother.level()`, `ActivityRegistration`'s `@ManyToOne User`, `ActivityRegistrationService`'s `user.level` checks, `Purchase` / `Payable` inlining, and the membership-expiry revoke path (`AccessApi.revoke` is manual-only)
- next action: plan 7 (activity)

- [ ] **Step 1: Update both docs.**
- [ ] **Step 2: Run the full build.** Command: `mvn clean package`. Expected: BUILD SUCCESS.
- [ ] **Step 3: Commit.** Message: `Update docs for membership module`.
