# Belcotax API Submission Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An admin logs in with FPS Finance, submits the 281.86 fiches through the Belcotax API and sees the result.

**Architecture:** Two adapters in the `belcotax` module (login and API) sit behind single-purpose use cases. Logins and tokens live in memory; submissions live in one table. The `.jsonl` file comes from the existing `BelcotaxService.getDispatch(year)`.

**Tech Stack:** Kotlin, Spring Boot 4.1 `RestClient`, Nimbus `oauth2-oidc-sdk` (already on the classpath), Flyway, `MockRestServiceServer` for tests.

**Spec:** `docs/superpowers/specs/2026-12-30-belcotax-api-design.md`

## Global Constraints

- Branch `feature/belcotax-api`. Follow `code-style`, `git-workflow` and `.claude/rules/testing.md`; never push.
- `allowedDependencies` of the module stay unchanged.
- In `acceptance`, no code path may send generated member data.
- Tokens, codes, the private key, national numbers and file contents are never logged, stored or put in messages.
- API beans carry `@WhenNotBlank("belcotax.api.client-id")`. `BelcotaxSigningKey` keeps its own condition; a client id without a private key fails at startup.
- Time comes from an injected `java.time.Clock`.
- Tests never call FPS Finance.

## Review Focus

- The callback is opened twice or with an unknown `state`: nothing is submitted, and the user sees a clear message (Task 5).
- The admin cancels the login: the submission becomes `FAILED` and can be started again (Task 5).
- The connection drops while sending: `FAILED`, with a message that resending is safe (Task 5).
- The backend restarts while a submission is in progress: the status asks for a new login instead of an error (Task 6).
- Belcotax returns a non-JSON error page: a readable message, not a parse error (Task 3).

---

### Task 1: Try the API with a test token (with the user)

- [ ] **Step 1:** The user opens the TestFineAPI page from the security doc, logs in with a test user and gets an access token. It is valid for about 5 minutes.
- [ ] **Step 2:** Make two files with made-up people and that test company as owner: one with fiche schema `:86:9`, one with `:86:45`.
- [ ] **Step 3:** The user runs, with the token in `$TOKEN`:

```bash
curl -i -H "Authorization: Bearer $TOKEN" -F "content=@fictional-9.jsonl" https://wsapi-a.minfin.be/Belcotax/Bulk/OAU/v1/bulks/submit
```

- [ ] **Step 4:** Record the accepted schema version and the exact response bodies (without the token) in the spec. Use them as test fixtures in Task 3. If this task has to wait, start with Task 2 and use the OpenAPI examples.

### Task 2: Settings

**Files:** create `application/BelcotaxApiProperties.kt` and its test; modify `application.yml`, the deploy workflow and `CLAUDE.md`.

**Interfaces:**
- Produces: `BelcotaxApiProperties(clientId: String, environment: BelcotaxEnvironment, authUrl: String, apiUrl: String, redirectUri: String, returnUrl: String)` and `enum class BelcotaxEnvironment { ACCEPTANCE, PRODUCTION }` in `domain`

- [ ] **Step 1: Failing tests**, using `ApplicationContextRunner`:
  - No client id: no bean.
  - Client id only: `ACCEPTANCE`, auth URL `https://fediamapi-a.minfin.be/sso/oauth2`, API URL `https://wsapi-a.minfin.be/Belcotax/Bulk/OAU/v1`.
  - `production` without `api-url`: startup fails and names `belcotax.api.api-url`.
  - `production` with an acceptance host (`-a.minfin.be`) in either URL: startup fails. The reverse also fails.
- [ ] **Step 2: Implement.** Production auth URL: `https://fediamapi.minfin.fgov.be/sso/oauth2`. YAML variables: `BELCOTAX_CLIENT_ID`, `BELCOTAX_ENVIRONMENT`, `BELCOTAX_API_URL`, `BELCOTAX_REDIRECT_URI` (default `${spring.application.public-base-url}/api/belcotax/oauth/callback`) and `BELCOTAX_RETURN_URL` (default `${spring.application.base-url}/belcotax`). The workflow passes the first three from `vars`.
- [ ] **Step 3: Run the tests; expect PASS. Commit** `Add the Belcotax API settings`

### Task 3: Belcotax API client

