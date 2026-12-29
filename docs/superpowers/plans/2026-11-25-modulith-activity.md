# Modulith Activity Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract the strict `activity` module (activities, events, their restrictions and registrations, certificates). It references users and branches by ID only, folds the legacy `Purchase` / `Payable` base classes into its own entities, and splits the three big registration services into use cases. Before that, drop the `User.level` formula. Afterwards, add the missing revoke path for expired memberships.

**Architecture:** Same layout as plans 1–6. `activity` is a strict module with `allowedDependencies = ["shared", "people", "organization", "membership", "payment"]`, laid out as `activity` (root API), `activity.domain`, `activity.application` and `activity.web`. Legacy belcotax switches from `ActivityRegistrationRepository` to a small `ActivityApi`. `UserDTO.level` is read through the `UserLevelProvider` SPI, so the `@Formula` on `User` goes.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Modulith 2.1.3 (JPA event registry), Hibernate, Flyway, MariaDB, JUnit 5, Mockito (BDD), AssertJ, Awaitility, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-25-modulith-ddd-design.md` (rollout step 7, module map row `activity`, the `Payable` / `UserLevelProvider` resolutions). Read `docs/superpowers/handover/2026-11-25-modulith.md` too ("Still open for activity").

## Global Constraints

- No code comments except `// TODO:`. Drop KDoc and `//` explanations from files you move. Keep existing `// TODO:` lines.
- Tests follow `.claude/rules/testing.md`:
  - backtick `should … when …` names, with `// given` / `// when` / `// then`
  - BDDMockito, AssertJ and test mothers
  - no per-class `@MockitoBean` and no extra contexts
  - test classes go in the production class's package, and mothers move with their entity into `activity/domain`
- REST contract: paths, security annotations and JSON field names and values unchanged. The only allowed difference is the OpenAPI schema name of nested branch objects in activity restrictions, which becomes `BranchSummary` (was `BranchBase`), as in plans 3 and 6.
- Modules reference each other's aggregates **by ID only**: `ActivityRegistration.user` → `userId: Int`, `EventRegistration.user` → `userId: Int?`, `ActivityRestriction.branch` → `branchId: Int`. Column names stay the same (`user_id`, `branch_id`), so no migration is needed for this.
- Schema changes only through new Flyway migrations. This plan adds none.
- Payment owner strings stay exactly `"ACTIVITY_REGISTRATION"` and `"EVENT_REGISTRATION"`.
- Allowed dependencies:
  - `activity` → `["shared", "people", "organization", "membership", "payment"]`
  - `access` stays `["shared", "organization", "people", "setting", "membership"]`
  - `people`, `organization` and `membership` keep theirs
- Strict modules import only their own packages, other modules' **root** packages and `shared`.
- `ModularityTest`: add `"activity"`.
- Maven: `/c/Users/robin/.m2/wrapper/dists/apache-maven-3.9.11-bin/6mqf5t809d9geo83kj4ttckcbc/apache-maven-3.9.11/bin/mvn.cmd`. Docker must be running. Run `mvn clean` after moves. Run the full suite once per task. It's memory heavy, so if it's killed, report that and don't loop.
- Branch `refactor/modulith-activity`, based on `refactor/modulith-foundation`.
  - Stage by explicit path and never push.
  - Never stage `images/`, `src/main/resources/openapi/_merged_spec.yaml` or the owner's `groepsadmin.yaml` change.
  - Use `git mv`.
  - Don't sed-rewrite string literals in `ViolationFilterTest.kt`.

## Decisions made in this plan (open to owner correction)

