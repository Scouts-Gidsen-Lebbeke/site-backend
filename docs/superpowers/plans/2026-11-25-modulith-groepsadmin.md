# Modulith Groepsadmin Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract the strict `groepsadmin` module (the Groepsadmin sync, the external user data push, the external first run, external role sync, the generated client) and split `SyncService` into use cases. Move the user-role assignment endpoints and the internal first run, which the spec gives to `access`, out of the legacy layer at the same time.

**Architecture:** Same layout as plans 1–7. `groepsadmin` is a strict module with `allowedDependencies = ["shared", "people", "organization", "access", "membership"]`, laid out as `groepsadmin` (root, empty), `groepsadmin.client` (generated), `groepsadmin.application` and `groepsadmin.web`. Nothing depends on it. It plugs into other modules through three SPIs in their root packages: `people.RegistrationAcceptor`, `people.CheckForInitialRun` and `access.ExternalRoleSync`. The internal implementations stay in `people` and `access`, and the external ones live in `groepsadmin` behind `@ForExternalOrganization`.

**Tech Stack:** Kotlin, Spring Boot 4.1, Spring Modulith 2.1.3, Hibernate, Flyway, MariaDB, openapi-generator (Java, RestClient, Jackson 3), JUnit 5, Mockito (BDD), AssertJ, Testcontainers.

**Spec:** `docs/superpowers/specs/2026-11-25-modulith-ddd-design.md` (rollout step 8, module map rows `groepsadmin` and `access`, "Groepsadmin and events", the `RoleService` split and `UserDataProvider` relocations). Read `docs/superpowers/handover/2026-11-25-modulith.md` too (Plan 4 note on `RoleAssigner`, Plan 5 note on `MarkMembershipPaid`).

## Global Constraints

- No code comments except `// TODO:`. Drop KDoc and `//` explanations from files you move. Keep existing `// TODO:` lines.
- Tests follow `.claude/rules/testing.md`:
  - backtick `should … when …` names, with `// given` / `// when` / `// then`
  - the object under test is `testee`
  - BDDMockito, AssertJ and test mothers
  - no per-class `@MockitoBean` and no extra contexts
  - test classes go in the production class's package, and mothers move with the class they build
- REST contract: paths, HTTP statuses, security annotations and JSON field names and values unchanged for `/sync/**`, `/roles/functions`, `/roles/paid-functions` and `/user-roles/**`. The only allowed difference is the OpenAPI schema name of the nested branch objects in `RoleDTO` (`GET /roles`, `/user-roles/**`), which becomes `BranchSummary` (was `BranchBase`), as in plans 3, 6 and 7. `/roles/functions` and `/roles/paid-functions` return `ExternalFunction` and have no branch, so they are unaffected.
- **Groepsadmin calls with the caller's token only.** No event listener may reach an authenticated Groepsadmin endpoint. `ExternalRoleSync` is called only from the admin `/user-roles` use cases, never from `AccessApi.assign`/`revoke`, so `AssignMemberRoleOnMembershipPaid` still creates no Groepsadmin function.
- Strict modules import only their own packages, other modules' **root** packages and `shared`. `groepsadmin` uses no `User`, `Contact`, `UserRepository`, `ContactRepository`, `Role`, `RoleRepository`, `Organization` or `OrganizationRepository`.
- Allowed dependencies:
  - `groepsadmin` → `["shared", "people", "organization", "access", "membership"]`
  - `people` stays `["shared"]`, `organization` stays `["shared", "people", "setting"]`, `access` stays `["shared", "organization", "people", "setting", "membership"]`
