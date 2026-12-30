# Belcotax JSON Lines Export Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `GET /belcotax/dispatch` returns a validated JSON Lines file with the 281.86 fiches for Belcotax-on-web.

**Architecture:** The existing selection of registrations into `DeclarationForm`s stays. New use cases turn the forms into `DispatchLine`s and validate each line against the bundled official JSON schemas. The service writes them as UTF-8 lines, and the XML code is removed.

**Tech Stack:** Kotlin, Spring Boot 4.1, Jackson 3 (`tools.jackson`), `com.networknt:json-schema-validator:3.0.9`.

**Spec:** `docs/superpowers/specs/2026-12-30-belcotax-jsonl-design.md`

## Global Constraints

- Follow the `code-style` and `git-workflow` skills and `.claude/rules/testing.md`: no comments except `// TODO:`, BDD test names, test mothers, never push.
- All code stays in the `belcotax` module. `ModularityTest` must pass with unchanged `allowedDependencies`.
- `mvn` is not on PATH; use `~/.m2/wrapper/dists/apache-maven-3.9.11-bin/*/apache-maven-3.9.11/bin/mvn.cmd`. Integration tests need Docker.
- Keys: `ORG-<kbo>`, `CONTACT-<owner kbo>`, `PERSON-<national number>`, `F86-<year>-<user id>-<n>`.
- Amounts: `BigDecimal`, scale 2, `HALF_UP`. Dates: ISO `yyyy-MM-dd`.
- Absent or blank values are left out of the JSON. Never write `null` or `""`.
- National numbers never appear in logs or error messages.

## Review Focus

- A member whose only activity was free: no fiche and no crash (Task 1).
- Two siblings with the same parent: the parent appears once (Task 3).
- Twins with the same initials: different fiche keys (Task 1).
- A parent contact with the child's national number: reported by name, because Belcotax blocks it (Task 4).
- A house number suffix stored as an empty string: left out (Task 2).

---

### Task 1: Prepare the form data

**Files** (under `src/main/kotlin/be/sgl/backend/belcotax/`):
- Modify: `domain/DeclarationForm.kt`, `application/usecase/IsRelevantActivityRegistration.kt`, `application/usecase/FilterIntoValidFormData.kt`
- Test: the matching test classes; create `domain/DeclarationFormTest.kt` in the test tree

**Interfaces:**
- Produces: `DeclarationForm.reference: String`. `FilterIntoValidFormData.execute` keeps its signature, returns an empty list for no registrations, and sorts by `start`, then `id`.

- [ ] **Step 1: Create the branch** `feature/belcotax-jsonl` from `refactor/modulith-foundation`, because `main` lacks the `belcotax` module. Commit the spec and this plan as `Plan the Belcotax JSON Lines export`.
- [ ] **Step 2: Write the failing tests**
  - `DeclarationFormTest`, `should build the reference from year, user id and index`: user id 7, index 1, activity in 2026 gives `F86-2026-7-2`.
  - `DeclarationFormTest`, `should give twins with the same initials different references when their other data is equal`: ids 7 and 8 give different `reference`s.
  - `IsRelevantActivityRegistrationTest`, `should not be relevant when the activity was free`: age 8, price `0.0` gives `false`.
  - `FilterIntoValidFormDataTest`: remove `@Disabled` from `should return no forms when there are no registrations`.
  - `FilterIntoValidFormDataTest`, `should order the activities by start when registrations are unordered`: registrations in March and January give `activity1` in January.
  - `FilterIntoValidFormDataTest`, `should use the 2026 default rate when none is configured`: stub `settingApi.getOrDefault("DISPATCH_RATE_2026", 17.3)` and expect `form.rate == 17.3`. The existing 2025 tests keep `14.4`.
- [ ] **Step 3: Run them.** `mvn test -Dtest='DeclarationFormTest,IsRelevantActivityRegistrationTest,FilterIntoValidFormDataTest'`. Expected: FAIL; `reference` does not compile.
- [ ] **Step 4: Implement.** Add `price > 0` to the relevance check. Return early on an empty list. Add `DEFAULT_DISPATCH_RATES = mapOf(2026 to 17.3)`, falling back to `DEFAULT_DISPATCH_RATE`.
- [ ] **Step 5: Run again.** Expected: PASS.
- [ ] **Step 6: Commit** `Prepare declaration forms for JSON Lines`