- **Package layout:** `activity.domain` / `.application` / `.web` like every other module, instead of the spec's `activity` / `event` sub-packages. Activities and events share `Registrable` and `Registration`, and a second level of packages buys nothing at this size.
- **The level comes from roles through the SPI.** `UserLevelProvider` gains `levelsOf(userIds: Collection<Int>): Map<Int, RoleLevel>` (a missing id means `GUEST`), so users without a username keep their role-based level, as the formula did. `UserDTO.of(user)` becomes `UserDTO.of(user, level)`.
- **Belcotax gets read models, not entities.** `ActivityApi` returns `ActivityRegistrationSummary` rows. Belcotax (still legacy) loads the `User` entities itself through `UserRepository`, grouped by `userId`.
- **Unknown branch ids in an activity request fail with 400** (`check`) instead of the FK violation (500) they hit today.
- **Restriction validation messages name the branch by name**, looked up through `BranchApi`, so the messages read as before.
- **Service split:** the read methods stay in `ActivityService`, `ActivityRegistrationService`, `EventService` and `EventRegistrationService` as controller façades. Every write path becomes a `@Usecase`.
- **Expired memberships lose their member role** (internal mode only). A nightly job in `access` revokes member-role assignments of users without a paid membership in the branch for the current period. It does nothing when no membership period is current, so the gap between two periods never wipes all roles. In external mode Groepsadmin stays master, so the job isn't registered there.
- **Listener ids change again.** `MarkActivityRegistrationPaid`, `RemoveCanceled*` and `RemoveRefunded*` move package, so the deploy note from plan 6 (no incomplete `event_publication` rows where the payment build ran) applies to this step too.

## Review Focus

1. **Registration options and limits.** The global, branch and restriction limits, the passive-branch fallback (non-passive branches win when both match) and the reduced display price give the same status as before. Pinned by the moved `CheckRegistrationStatusForUserTest`, unchanged in its assertions (Task 2).
2. **Pricing.** Reduction factor, sibling reduction (a sibling without reduction who is registered for the same activity) and the additional-form price give the same prices. Pinned by the moved `ValidateAndCreateActivityRegistrationTest`, unchanged in its assertions (Task 2).
3. **Cancellation rights.** A user can cancel only their own registration (others get 404), staff and above can cancel anyone's, and only staff can cancel a non-cancellable activity. Users without a username who hold a staff role still count as staff. Pinned in `CancelActivityRegistrationTest` (Task 3) and `UserLevelProvider` tests (Task 1).
4. **JSON shape.** `GET /activities/registrations/{id}` still returns the full `user` object including `level`, the `restriction` with `branch{id,name,image}`, and `subscribable`. `GET /activities/{id}` restrictions carry `branch{id,name,image}`. Pinned in new `ActivityRegistrationControllerTest` and `ActivityControllerTest` (Task 2).
5. **Role expiry is safe.** No current period → nothing revoked. A paid member of the branch keeps the role, a member of another branch loses only the old branch's member role, and staff and admin roles are never touched. Pinned in `RevokeExpiredMemberRolesTest` (Task 4).

---

### Task 1: Read the user level through `UserLevelProvider`

**Files:**
- Modify: `shared/security/UserLevelProvider.kt`, `access/application/AccessLevelProvider.kt`
- Modify: `people/UserDTO.kt`, `people/domain/User.kt`, `people/application/UserApiImpl.kt`, `people/application/UserService.kt`
- Modify: `dto/role/UserRoleDTO.kt`, `service/role/UserRoleService.kt` (legacy callers of `UserDTO.of`)
- Modify: `service/registrable/activity/ActivityRegistrationService.kt` (the two `user.level < RoleLevel.STAFF` checks)
- Modify: `dto/registrable/activity/ActivityRegistrationDTO.kt`
- Test: `access/application/AccessLevelProviderTest.kt`, `people/application/UserApiImplTest.kt`, `people/application/UserServiceTest.kt`, `people/domain/UserTestMother.kt`, `service/registrable/activity/ActivityRegistrationServiceTest.kt`, `people/web/UserControllerTest.kt`

**Interfaces:**
- Produces:
  - `UserLevelProvider.levelsOf(userIds: Collection<Int>): Map<Int, RoleLevel>`. Ids without roles may be missing from the map; callers default to `RoleLevel.GUEST`.
  - `UserDTO.of(user: User, level: RoleLevel): UserDTO`
  - `UserApi.findUserDtos(userIds)` fills `level` from `levelsOf`.
  - `ActivityRegistrationDTO.of(registration: ActivityRegistration, user: UserDTO)`

