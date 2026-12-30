# Belcotax JSON Lines export: design

## Intent
From income year 2026, Belcotax-on-web only accepts JSON Lines (`.jsonl`), not XML. The 281.86 fiches for 2026 are due on 28 February 2027. An admin must be able to download a `.jsonl` file that Belcotax accepts and upload it by hand.

## Goals
- `GET /belcotax/dispatch` returns a valid `.jsonl` file for an income year.
- Mistakes that would get the whole file rejected are reported before download, naming the member and field.
- Moving to the final schema version means replacing one file.

## Non-goals
- Submitting through the Belcotax API (separate follow-up; it will send the same file).
- Deleting fiches that were already submitted.
- XML corrections for 2025 or earlier.
- Changing the layout of the parents' PDF.

## Constraints
- Official 2026 schemas: `161-schemas-bow-2026-20261210.zip` on the Belcotax technical documentation page. Version 9 is provisional and must not be used for real submissions. The reference version is due mid-January 2027.
- File: UTF-8, one JSON object per line. One error rejects the whole file.
- `k` is unique per sender. Resending the same `k` updates the fiche or resource.
- Amounts are decimals with at most 2 digits, never 0. Dates are `yyyy-MM-dd`. Phone numbers match `^\+[0-9]{9,15}$`.

## Approaches
1. **Maps validated against the official JSON schemas (chosen).** The rules come from FPS Finance, so a new version is a file swap. Costs one dependency, `com.networknt:json-schema-validator`.
2. **Hand-written checks.** No dependency, but the rules must be retyped and maintained every year.
3. **The official Excel template.** Little code, but it is manual and cannot be reused for the API.

## Design
- **Lines:** owner organisation, certifier organisation, contact, each distinct parent and child, then one fiche per `DeclarationForm`.
- **Keys:** `ORG-<kbo>`, `CONTACT-<owner kbo>`, `PERSON-<national number>` and `F86-<year>-<user id>-<n>`. Zone 2010 keeps the number printed on the parent's PDF.
- **Order:** a member's registrations are sorted by start, then id, so that `<n>` is stable.
- **Year:** optional `year` parameter, default the previous year. A year without a bundled schema gives a clear error.
- **Free activities** are left out of the fiches and PDFs: they give no tax benefit and Belcotax rejects 0.
- **Daily rate:** the default for 2026 becomes 17.30 (brochure, 281.86 warnings). `DISPATCH_RATE_<year>` still overrides it.
- **Removed:** the XML classes, XSD, JAXB plugin and JAXB dependencies.

## Calls made while writing this
- The representative only has a full name, so the contact's `ln` holds the full name and `fn` is omitted.
- A phone number that cannot be normalised is omitted, because it is optional.
- The frontend must save the download as `.jsonl` instead of `.xml`.