- `ModularityTest`: add `"groepsadmin"`. Delete `openapi/OpenApiModule.kt`.
- No Flyway migration.
- External-mode beans keep their switch: everything in `groepsadmin` except `FindExternalFunctions` and `ExternalFunctionController` is `@ForExternalOrganization` (directly or through `@ExternalUsecase`).
- Maven: `/c/Users/robin/.m2/wrapper/dists/apache-maven-3.9.11-bin/6mqf5t809d9geo83kj4ttckcbc/apache-maven-3.9.11/bin/mvn.cmd`. Docker must be running. Run `mvn clean` after moves and after the generator package change. Run the full suite once per task. It's memory heavy, so if it's killed, report that and don't loop.
- Branch `refactor/modulith-groepsadmin` (exists, based on `refactor/modulith-foundation`).
  - Stage by explicit path and never push.
  - Never stage `images/`, `src/main/resources/openapi/_merged_spec.yaml`, the owner's `groepsadmin.yaml` change, or the line-ending-only changes the owner has in the working tree.
  - Use `git mv`.
  - Don't sed-rewrite string literals in `ViolationFilterTest.kt`.

## Decisions made in this plan (open to owner correction)

- **The generated client becomes groepsadmin-internal.** Its packages move to `be.sgl.backend.groepsadmin.client` (invoker), `.client.api` and `.client.model`, so Modulith sees them as part of `groepsadmin` and no other module can reach them.
- **`UserDataProvider` becomes a `RegistrationAcceptor` SPI** in the people root, `fun accept(profile: UserProfile)`. The internal one (`InternalRegistrationAcceptor`, people) keeps today's username logic and its `// TODO:`. The external one (`GroepsadminRegistrationAcceptor`, groepsadmin) posts the `LidAanvraag`.
- **The unused Groepsadmin push on profile update is dropped.** `UserDataProvider.updateUser` / `ExternalUserDataProvider.updateUser` have no caller, and neither does the `Contact` → Groepsadmin mapping it used. The pushed data was never sent, so dropping it changes nothing.
- **`CreateMedicalRecordForExternalMember` and its test are deleted.** It has no caller, and git history keeps the field-key mapping.
- **`CheckForInitialRun` moves to the people root** and returns a user id (`Int?`). `UserService` loads the user. The internal implementation goes to `access`, and the external one to `groepsadmin`.
- **`ContactRole` moves to the people root**, because `ExternalContactData` carries it.
- **`RoleDTO` and `BranchDTO` move to the organization root**, as `UserDTO` did in plan 6, so `access.web` can return them for `/user-roles`. `RoleDTO` embeds branches as `BranchSummary` (same JSON). `BranchStatus` moves to the organization root with `BranchDTO`.
- **`UserRoleService` is split.** `MarkUserAsStaff`, `MarkUserAsAdmin` and `DeassignRoleFromUser` become use cases in `access.application`, and the reads stay in a thin `UserRoleService`. `RoleAssigner` folds into the use cases: `AccessApi.assign`, then `ExternalRoleSync.started` for a non-member role.
- **`SyncService` is split** into `SyncUser`, `SyncUsers`, `SyncMembers`, `FindUnsyncedMembers`, `ClassifyMember` and the four `Fix*` use cases the per-member endpoints call. `SyncController` calls them directly.

## Review Focus

1. **Member classification.** `SyncMembers` (correct = true, SSE) and `FindUnsyncedMembers` (correct = false) assign the same `SyncState` to every current member, and `SyncMembers` sends the same i18n keys in the same order as today. Pinned by `ClassifyMemberTest` plus the moved `SyncServiceTest` assertions, split over `SyncMembersTest` and `FindUnsyncedMembersTest` (Task 5).
2. **Contact and address merge.** An external contact matches an existing one by external id first, then an unlinked one by first and last name. Unmatched contacts with an external id are deleted, and local ones are kept. Addresses match on external id, and `bus` is blanked only on update. Pinned by `ApplyExternalUserDataTest` (Task 2).
3. **Role sync stays token-bound.** In external mode, `/user-roles/staff` and `/user-roles/admin` create the Groepsadmin functions and `DELETE` ends them. A member role (`memberRole`) creates none, and `AssignMemberRoleOnMembershipPaid` never calls `ExternalRoleSync`. Pinned by `MarkUserAsStaffTest`, `DeassignRoleFromUserTest` and `GroepsadminRoleSyncTest` (Tasks 4 and 5).
4. **Root admin migration.** Ending the VGA function hands it to the current user, or to another admin when the current user removes their own admin role. Pinned by the moved `EndExternalFunctionsTest`, now built on `UserProfile` (Task 5).
5. **First run.** Internal: the first login creates the user and the admin role and assigns it. External: it creates the owner organization from the Groepsadmin group and the admin role with VGA/AVGA, and only a VGA logs in. Pinned by the moved `CheckForInitialRunInternalTest` and its integration test (Task 4) and `CheckForInitialRunExternalTest` (Task 5).

