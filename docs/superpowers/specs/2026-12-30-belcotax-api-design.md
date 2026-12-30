# Belcotax API submission: design

## Intent
An admin submits the 281.86 fiches from the site and sees whether Belcotax accepted them, instead of uploading the `.jsonl` file by hand. The manual download stays as the fallback. It is the route for the 28 February 2027 deadline, because production access needs a validation test and then up to two weeks of setup.

## Sources
- "How to access FPS Finances's APIs using the OIDC flow" (13/03/2025), called "security doc" below. Not public: never commit it or its test logins.
- "The BELCOTAX API" (30/10/2026) and `OpenAPI-20260417.zip` (v1.1.1) on the Belcotax technical documentation page.
- Client info from FPS Finance: client id `scoutsgidsenlebbeke`, scopes `openid profile belcotax-manage-api`.

## Goals
- Log in with FPS Finance, submit, and see accepted, rejected (with the reasons) or in progress.
- Keep a history of submissions.
- Run every scenario of the validation test: a valid file, a corrective file, and a wrong file that is then corrected.

## Non-goals
- Unattended submission. A legal representative logs in each time.
- Deleting fiches through the API.
- Frontend work.

## Anti-goals
- **Real member data must never reach the acceptance environment.**
- Tokens, the private key, national numbers and file contents never appear in logs, the database or error messages.

## Constraints from FPS Finance
- Authorization code flow with PKCE (`S256`, no `=` padding), `state`, `nonce` and the claims parameter `{"ecb":"<10 digits>"}`.
- The authorization code is valid for 10 seconds. Access tokens last about 5 minutes. Each refresh token works once.
- Token requests carry a client assertion: RS256, header `typ` `JWT` and `kid`; `iss` and `sub` are the client id; `aud` is the exact token endpoint; `exp` at most 30 minutes ahead; random `jti`.
- `POST /bulks/submit` takes multipart part `content`, at most 30 MiB. It returns an id, or 400 with format errors.
- `GET /bulks/{id}/validations/last` returns `accepted`, `rejected` or `inProgress`. `/feedback` lists at most 100 errors.

## Approaches
1. **Own small client on the Nimbus library that is already on the classpath (chosen).** Full control over the `ecb` claim, and tokens stay in memory. We write the flow ourselves, but Nimbus does the cryptography and token parsing.
2. **Spring Security's OAuth2 client.** Less flow code, but it expects a browser session. This API is stateless, and the extra claim and signed assertion need customising anyway.
3. **Generated client from the OpenAPI file.** The generator setup is tied to Groepsadmin packages, which is too much for three calls.

## Design
- **Start:** an admin starts a submission and gets a login address. The browser goes there.
- **Callback:** FPS Finance redirects to the public callback. A single-use `state`, valid for 10 minutes, links it to the submission. The backend gets the tokens, submits right away and redirects the browser to the site.
- **Status:** reading a submission that is in progress asks Belcotax for the current status while the login session is alive (at most 1 hour, in memory). After that, the response says that a new login is needed.
- **History:** table `belcotax_submission` with year, environment, status, Belcotax id, fiche count and problems. Problems hold the fiche reference and message, without submitted values.
- **Two modes, one setting (`belcotax.api.environment`):**
  - `production`: the backend generates the file from member data and logs in for the owner organisation's KBO number.
  - `acceptance` (default): the admin uploads a `.jsonl` file with made-up data and enters the test company's number. The backend never generates a file in this mode.
- **Switch:** the API exists only when both the private key and the client id are set.
- **Resending** is allowed, because Belcotax updates fiches with the same reference. It is refused while another submission for that year and environment is in progress.

## Open points, none blocking the build
- Whether the client type "Public" accepts the signed assertion, and whether `localhost` is allowed as redirect. Both asked at FPS Finance.
- Which schema version acceptance expects (9 or 45). Task 1 finds out.
- The production API address. FPS Finance shares it after the validation test, so production has no default and startup fails without it.
- The page the browser returns to. Default `/belcotax`, configurable.