### Task 2: Formatting helpers

**Files:**
- Create: `application/DispatchFormatting.kt` and `DispatchFormattingTest.kt` (same package in the test tree)

`BelcotaxFormatting.kt` stays until Task 5, because the XML code uses it.

**Interfaces:**
- Produces (all `internal`):
  - `fun jsonObjectOf(vararg entries: Pair<String, Any?>): Map<String, Any>`: keeps order; drops nulls, blank strings and empty maps
  - `fun Double.asAmount(): BigDecimal`
  - `fun String.asInternationalPhoneNumber(): String?`
  - `fun String.asBelcotaxCountry(): String?`
  - `fun Address.asBelcotaxAddress(): Map<String, Any>` with keys `s`, `n`, `b`, `p`, `c`, `l`

- [ ] **Step 1: Write the failing tests**

```kotlin
assertThat(jsonObjectOf("a" to "x", "b" to null, "c" to " ", "d" to emptyMap<String, Any>())).isEqualTo(mapOf("a" to "x"))
assertThat((10.1 + 20.2).asAmount()).isEqualTo(BigDecimal("30.30"))
assertThat(address().subPremise("").build().asBelcotaxAddress())
    .isEqualTo(mapOf("s" to "Kerkstraat", "n" to "1", "p" to "9280", "c" to "Lebbeke", "l" to "150"))
```

  Parameterized:
  - Phone: `0471234567`, `0471/23.45.67`, `+32 471 23 45 67` and `0032471234567` give `+32471234567`; `abc` and `123` give `null`.
  - Country: `BE` 150, `NL` 129, `GB` and `UK` 112, `LU` 113, `FR` 111, `DE` 103, `XX` `null`.
- [ ] **Step 2: Run.** `mvn test -Dtest=DispatchFormattingTest`. Expected: FAIL (does not compile).
- [ ] **Step 3: Implement.** Phone: remove spaces and `/.-()`, turn a leading `00` into `+` and a leading single `0` into `+32`, then return it only if it matches `^\+[0-9]{9,15}$`. A missing country is reported in Task 4, because the schema requires `l`.
- [ ] **Step 4: Run again.** Expected: PASS.
- [ ] **Step 5: Commit** `Add JSON Lines formatting helpers`

### Task 3: Build the lines

**Files:**
- Create: `domain/DispatchLine.kt`, `application/usecase/CreateDispatchLines.kt`, `application/usecase/CreateFicheLine.kt`, plus tests for both use cases

**Interfaces:**
- Consumes: Task 1 `reference`; Task 2 helpers; `OrganizationApi`
- Produces:
  - `data class DispatchLine(val label: String, val content: Map<String, Any>)`; `label` is what an admin recognises, such as `Janssens Jan (F86-2026-7-1)` or an organisation name
  - `CreateFicheLine.execute(form: DeclarationForm, schemaId: String, ownerKbo: String, certifierKbo: String): DispatchLine`
  - `CreateDispatchLines.execute(forms: List<DeclarationForm>, ficheSchemaId: String): List<DispatchLine>`

- [ ] **Step 1: Write the failing fiche test**, `should describe every period when the form has two activities`. Use user id 7, 1-7 July 2026 for 160.0, 1-3 August 2026 for 30.3 and rate 17.3:

```kotlin
assertThat(line.content).isEqualTo(mapOf(
    "\$s" to "urn:f:d:2026:86:9", "k" to "F86-2026-7-1", "2010" to form.id, "2031" to "2",
    "4101" to listOf(
        mapOf("2055" to "2026-07-01", "2056" to "2026-07-07", "2110" to 7, "2111" to BigDecimal("22.86"), "2060" to BigDecimal("160.00")),
        mapOf("2055" to "2026-08-01", "2056" to "2026-08-03", "2110" to 3, "2060" to BigDecimal("30.30"))),
    "b" to "PERSON-85031512369", "childRef" to "PERSON-15031512383",
    "c" to "CONTACT-0417035068", "d" to "ORG-0417035068", "certRef" to "ORG-0123456789"))
```