---

### Task 1: Move the generated client and its config into `groepsadmin`

**Files:**
- Modify: `pom.xml` (openapi-generator `<configuration>`)
- Delete: `src/main/kotlin/be/sgl/backend/openapi/OpenApiModule.kt`
- Create: `src/main/kotlin/be/sgl/backend/groepsadmin/GroepsadminModule.kt`
- Move: `config/GroepsAdminConfig.kt` → `groepsadmin/application/GroepsAdminConfig.kt`
- Move: `src/test/kotlin/be/sgl/backend/openapi/model/GroepsadminTestMother.kt` → `src/test/kotlin/be/sgl/backend/groepsadmin/client/model/GroepsadminTestMother.kt`
- Modify: every `import be.sgl.backend.openapi.` in `src/main/kotlin` and `src/test/kotlin`, and `CLAUDE.md` ("Generated code")

**Interfaces:**
- Produces: generated packages `be.sgl.backend.groepsadmin.client` (`ApiClient`), `be.sgl.backend.groepsadmin.client.api` (`LedenApi`, `LidaanvragenApi`, `GroepenApi`, `FunctiesApi`, `LedenlijstApi`), `be.sgl.backend.groepsadmin.client.model`. `@PackageInfo @ApplicationModule(allowedDependencies = ["shared", "people", "organization", "access", "membership"]) class GroepsadminModule`.

- [ ] **Step 1:** In `pom.xml`, set `<apiPackage>be.sgl.backend.groepsadmin.client.api</apiPackage>` and `<modelPackage>be.sgl.backend.groepsadmin.client.model</modelPackage>`, and add `<invokerPackage>be.sgl.backend.groepsadmin.client</invokerPackage>`. Run `mvn clean generate-sources`. Expected: `target/generated-sources/openapi/src/main/java/be/sgl/backend/groepsadmin/client/ApiClient.java` exists.
- [ ] **Step 2:** `git rm` `OpenApiModule.kt`, create `GroepsadminModule.kt`, `git mv` the config and the test mother, and rewrite the `be.sgl.backend.openapi` imports to the new packages.
- [ ] **Step 3:** Update `CLAUDE.md` "Generated code" (package names) and the testing rule's "Don't test generated code (`be.sgl.backend.openapi.*` …)" line in `.claude/rules/testing.md`.
- [ ] **Step 4:** Run `mvn clean test`. Expected: green, and `ModularityTest` still passes. The legacy packages may use `groepsadmin` internals until Task 5.
- [ ] **Step 5:** Commit `Move generated Groepsadmin client into groepsadmin`.

### Task 2: People API for external user data