**Files:** create `application/BelcotaxApiClient.kt`, `domain/BulkResult.kt`, and a test with `MockRestServiceServer`.

**Interfaces:**
- Produces:
  - `submit(accessToken: String, file: ByteArray): SubmitResult`: `Accepted(bulkId: String, count: Int)` or `Refused(problems: List<BulkProblem>)`
  - `status(accessToken: String, bulkId: String): BulkStatus`: `ACCEPTED`, `REJECTED` or `IN_PROGRESS`
  - `feedback(accessToken: String, bulkId: String): List<BulkProblem>`
  - `data class BulkProblem(val key: String?, val line: Int?, val fields: List<String>, val message: String)`

- [ ] **Step 1: Failing tests**
  - Submit sends `Authorization: Bearer <token>` and multipart part `content` with file name `belcotax.jsonl`. `{"id":"123","count":4}` gives `Accepted("123", 4)`.
  - A 400 with the "Zone 2079" example from the API doc gives one problem: key `4546jhkh`, line 1, fields `$.2079` and `$.2138`, and the Dutch message.
  - An issue with `"value": "85031512369"` gives a problem without that value.
  - Each of the three statuses is mapped.
  - 401, 403, 500 and an HTML body throw `LocalizedException("belcotax.api.unavailable", <http status>)`.
- [ ] **Step 2: Implement** with `RestClient`: connect timeout 10 seconds, read timeout 60 seconds.
- [ ] **Step 3: Run the tests; expect PASS. Commit** `Add the Belcotax API client`

### Task 4: Login with FPS Finance

**Files:** create `application/BelcotaxLoginClient.kt`, `application/BelcotaxLogins.kt` and tests; modify `BelcotaxSigningKey.kt`.

**Interfaces:**
- Produces:
  - `BelcotaxSigningKey.sign(claims: JWTClaimsSet): SignedJWT`; `publicKeySet()` still contains no private part
  - `BelcotaxLoginClient.start(enterpriseNumber: String): PendingLogin(url: URI, state: String, nonce: String, codeVerifier: String, enterpriseNumber: String)`
  - `BelcotaxLoginClient.finish(login: PendingLogin, code: String): BelcotaxTokens(accessToken: String, refreshToken: String, expiresAt: Instant)`
  - `BelcotaxLoginClient.refresh(tokens: BelcotaxTokens): BelcotaxTokens`
  - `BelcotaxLogins` (in memory): `remember(submissionId: Int, login: PendingLogin)`, `take(state: String): Pair<Int, PendingLogin>?`, `open(submissionId: Int, tokens: BelcotaxTokens)`, `accessToken(submissionId: Int): String?`

- [ ] **Step 1: Failing tests**
  - The URL has `response_type=code`, scope `openid profile belcotax-manage-api`, `code_challenge_method=S256`, a 43-character challenge and `claims={"ecb":"0800342347"}`. Two logins have different `state`, `nonce` and verifier.
  - The assertion verifies against `publicKeySet()`, has `typ` `JWT`, the published `kid`, `iss` = `sub` = client id, `aud` = `<auth-url>/access_token`, `exp` 5 minutes ahead, and a different `jti` each time.
  - `finish` rejects an ID token with another nonce, issuer, audience or `customerEcb`, or one that has expired.
  - `take` works once and returns `null` after 10 minutes.
  - `accessToken` refreshes when less than 30 seconds remain, stores the new refresh token, and returns `null` after 1 hour or when refreshing fails. Two simultaneous calls refresh once.
  - `toString()` of the login and token classes shows no secrets.
- [ ] **Step 2: Implement** with Nimbus. Build the assertion as a `SignedJWT` with an explicit `typ`, because Nimbus does not set it by default. The ID token arrives directly over TLS, so the security doc allows checking its claims without its signature.
- [ ] **Step 3: Run the tests; expect PASS. Commit** `Add the FPS Finance login`

### Task 5: Start and submit

**Files:** create `db/migration/V7__belcotax_submission.sql`, `domain/SubmissionStatus.kt`, `domain/entity/BelcotaxSubmission.kt`, `domain/repository/BelcotaxSubmissionRepository.kt`, `application/usecase/StartSubmission.kt`, `application/usecase/CompleteSubmission.kt`, a `BelcotaxSubmissionTestMother` and tests.