- [ ] **Step 1: Write the failing tests**
  - `AccessLevelProviderTest`: `should return the highest role level per user when levels of several users are requested` (user 1 with a GUEST member role and a STAFF role → `STAFF`, user 2 with no roles → absent or `GUEST`).
  - `UserApiImplTest`: `should fill the level from the level provider when user dtos are requested` (`levelsOf(listOf(1))` returns `1 to STAFF` → `dto.level == STAFF`; a missing id → `GUEST`).
  - `ActivityRegistrationServiceTest`: replace every `UserTestMother.level(...)` use with `given(userLevelProvider.levelOf(username)).willReturn(...)`. Add `should allow staff to cancel another user's registration when the staff member has no level formula` if no existing case covers it.
  - `UserControllerTest`: `should return the role level when a staff user fetches their profile` (`$.level` == `"STAFF"` for a `PersistedUsers` user with a staff role, if the existing helpers can build one; otherwise ADMIN).
- [ ] **Step 2: Run them and see them fail.** `mvn test -Dtest=AccessLevelProviderTest,UserApiImplTest,ActivityRegistrationServiceTest,UserControllerTest`. Expected: compile errors or FAIL.
- [ ] **Step 3: Implement.**
  - `AccessLevelProvider.levelsOf`: one `roleIdsOf` per user is fine, or one repository query grouping by user. Use `roleApi.findRoles` for the levels.
  - Delete the `@Formula`, `levelOrdinal` and `level` from `User`, the `Formula` import and its `// TODO:`. Delete `UserTestMother.level()`.
  - `UserService` and the legacy `UserRoleService` get the level through `UserLevelProvider` (`levelOf(username)` when there is a username, else `levelsOf(listOf(id))`).
  - `ActivityRegistrationService.cancelRegistrationForUser`: `val level = userLevelProvider.levelOf(username) ?: RoleLevel.GUEST`, then the same two checks.
  - `ActivityRegistrationService` builds `ActivityRegistrationDTO`s with `userApi.findUserDtos(...)` (one call per list).
- [ ] **Step 4: Run the full suite.** `mvn clean test`. Expected: 0 failures, and `grep -rn "levelOrdinal\|user.level" src` finds nothing.
- [ ] **Step 5: Commit** `Read user level through UserLevelProvider`.

---

### Task 2: Extract the `activity` module

**Files:**
- Create: `activity/ActivityModule.kt`, `activity/ActivityApi.kt`, `activity/ActivityRegistrationSummary.kt`, `activity/application/ActivityApiImpl.kt`
- Move (`git mv`, then fix packages):
  - `entity/registrable/**`, `repository/activity/*`, `repository/event/*` → `activity/domain/`
  - `service/registrable/**` → `activity/application/`
  - `controller/registrable/**`, `dto/registrable/**` → `activity/web/`
- Delete: `entity/Purchase.kt`, `entity/Payable.kt`, `dto/Customers.kt` (if unused afterwards), `src/test/.../entity/PayableTestMother.kt`, `src/test/.../entity/PaymentTestMother.kt` (move what tests still need into the activity mothers)
- Modify:
  - `people/UserApi.kt` + `people/application/UserApiImpl.kt`; create `people/MedicalStatus.kt`
  - `organization/BranchApi.kt` + its implementation
  - legacy belcotax: `service/belcotax/{BelcotaxService,FindRelevantRegistrations,FindRelevantUserRegistrations,IsRelevantActivityRegistration,FormService}.kt`, `dto/DeclarationForm.kt`
  - `ModularityTest.kt`, `PaymentWebhookControllerTest.kt`
- Test: every moved test, under `activity/{domain,application}`; belcotax tests; new `activity/web/ActivityControllerTest.kt`, `activity/web/ActivityRegistrationControllerTest.kt`, `activity/application/ActivityApiImplTest.kt`