**Files:**
- Create in `people` (root): `UserProfile.kt`, `ExternalAddress.kt`, `ExternalContactData.kt`, `ExternalUserData.kt`, `ExternalUserUpdate.kt`, `RegistrationAcceptor.kt`
- Move: `people/domain/ContactRole.kt` → `people/ContactRole.kt`, `people/application/CheckForInitialRun.kt` → `people/CheckForInitialRun.kt`
- Create: `people/application/InternalRegistrationAcceptor.kt` (replaces `InternalUserDataProvider.kt`), `people/application/ApplyExternalUserData.kt`, `people/application/CreateUserFromExternalData.kt`
- Delete: `people/application/UserDataProvider.kt`, `people/application/InternalUserDataProvider.kt`, `service/user/sync/ExternalContactMapping.kt`
- Modify: `people/UserApi.kt`, `people/application/UserApiImpl.kt`, `people/application/UserService.kt`, `people/domain/Contact.kt`
- Move + rewrite: `service/user/ExternalUserDataProvider.kt` → `groepsadmin/application/GroepsadminRegistrationAcceptor.kt` (only `accept`, plus the `UserProfile.toLid()` / `ExternalAddress.toAdres()` / `Sex.toDto()` mappings that `AcceptExternalMembershipRequest` reuses)
- Modify: `service/user/inital/CheckForInitialRunExternal.kt`, `service/user/inital/CheckForInitialRunInternal.kt` (return the id), and the legacy sync use cases that call `updateFrom`
- Test: `people/application/ApplyExternalUserDataTest.kt`, `CreateUserFromExternalDataTest.kt`, `InternalRegistrationAcceptorTest.kt`, `UserApiImplTest.kt` (extend), `UserServiceTest.kt` (update), `groepsadmin/application/GroepsadminRegistrationAcceptorTest.kt` (from `ExternalUserDataProviderTest`, minus the `updateUser` cases)

**Interfaces:**
- Produces (people root):
  ```kotlin
  data class ExternalAddress(val externalId: String?, val street: String?, val number: String?, val subPremise: String?,
      val zipcode: String?, val town: String?, val country: String?, val postalAdress: Boolean, val description: String? = null)
  data class ExternalContactData(val externalId: String, val firstName: String, val name: String, val role: ContactRole,
      val addressExternalId: String?, val mobile: String?, val email: String?)
  data class ExternalUserData(val externalId: String, val username: String?, val name: String, val firstName: String,
      val email: String, val sex: Sex, val birthdate: LocalDate, val mobile: String?, val accountNo: String?,
      val hasHandicap: Boolean, val hasReduction: Boolean, val memberId: String?,
      val addresses: List<ExternalAddress>, val contacts: List<ExternalContactData>)
  data class ExternalUserUpdate(val mobile: String?, val accountNo: String?, val memberId: String?,
      val addresses: List<ExternalAddress>, val contacts: List<ExternalContactData>)
  data class UserProfile(val id: Int, val username: String?, val externalId: String?, val memberId: String?,
      val name: String, val firstName: String, val email: String, val birthdate: LocalDate, val sex: Sex,
      val mobile: String?, val accountNo: String?, val nis: String?, val hasHandicap: Boolean, val hasReduction: Boolean,
      val addresses: List<ExternalAddress>)
  fun interface RegistrationAcceptor { fun accept(profile: UserProfile) }
  fun interface CheckForInitialRun { fun execute(userDetails: CustomUserDetails): Int? }
  ```
- Produces (`UserApi` additions):
  ```kotlin
  fun findProfile(userId: Int): UserProfile?
  fun findProfileByUsername(username: String): UserProfile?
  fun findProfiles(userIds: Collection<Int>): Map<Int, UserProfile>
  fun findAllProfiles(): List<UserProfile>
  fun findIdByNameFirstNameAndEmail(name: String, firstName: String, email: String): Int?
  fun createFromExternal(data: ExternalUserData): Int
  fun createFromLogin(userDetails: CustomUserDetails): Int
  fun applyExternalData(userId: Int, update: ExternalUserUpdate)
  fun linkExternalId(userId: Int, externalId: String)
  fun setMemberId(userId: Int, memberId: String)
  ```
  `acceptRegistration(userId)` stays, keeps `REQUIRES_NEW` and calls `registrationAcceptor.accept(findProfile(userId)!!)`.