- [ ] **Step 2: Write the failing `CreateDispatchLinesTest`**
  - `should list resources before the fiches`: `$s` order is `urn:r:d:o:1`, `urn:r:d:o:1`, `urn:r:d:c:1`, `urn:r:d:p:1`, `urn:r:d:p:1`, then the fiche.
  - Organisation content: `$s`, `k`, `i.cbein`, `n.nl`, `a`. The name `Certifier & Partners` keeps its `&`.
  - Contact content: `$s`, `k`, `ln` = `[representative.fullName]`, `e` = owner email, `p.m` = owner mobile, `l`. `p` is absent without a mobile. `l` is `fr` or `de` for those locales, otherwise `nl`.
  - Person content: `$s`, `k`, `i.ssin`, `fn`, `ln`, `a`. The child also has `bd`.
  - `should list a parent once when two siblings share it`
  - `should list an organisation once when the owner is also the certifier`
  - `should fail when the owner has no kbo number`: `IllegalStateException` containing the owner name. Do the same for the certifier.
- [ ] **Step 3: Run.** `mvn test -Dtest='CreateFicheLineTest,CreateDispatchLinesTest'`. Expected: FAIL (does not compile).
- [ ] **Step 4: Implement both use cases.** Remove duplicates by `content["k"]`, keeping the first. Parent and child both use `form.address`.
- [ ] **Step 5: Run again.** Expected: PASS.
- [ ] **Step 6: Commit** `Create Belcotax lines from declaration forms`

### Task 4: Validate against the official schemas

**Files:**
- Modify: `pom.xml`, `src/main/resources/messages_nl_BE.properties`
- Create: `src/main/resources/belcotax/{organisation,person,contact}.json`, `src/main/resources/belcotax/2026/fiche_86.json`, `application/DispatchSchemas.kt`, `application/usecase/ValidateDispatchLines.kt`, plus tests

**Interfaces:**
- Consumes: `DispatchLine`
- Produces:
  - `@Component class DispatchSchemas(jsonMapper: JsonMapper)` with `fun ficheSchemaId(year: Int): String` and `fun validate(content: Map<String, Any>): List<String>`
  - `ValidateDispatchLines.execute(lines: List<DispatchLine>)`: returns normally or throws `LocalizedException`

- [ ] **Step 1: Add the schemas.** Download `https://financien.belgium.be/sites/default/files/downloads/161-schemas-bow-2026-20261210.zip`. Copy the `_nl` files unchanged: `resources/resource_{organisation,person,contact}_nl.json` and `fiches/fiche_2026_86_9_nl.json`.
- [ ] **Step 2: Add the dependency** `com.networknt:json-schema-validator:3.0.9`. Exclude `tools.jackson.dataformat:jackson-dataformat-yaml`, so that Spring does not register a YAML converter. The validator was tried without it and works.
- [ ] **Step 3: Write the failing tests**
  - `DispatchSchemasTest`: `ficheSchemaId(2026)` is `urn:f:d:2026:86:9`. `ficheSchemaId(2025)` throws `LocalizedException` with key `belcotax.service.dispatch.unsupported.year`.
  - `ValidateDispatchLinesTest`, with real `DispatchSchemas` and lines from the Task 3 use cases:
    - `should accept the lines when all data is valid`
    - One failing case each, where the exception's parameter contains the line's label and the path: amount `0.00` (`/4101/0/2060`), date `2026-13-01` (`/4101/0/2055`), country `XX` (`/a`), and no owner email (`e`)
    - `should report every problem when several lines are invalid`
    - `should report the child when the parent has the same national number`
    - `should not reveal national numbers when one is invalid`
- [ ] **Step 4: Run.** `mvn test -Dtest='DispatchSchemasTest,ValidateDispatchLinesTest'`. Expected: FAIL (does not compile).
- [ ] **Step 5: Implement `DispatchSchemas`.** The official files name a Belcotax metaschema that the library cannot resolve, so replace `$schema` in memory. Date checks are off by default. This was checked against version 9:

```kotlin
val registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
val node = jsonMapper.readTree(resource.inputStream) as ObjectNode
node.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
val schema = registry.getSchema(node)
schema.validate(jsonMapper.valueToTree<JsonNode>(content)) { context ->
    context.executionConfig { it.formatAssertionsEnabled(true) }
}
```

  Read the fiche schema id from the file's `$id`, so that a new version only needs a new file. Register the resource schemas under `urn:r:d:o:1`, `urn:r:d:p:1` and `urn:r:d:c:1`. Choose the schema by the line's `$s`. Return each error's `toString()`, which holds the path and message.