**Interfaces:**
- Consumes (Task 1): `UserApi.findUserDtos`, `UserLevelProvider.levelOf`.
- Produces:
  - `ActivityModule.kt`: `@PackageInfo @ApplicationModule(allowedDependencies = ["shared", "people", "organization", "membership", "payment"])`.
  - ```kotlin
    interface ActivityApi {
        fun findPaidRegistrations(begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary>
        fun findPaidRegistrations(userId: Int, begin: LocalDateTime, end: LocalDateTime): List<ActivityRegistrationSummary>
    }
    data class ActivityRegistrationSummary(val id: Int, val activityId: Int, val activityName: String, val userId: Int,
        val start: LocalDateTime, val end: LocalDateTime, val price: Double) {
        fun calculateDays(): Int
    }
    ```
    Both return rows ordered by `start`. `calculateDays()` is the same formula as `ActivityRegistration.calculateDays()`.
  - `UserApi.findMedicalStatus(userId: Int): MedicalStatus?` with `data class MedicalStatus(val lastModifiedDate: LocalDateTime?, val upToDate: Boolean)` in the `people` root.
  - `BranchApi.findPassiveBranchIds(): Set<Int>` and `BranchApi.findMatchingPassiveBranchIds(sex: Sex, age: Int): List<Int>` (passive branches whose `matches(age, sex)` holds).
  - `GetCurrentValidBranchesForUser.execute(user: UserSummary): List<Int>`: the current membership's branch id first, then the matching passive branch ids. The age is `user.ageOn(LocalDate.now()) + user.ageDeviation`.
  - `Activity.getRestrictionsForBranches(branchIds: Collection<Int>)`, `Activity.getBranchLimit(branchId: Int): Int?`.
  - Repository methods keyed by id: `getByUserId(userId)`, `existsBySubscribableAndUserId(activity, userId)`, `getByUserIdAndSubscribable(userId, activity)`, `countByActivityAndBranchId(activity, branchId)` (`restriction.branchId = :branchId`), `getPaidRegistrationsForUserBetween(userId, begin, end)`.

- [ ] **Step 1: Write the failing tests**
  - `ActivityRegistrationControllerTest` (`@IntegrationTest`, data through mothers and repositories, cleanup after each test): `should return the registration with user, restriction branch and activity when a registration is fetched`. Assert `$.user.username`, `$.user.level`, `$.restriction.branch.id`, `$.restriction.branch.name`, `$.restriction.branch.image`, `$.subscribable.id`, `$.price`, `$.paid`.
  - `ActivityControllerTest`: `should return restrictions with their branch when an activity is fetched` (`$.restrictions[0].branch.{id,name,image}`), and `should reject the activity when a restriction names an unknown branch` (admin POST → 400).
  - `ActivityApiImplTest`: `should return paid registrations between two dates ordered by start`, `should return only the user's paid registrations when a user id is given`.
  - `ModularityTest`: add `"activity"` to `STRICT_MODULES`.
- [ ] **Step 2: Run them and see them fail.** Expected: compile errors.
- [ ] **Step 3: Fold the base classes.** Move `id`, `paid`, `price`, `markPaid()` and `markRefunded()` from `Purchase` into `Registration`, and `id`, `name`, `description` (`@Lob`), `open` and `closed` from `Payable` into `Registrable`. Both keep extending `Auditable`. Keep `getDescription()` on `Registration`.
- [ ] **Step 4: Move and switch to ids.** Move the files as listed. Then:
  - `ActivityRegistration(activity, userId, restriction, price, additionalData)`; `@Column(name = "user_id") var userId: Int` (`EventRegistration`: `Int?`); `ActivityRestriction`: `@Column(name = "branch_id") var branchId: Int`.
  - `Activity.isBranchLimit` and `validateRestrictions` group on `branchId`. `validateRestrictions` takes the branch names (`Map<Int, String>`) for its messages, so the text is unchanged.
  - `CheckRegistrationStatusForUser.execute(activity, user: UserSummary)`: non-passive = valid ids minus `branchApi.findPassiveBranchIds()`. The medical status comes from `userApi.findMedicalStatus`.
  - `ValidateAndCreateActivityRegistration`: siblings through `userApi.siblingIdsOf` + `findSummaries`.
  - Mails take the user's first name and email from `UserSummary`, and `branchName` from `branchApi.findSummaries`.
  - The certificate takes name, first name, birthdate, nis and home address from `UserSummary`.
  - The event checkout customer is `Customer(summary.fullName, summary.email, summary.customerId)` for a logged-in user, else the name and email from the request, as today.
  - DTOs: `ActivityRestrictionDTO.branch: BranchSummary`; `of(restriction, branch: BranchSummary)`; `toEntity()` sets `branchId = branch.id`. Services pass the summaries from one `branchApi.findSummaries` call per response.
  - `CreateActivity` / `UpdateActivity` paths: `check` that every restriction's branch id is known to `branchApi.findSummaries`, before saving.
  - Controllers resolve the current user with `userApi.findIdByUsername` + `findSummary`, throwing `UserNotFoundException(username)` as today.