- Produces (people domain): `fun Contact.updateFrom(data: ExternalContactData, user: User): Contact`, the same rules as today's `ExternalContactMapping.kt`.

- [ ] **Step 1: Write failing tests** for `ApplyExternalUserData`:
  - `should set mobile, account and member id when user has a username`
  - `should keep member id when user has no username`
  - `should update matching address and add unknown one when external addresses arrive`
  - `should match contact by external id before name when both exist`
  - `should link unlinked contact with same first and last name when no external id matches`
  - `should delete unmatched linked contacts and keep local ones when sync ends`
  - `should create contact when nothing matches`
  - `should link contact address by external address id when known`

  For `CreateUserFromExternalData`: `should save user with addresses and contacts when created from external data`, and `should return new user id when saved`.

  For `InternalRegistrationAcceptor`: `should set username to name dot first name when accepted`, and `should fail when user already has a username` (moved from `InternalUserDataProvider` tests).
- [ ] **Step 2:** Run `mvn test -Dtest='ApplyExternalUserDataTest,CreateUserFromExternalDataTest,InternalRegistrationAcceptorTest'`. Expected: compilation failure (classes missing).
- [ ] **Step 3:** Implement the root types, use cases and `UserApiImpl` methods (`@Transactional`, and `readOnly` for the finders). `UserService.getUserWithDetails` loads the user by the id `checkForInitialRun` returns. Move `Contact.updateFrom` into `people/domain/Contact.kt`.
- [ ] **Step 4:** Point the legacy callers at the new API, using no `User` where the API covers it:
  - `FetchExternalData.execute(profile: UserProfile)` maps `Lid` to `ExternalUserUpdate`, with `subPremise = bus?.takeIf { it.isNotBlank() }` and `memberId = lidnummer`, and calls `applyExternalData`.
  - `CreateUserForExternalMember.execute(externalId): Int` maps `Lid` to `ExternalUserData` (raw `bus`) and calls `createFromExternal`. It then assigns roles through `AccessApi` as today, without the `entityManager.refresh`.
  - `CheckForInitialRunInternal` / `CheckForInitialRunExternal` return `Int?`.
- [ ] **Step 5:** Run `mvn clean test`. Expected: green.
- [ ] **Step 6:** Commit `Add people API for external user data`.

### Task 3: Organization API and the `ExternalRoleSync` SPI

**Files:**
- Modify: `organization/RoleApi.kt`, `organization/OrganizationApi.kt`, `organization/BranchApi.kt` and their implementations in `organization/application`
- Move: `organization/web/RoleDTO.kt` → `organization/RoleDTO.kt` (nested branches as `BranchSummary`), `organization/web/BranchDTO.kt` → `organization/BranchDTO.kt`, `organization/domain/BranchStatus.kt` → `organization/BranchStatus.kt`
- Create: `organization/OwnerRegistration.kt`, `access/ExternalRoleSync.kt`, `access/application/NoExternalRoleSync.kt`
- Test: `organization/application/RoleApiImplTest.kt`, `OrganizationApiImplTest.kt`, `BranchApiImplTest.kt` (extend or create), `organization/web/RoleControllerTest.kt` (JSON still has `branch{id,name,image}`)

**Interfaces:**
- Produces (`RoleApi` additions):
  ```kotlin
  fun getRole(id: Int): RoleSummary
  fun findByExternalId(externalId: String): RoleSummary?
  fun findAdminRole(): RoleSummary
  fun findStaffRoleToSync(branchId: Int): RoleSummary?
  fun ensureAdminRole(externalId: String?, backupExternalId: String?): RoleSummary?
  fun findRoleDtos(ids: Collection<Int>): Map<Int, RoleDTO>
  ```
  `getRole` throws `RoleNotFoundException` (404). `findAdminRole` throws `IllegalStateException("No admin role configured!")`. `findStaffRoleToSync` throws `BranchNotFoundException` for an unknown branch. `ensureAdminRole` saves `Role.adminRole("Admin", externalId, backupExternalId)` when no role exists, and otherwise returns the first `ADMIN` role or `null`.