- [ ] **Step 6: Implement `ValidateDispatchLines`.** Collect `<label>: <error>` for all lines, plus the rule that `b` and `childRef` differ. If there are any, throw `LocalizedException("belcotax.service.dispatch.invalid", problems.joinToString("\n"))`. Messages:

```properties
belcotax.service.dispatch.invalid = Het Belcotax-bestand bevat fouten: {0}
belcotax.service.dispatch.unsupported.year = Voor inkomstenjaar {0} is geen Belcotax-schema beschikbaar!
```

  Pass the year as a `String`, so that it is not formatted as `2.025`.
- [ ] **Step 7: Run again.** Expected: PASS.
- [ ] **Step 8: Commit** `Validate Belcotax lines with the official schemas`

### Task 5: Switch the endpoint and remove the XML

**Files:**
- Modify: `application/BelcotaxService.kt`, `web/BelcotaxController.kt`, their tests, `pom.xml`, `CLAUDE.md`
- Delete: `CreateDispatch.kt`, `CreateFiche.kt`, `BelcotaxFormatting.kt`, `CreateDispatchTest.kt`, `CreateFicheTest.kt`, `src/main/resources/xsd/Belcotax-2023.xsd`

**Interfaces:**
- Consumes: Tasks 3 and 4; `FindRelevantRegistrations.forYear(year)`
- Produces: `BelcotaxService.getDispatch(year: Int): ByteArray`, replacing `getDispatchForPreviousYear()`

- [ ] **Step 1: Update the tests first**
  - `BelcotaxServiceTest`: port the three dispatch tests to `getDispatch(2026)`. Assert that validation runs before the bytes are returned, that each line ends with `\n`, and that `Financiën` survives as UTF-8. Pass a real `JsonMapper`.
  - `BelcotaxControllerTest`: request `/belcotax/dispatch?year=2026`. Give `persistChildWithPaidActivity` a year parameter (default `fiscalYear`), and give the persisted owner an email if it has none. Expect 200, `application/x-ndjson`, `Content-Disposition: attachment; filename="belcotax-281.86-2026.jsonl"`, a body containing `"ln":["$PARENT_NAME"]` and `"ln":["$CHILD_NAME"]`, and every line parsing as JSON.
  - `BelcotaxControllerTest`: an admin requesting `year=2025` gets 400. The existing 403 test stays.
- [ ] **Step 2: Run.** `mvn test -Dtest='BelcotaxServiceTest,BelcotaxControllerTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.** The controller takes `@RequestParam(required = false) year: Int?`, defaulting to the previous year, keeps `@OnlyAdmin`, and returns `ResponseEntity<ByteArray>` with `APPLICATION_NDJSON`. Update the Swagger text. The service resolves `ficheSchemaId(year)` first, so an unsupported year fails early. `getFormsForPreviousYear()` keeps its behaviour.
- [ ] **Step 4: Remove the XML code.** Delete the files above, the `jaxb2-maven-plugin` block, its version property, and the `jakarta.xml.bind-api` and `jaxb-runtime` dependencies. If the build shows another user of JAXB, keep the dependencies and say so in the commit body.
- [ ] **Step 5: Update `CLAUDE.md`:** the "Documents and mail" and "Generated code" sections describe the JSON Lines export and `src/main/resources/belcotax/` instead of JAXB and the XSD.
- [ ] **Step 6: Run everything.** `mvn clean package`. Expected: BUILD SUCCESS, including `ModularityTest`. Commit `docs/modules/` if it was regenerated.
- [ ] **Step 7: Commit** `Export the Belcotax dispatch as JSON Lines`

### Task 6: Accept with Belcotax (with the user)

- [ ] **Step 1:** Run the app with the `run-local` skill, download a file with fictional members, and check it by eye.
- [ ] **Step 2:** The user uploads it on the test file tab ("Zending per testbestand") in Belcotax-on-web. The documentation page asks for schema version 45 in the API test environment. If the upload rejects version 9, change `:86:9` to `:86:45` in a copy of the file. Turn every reported error into a failing test, then fix it.
- [ ] **Step 3 (mid-January 2027):** Replace `belcotax/2026/fiche_86.json` with the reference version, update the expected id in the tests, run `mvn test`, and commit `Use the final 2026 Belcotax schema`. Do not submit real data before this step.