- [ ] **Step 5: Switch belcotax to `ActivityApi`.**
  - `FindRelevantRegistrations` / `FindRelevantUserRegistrations` return `List<ActivityRegistrationSummary>` and take the user (an entity) for the age filter.
  - `IsRelevantActivityRegistration.forYear(year, registration: ActivityRegistrationSummary, user: User)`.
  - `BelcotaxService` groups by `userId` and loads the users with `userRepository.findAllById`.
  - `DeclarationForm.activity1..4: ActivityRegistrationSummary`. `FormService.asPeriod()` moves to the summary type.
  - Belcotax tests: same assertions, summaries instead of registrations.
- [ ] **Step 6: Run the full suite.** `mvn clean test`. Expected: 0 failures, `ModularityTest` green with `activity` strict, and `grep -rn "be.sgl.backend.entity.registrable\|repository.activity\|repository.event\|entity.Purchase\|entity.Payable" src` finds nothing.
- [ ] **Step 7: Commit** `Extract activity module`.

---

### Task 3: Split the registration services into use cases

**Files (all in `activity/application`, tests next to them):**
- Create: `CreateActivity`, `UpdateActivity`, `CancelActivity`, `RegisterForActivity`, `CompleteActivityRegistration`, `CancelActivityRegistration`, `RefundOrRemoveActivityRegistration`, `RegisterForEvent`, `CompleteEventRegistration`, `CancelEventRegistration`, `RefundOrRemoveEventRegistration`, `CancelEvent`
- Modify: `ActivityService`, `ActivityRegistrationService`, `EventService`, `EventRegistrationService`, and the four controllers
- Test: one `<UseCase>Test` per new class. Move the cases from the four service tests, keeping their names and assertions. What stays in the services keeps its tests.

**Interfaces:**
- Consumes (Task 2): the moved entities, repositories and the module's `UserApi` / `BranchApi` / `PaymentApi` use.
- Produces (each a `@Usecase`):
  - `CreateActivity.execute(request: CreateOrUpdateActivityRequest): ActivityDTO`
  - `UpdateActivity.execute(id: Int, request: CreateOrUpdateActivityRequest): ActivityDTO`
  - `CancelActivity.execute(id: Int)`
  - `RegisterForActivity.execute(restrictionId: Int, username: String, additionalData: String?): String` (the redirect url)
  - `CompleteActivityRegistration.execute(id: Int)`
  - `CancelActivityRegistration.execute(id: Int)` and `executeFor(id: Int, username: String)`
  - `RefundOrRemoveActivityRegistration.execute(registration: ActivityRegistration)`
  - `RegisterForEvent.execute(eventId: Int, request: CreateEventRegistrationRequest, username: String?): String`
  - `CompleteEventRegistration.execute(id: Int)`
  - `CancelEventRegistration.execute(id: Int)` and `executeByToken(cancelToken: String)`
  - `RefundOrRemoveEventRegistration.execute(registration: EventRegistration)`
  - `CancelEvent.execute(id: Int)`
  - The services keep only reads, plus the certificate and the payment-url lookups. Controllers call the use cases directly for writes.