- Produces: `data class OwnerRegistration(val name: String, val description: String?, val address: AddressDTO, val addressExternalId: String?, val email: String?, val mobile: String?)`. `OrganizationApi.ownerExists(): Boolean` and `OrganizationApi.createOwner(registration: OwnerRegistration)`.
- Produces: `BranchApi.findBranchDto(id: Int): BranchDTO?`.
- Produces (access root): `interface ExternalRoleSync { fun started(userId: Int, role: RoleSummary); fun ended(userId: Int, role: RoleSummary) }`. `NoExternalRoleSync` is `@ForInternalOrganization` and does nothing.

- [ ] **Step 1:** Write failing tests:
  - `should create admin role when no role exists`
  - `should return existing admin role when roles exist`
  - `should return null when roles exist but none is admin`
  - `should find role by external id`
  - `should throw when admin role is missing`
  - `should throw not found when role id is unknown`
  - `should create owner with address and contact methods when registered`
  - `should report owner exists when owner is saved`
  - `should return branch dto when branch exists`
- [ ] **Step 2:** Run the new tests. Expected: compilation failure.
- [ ] **Step 3:** Implement. Move the DTOs and `BranchStatus` and fix their imports. Point `CheckForInitialRunExternal` and `CheckForInitialRunInternal` at `ensureAdminRole`, `ownerExists` and `createOwner`, which drops their `RoleRepository` / `OrganizationRepository` use.
- [ ] **Step 4:** Run `mvn clean test`. Expected: green. The `RoleControllerTest` JSON assertions are unchanged.
- [ ] **Step 5:** Commit `Expose role, owner and branch reads for access and groepsadmin`.

### Task 4: Move user-role assignment and the internal first run into `access`

**Files:**
- Move: `controller/role/UserRoleController.kt` → `access/web/UserRoleController.kt`, `dto/role/StaffLinkRequest.kt` → `access/web/StaffLinkRequest.kt`, `dto/role/UserRoleDTO.kt` → `access/web/UserRoleDTO.kt`, `service/role/UserRoleService.kt` → `access/application/UserRoleService.kt`, `service/user/inital/CheckForInitialRunInternal.kt` → `access/application/CheckForInitialRunInternal.kt`
- Create: `access/application/MarkUserAsStaff.kt`, `MarkUserAsAdmin.kt`, `DeassignRoleFromUser.kt`
- Move + rewrite: `service/role/ExternalRoleAssigner.kt` → `groepsadmin/application/GroepsadminRoleSync.kt` (implements `ExternalRoleSync`, `@ForExternalOrganization`)
- Delete: `service/role/RoleAssigner.kt`
- Test: move `controller/role/UserRoleControllerTest.kt`, `service/role/UserRoleServiceTest.kt` and the `CheckForInitialRunInternal*` tests into the matching packages. Fold `RoleAssignerTest` into `MarkUserAsStaffTest`, `MarkUserAsAdminTest` and `DeassignRoleFromUserTest`, and `ExternalRoleAssignerTest` into `GroepsadminRoleSyncTest`.

**Interfaces:**
- Consumes: Task 3 `RoleApi`, `BranchApi.findBranchDto`, `ExternalRoleSync`. People `UserApi.findIdByUsername`, `findUserDtos`, `findProfile`.
- Produces: `MarkUserAsStaff.execute(branchId: Int, username: String): UserRoleDTO`, `MarkUserAsAdmin.execute(username: String): UserRoleDTO`, `DeassignRoleFromUser.execute(roleId: Int, username: String)`. `UserRoleDTO(id: Int?, user: UserDTO, role: RoleDTO)`, same JSON as today.