**Interfaces:**
- Produces:
  - `enum class SubmissionStatus { AWAITING_LOGIN, IN_PROGRESS, ACCEPTED, REJECTED, FAILED }`
  - `StartSubmission.execute(year: Int): URI` (production) and `StartSubmission.executeTest(file: ByteArray, enterpriseNumber: String): URI` (acceptance)
  - `CompleteSubmission.execute(state: String, code: String?): Int?`: the submission id, or `null` for an unknown or used `state`

- [ ] **Step 1: Migration.** Table `belcotax_submission`: `id` auto increment, `year` int, `environment` varchar(20), `status` varchar(20), `bulk_id` varchar(100) null, `fiche_count` int, `problems` longtext null (JSON), plus the `Auditable` columns with the types `payment` uses.
- [ ] **Step 2: Failing tests**
  - Production generates the file at the start, so invalid data is reported before the login. It logs in for the owner's KBO number.
  - `execute` in acceptance and `executeTest` in production both throw `IllegalStateException`, and `BelcotaxService` is never called in acceptance.
  - A test file needs a 10-digit number and at least one line whose `$s` starts with `urn:f:d:`. The year comes from that line.
  - A start is refused while the same year and environment is `IN_PROGRESS`. An older `AWAITING_LOGIN` becomes `FAILED`.
  - Completing gives `IN_PROGRESS` with the bulk id, or `REJECTED` with problems.
  - No code (cancelled), a failed login and an I/O error give `FAILED` with a message and no exception.
  - A second call with the same `state` returns `null` and submits nothing.
  - The file waits in memory with the login and is gone after `take`.
- [ ] **Step 3: Implement.** Do not hold a database transaction open during HTTP calls.
- [ ] **Step 4: Run the tests; expect PASS. Commit** `Submit fiches through the Belcotax API`

### Task 6: Endpoints and status

**Files:** create `web/BelcotaxSubmissionController.kt`, `web/dto/SubmissionDTO.kt`, `application/usecase/RefreshSubmission.kt` and tests; modify the messages and `CLAUDE.md`.

**Interfaces:**
- Produces, under `/belcotax`:

| Endpoint | Access | Result |
|---|---|---|
| `POST /submissions?year=` | `@OnlyAdmin` | `{ "loginUrl": … }` |
| `POST /submissions/test` (multipart `file`, `enterpriseNumber`) | `@OnlyAdmin` | `{ "loginUrl": … }` |
| `GET /submissions` | `@OnlyAdmin` | history, newest first |
| `GET /submissions/{id}` | `@OnlyAdmin` | submission, refreshed when in progress |
| `POST /submissions/{id}/login` | `@OnlyAdmin` | `{ "loginUrl": … }`, only to check the status |
| `GET /oauth/callback` | `@Public` | 302 to `<return-url>?submission=<id>`, or `?error=login` |

- [ ] **Step 1: Failing tests**
  - `RefreshSubmission`: accepted; rejected with feedback; still in progress; finished submissions make no call; without a session, `loginRequired` is `true`.
  - A login for an existing submission checks its status and never submits the file again.
  - `@IntegrationTest`: every admin endpoint gives 403 for a normal user. The callback works without a bearer token and redirects only to the configured return URL.
  - Response JSON contains no token, code or `state`, apart from `loginUrl`.
  - The API endpoints do not exist without a client id.
- [ ] **Step 2: Implement.** The shared test context needs a client id and key. Set them in `application-test.yml`, and replace both clients in `TestConfigurations`, like `MockedCheckoutProvider`.
- [ ] **Step 3: Run the full suite; expect PASS. Commit** `Add the Belcotax submission endpoints`

### Task 7: Acceptance and validation test (with the user)

- [ ] **Step 1:** The user confirms that FPS Finance registered the JWKS and redirect URLs, and that the published key is reachable.
- [ ] **Step 2:** Log in with the test user and submit made-up files: a valid one, a corrective one, and a wrong one that is then corrected. Each scenario must end in `ACCEPTED`. Save the submission ids as proof.
- [ ] **Step 3:** The user requests "Validation test to use BELCOTAX-API in PRD", and then submits the production URLs with a new key.
- [ ] **Step 4:** Once production is approved: set the new key, `BELCOTAX_ENVIRONMENT=production` and `BELCOTAX_API_URL`, and replace the provisional fiche schema if that has not been done yet.