- [ ] **Step 1: Move the tests first.** Create the `<UseCase>Test` classes holding the moved cases, adjusted only for the new constructor and `execute` names. Add to `CancelActivityRegistrationTest`: `should report not found when a user cancels another user's registration` and `should refuse a non-cancellable activity when a member cancels`, if not already moved.
- [ ] **Step 2: Run them and see them fail.** Expected: compile errors.
- [ ] **Step 3: Implement** by moving the method bodies unchanged. Private helpers go with the use case that uses them, and `refundOrRemove` lives only in the two `RefundOrRemove*` classes. Keep `@Transactional` exactly where the services had it.
- [ ] **Step 4: Run the full suite.** `mvn clean test`. Expected: 0 failures. Each of the four services is under 80 lines.
- [ ] **Step 5: Commit** `Split activity services into use cases`.

---

### Task 4: Revoke member roles of expired memberships

**Files:**
- Create: `access/application/RevokeExpiredMemberRoles.kt`
- Modify: `membership/MembershipApi.kt` + `membership/application/MembershipApiImpl.kt`, `organization/RoleApi.kt` + its implementation, `access/domain/UserRoleRepository.kt` (only if a query is missing)
- Test: `access/application/RevokeExpiredMemberRolesTest.kt`, `membership/application/MembershipApiImplTest.kt`, `organization/application/RoleApiImplTest.kt`

**Interfaces:**
- Consumes: `MembershipApi.findCurrentMemberships(): List<MembershipSummary>` (paid, current period).
- Produces:
  - `MembershipApi.hasCurrentPeriod(): Boolean`
  - `RoleApi.findMemberRoles(): List<RoleSummary>` (the roles with `memberRole == true`)
  - `RevokeExpiredMemberRoles` is a `@Usecase`, `@ForInternalOrganization`, with `@Scheduled(cron = "0 30 3 * * *") fun execute()`.

- [ ] **Step 1: Write the failing tests** in `RevokeExpiredMemberRolesTest` (unit, mocks):
  - `should revoke nothing when no membership period is current`
  - `should keep the member role when the user has a paid membership in its branch`
  - `should revoke the member role when the user has no current membership`
  - `should revoke only the old branch's member role when the user is a member of another branch now`
  - `should never touch staff or admin roles` (only roles from `findMemberRoles` are considered)
  - `MembershipApiImplTest`: `should report a current period when today is inside one`, `should report no current period when today is between periods`.
  - `RoleApiImplTest`: `should return only member roles when member roles are requested`.
- [ ] **Step 2: Run them and see them fail.**
- [ ] **Step 3: Implement.**
  - Build the set of current `(userId, branchId)` pairs from `findCurrentMemberships()`. For each member role, look up its assignments in `UserRoleRepository` and delete those whose `(userId, role.branchId)` isn't in the set.
  - Log the count at `info`.
  - Delete directly through the repository, not `AccessApi.revoke`, which keeps its manual-only rule.
  - Run it in one transaction.
- [ ] **Step 4: Run the full suite.** `mvn clean test`. Expected: 0 failures.
- [ ] **Step 5: Commit** `Revoke member roles of expired memberships`.

---

### Task 5: Docs and full build

**Files:**
- Modify: `CLAUDE.md` (add `activity` to the migrated list; the legacy-layers sentence now covers only Groepsadmin sync and belcotax), `docs/superpowers/handover/2026-11-25-modulith.md`

- [ ] **Step 1: Update the handover.**
  - plan 7 status with commits
  - this plan's decisions
  - PR notes:
    - the `BranchSummary` schema name
    - unknown branch → 400
    - role expiry in internal mode
    - the listener-id deploy note
  - replace "Still open for activity" with what's left for groepsadmin and belcotax
  - next actions: owner pushes, then plan 8 (groepsadmin)
- [ ] **Step 2: Run** `mvn clean package`. Expected: `BUILD SUCCESS` with 0 test failures. Report the `Tests run:` summary line.
- [ ] **Step 3: Commit** `Update docs for activity module`.