- [ ] **Step 1:** Write failing tests:
  - `should assign staff role and start external sync when user lacks it`
  - `should fail when user already has the role`
  - `should fail when branch has no staff role to sync`
  - `should throw not found when username is unknown`
  - `should assign admin role when admin role exists`
  - `should revoke role and end external sync when deassigned`
  - `GroepsadminRoleSyncTest`:
    - `should create external functions when role is not a member role`
    - `should skip external functions when role is a member role`
    - `should skip when user has no external id`
    - `should end external functions when role ends`
- [ ] **Step 2:** Run them. Expected: compilation failure.
- [ ] **Step 3:** Implement. Each use case is `@Transactional`. It resolves the user id through `UserApi` (unknown → `UserNotFoundException`) and calls `check(accessApi.assign(userId, role.id)) { "User already has this role!" }`, then `externalRoleSync.started(userId, role)`, and returns `UserRoleDTO(null, userDtos[userId]!!, roleDtos[role.id]!!)`. `DeassignRoleFromUser` calls `getRole` (404), `revoke`, then `ended`. `GroepsadminRoleSync` reads `externalId` from `userApi.findProfile(userId)` and keeps today's `memberRole` skip and log lines. `CheckForInitialRunInternal` creates the user through `UserApi.createFromLogin(userDetails)`, a new people method that saves name, first name, email, username and `birthdate = LocalDate.now()` and returns the id. It assigns the role from `ensureAdminRole(null, null)` with `AccessApi.assign`. `createFromLogin` is declared in Task 2. Implement it here with a `UserApiImplTest` case: `should save user with login names and today as birthdate when created from login`.
- [ ] **Step 4:** Run `mvn clean test`. Expected: green, with `UserRoleControllerTest` unchanged in its JSON and status assertions.
- [ ] **Step 5:** Commit `Move user role assignment into access`.

### Task 5: Extract `groepsadmin` and split `SyncService`

**Files:**
- Move into `groepsadmin/application`: everything in `service/user/sync/` except `SyncService.kt` and `CreateMedicalRecordForExternalMember.kt`, plus `service/user/inital/CheckForInitialRunExternal.kt` and `service/organization/FindExternalFunctions.kt`
- Move into `groepsadmin/web`: `controller/SyncController.kt`, `controller/role/ExternalFunctionController.kt`, `dto/role/ExternalFunction.kt`, `dto/user/ExternalMember.kt`
- Create in `groepsadmin/application`: `SyncUser.kt`, `SyncUsers.kt`, `SyncMembers.kt`, `FindUnsyncedMembers.kt`, `ClassifyMember.kt`, `FixOpenExternalRegistration.kt`, `FixNewExternalMemberId.kt`, `FixUnmatchedExternalFunctions.kt`, `FixNoActiveMembership.kt`
- Delete: `service/user/sync/SyncService.kt`, `service/user/sync/CreateMedicalRecordForExternalMember.kt` and its test
- Modify: `src/test/kotlin/be/sgl/backend/ModularityTest.kt`
- Test: move every `service/user/sync/*Test.kt`, `service/user/inital/CheckForInitialRunExternalTest.kt` and `service/organization/FindExternalFunctionsTest.kt` into `groepsadmin/application`. Split `SyncServiceTest` into `SyncUserTest`, `SyncUsersTest`, `SyncMembersTest`, `FindUnsyncedMembersTest` and the `Fix*Test`s, and add `ClassifyMemberTest`.

**Interfaces:**
- Consumes: Task 2 `UserApi` profile methods, Task 3 `RoleApi.findByExternalId` and `findRoles`, `MembershipApi.findCurrentMemberships()`.
- Produces:
  ```kotlin
  class ClassifyMember { fun execute(profile: UserProfile, openRegistrations: Map<Int, String>,
      externalMembers: MutableMap<String, ExternalMember>, correct: Boolean, report: (String) -> Unit = {}): SyncState? }
  ```
  It returns the member's state, or `null` when the user is fine or has no external link (after the `ACTIVE_MEMBERSHIP_NO_EXTERNAL_LINK` alert). It removes the user's `externalId` from `externalMembers`. With `correct = true` it accepts the open registration, saves a new member id or corrects the functions, and passes the same i18n messages `SyncService.syncMembers` sends today to `report`.
  - `SyncMembers.execute(sseEmitter: SseEmitter)`
  - `FindUnsyncedMembers.execute(): List<ExternalMember>`
  - `SyncUsers.execute(sseEmitter: SseEmitter)`
  - `SyncUser.execute(username: String)`
  - `FixOpenExternalRegistration.execute(userId: Int, requestId: String): Boolean`
  - `FixNewExternalMemberId.execute(userId: Int): Boolean`
  - `FixUnmatchedExternalFunctions.execute(userId: Int)`
  - `FixNoActiveMembership.execute(externalMember: ExternalMember)`

  `FetchUsersWithExternalOpenRegistrations.execute(): Map<Int, String>` (user id → request id).

- [ ] **Step 1:** Write failing `ClassifyMemberTest` cases, one per arm:
  - `should return open registration state when user without username has an external request`
  - `should accept request and report accepted when correcting`
  - `should report manual when acceptance fails`
  - `should alert and return null when user without username has no external id`
  - `should return member id but no account state when member id is linked`
  - `should return new member id state when a new one exists`
  - `should return no member id yet state when none exists`
  - `should alert and return null when user with username has no external id`
  - `should return unmatched functions state when functions are out of sync`
  - `should return null when functions match`
  - `should remove the user's external id from external members`
- [ ] **Step 2:** Run `mvn test -Dtest=ClassifyMemberTest`. Expected: compilation failure.
- [ ] **Step 3:** Move the files, rewrite every use case against `UserProfile` and `UserApi` (`AcceptExternalMembershipRequest` calls `linkExternalId`, `CheckForNewMemberId` calls `setMemberId`, `EndExternalFunctions` uses `findProfileByUsername` and `findProfiles`, `CreateUserForExternalMember` uses `RoleApi.findByExternalId`), implement `ClassifyMember` and the split use cases, and point `SyncController` at them. `SyncMembers` sends `sync.members.check.membership`, then everything `ClassifyMember` reports, then the `sync.members.no.membership` / `sync.members.external.functions.removed` pair for each leftover external member. `FindUnsyncedMembers` adds `HasNoActiveMembership` to the leftovers.
- [ ] **Step 4:** Port the `SyncServiceTest` assertions into the split tests unchanged: same states, same message keys and order, same mocks verified `never`.
- [ ] **Step 5:** Add `"groepsadmin"` to `STRICT_MODULES`. Run `mvn clean test`. Expected: green, `ModularityTest` included. No legacy file is left in `service/user`, `service/role`, `service/organization`, `controller/role`, `dto/role`, `dto/user`, `config` or `openapi`. Delete those empty directories.
- [ ] **Step 6:** Commit `Extract groepsadmin module and split SyncService`.

### Task 6: Docs and full build

**Files:**
- Modify: `CLAUDE.md` (migrated module list adds `groepsadmin`, legacy layers now only belcotax plus `controller/` Background, Image, Mail and Sse, the "Groepsadmin client" bullet points at `groepsadmin/application/GroepsAdminConfig.kt`, sync use cases at `groepsadmin/application`)
- Modify: `docs/superpowers/handover/2026-11-25-modulith.md` (rollout item 7 done, "Plan 8 decisions" copied from this plan, "Groepsadmin PR notes": the `RoleDTO` schema-name change, the dropped unused profile push, the deleted medical-record translation)

- [ ] **Step 1:** Update both docs.
- [ ] **Step 2:** Run `mvn clean package`. Expected: `BUILD SUCCESS`.
- [ ] **Step 3:** Commit `Update docs for groepsadmin module`.
