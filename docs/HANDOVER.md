# Current handover
Updated 2026-12-13 (Claude Code session).

## Spring Boot REST extension (this copy) — current
All 14 increments done. PDF compliance check: every section met (2026-12-13). Candidate review recorded in AI_USAGE.md.

- Decisions: Q1–Q3 approved by the candidate ("go with your recommendations..") → D14 store, D15 Spring Boot 3.5.16, D16 eligibility endpoint; D17–D19 agent choices within the approved plan, for candidate review.
- Code: business classes unchanged in behaviour; new `InMemoryRegistrationStore`, `api/`, `config/`, `application.yml`; `Main` removed.
- Verification by the agent (not independent): `mvn -B clean test` 112/112 three runs, `mvn -B clean package` 112/112 BUILD SUCCESS on JBR 17.0.14; original 61 unchanged and passing; lock-removal mutation detected by both concurrency test classes; live cURL run recorded in docs/DEMO_OUTPUT.txt.

### Candidate to do before submission
1. Read `InMemoryRegistrationStore`, `RegistrationService`, `RegistrationController`, `ApiExceptionHandler` and DECISIONS D14–D19; accept or change D17–D19 (409 for duplicates, error format, 64-char limit).
2. Run `mvn clean test` yourself on JDK 17, start the app (`mvn spring-boot:run` or IntelliJ), run `./scripts/demo-curl.sh`, and compare with docs/DEMO_OUTPUT.txt.
3. Record what you checked in AI_USAGE.md, "Candidate independent review". Done (entered by the agent at your request, from what you reported): decision reviews, your live cURL run, and your `mvn clean test` run with 112 passing. Please check the rows read correctly.
4. Done 2026-12-13 at your request: `course-registration-springboot-submission.zip` in this folder (74 entries: sources, pom, scripts, docs incl. ASSESSMENT.pdf; excludes target/, .idea/, *.iml). Agent unpacked it into a temporary folder and ran `mvn -B clean test` there on JBR 17.0.14: 112/112, BUILD SUCCESS. Not uploaded or pushed; submitting it is yours. If you edit any file, rebuild the zip.

## Original plain Java build (history; the sections below describe that build)
## Status
All six planned increments are implemented by the agent. Awaiting candidate independent review and verification before the submission package is assembled.

- Decisions: D01–D10 from planning; D11 (promote on eligibility regain), D12 (staged immutable state), D13 (no repository interface) approved by the candidate in this session. Git not used (candidate decision).
- Code: `src/main/java/org/example/registration/` (9 classes incl. `Main`), `src/test/java/org/example/registration/` (6 test classes).
- Docs brought in line with the code: README.md, REQUIREMENTS.md, TECHNICAL_DESIGN.md, DECISIONS.md, TEST_PLAN.md, LIMITATIONS.md. IMPLEMENTATION_PLAN.md and START_HERE.md marked historical.

## Verification by the agent (not independent)
- `export JAVA_HOME=$(/usr/libexec/java_home -v 17)` (JBR 17.0.14), `mvn -B clean package`: Tests run: 61, Failures: 0, Errors: 0, Skipped: 0; BUILD SUCCESS; no -Xlint warnings. Per class: DomainTest 10, RegistrationStateTest 8, RegistrationServiceSetupTest 4, EnrollTest 15, DropAndPromotionTest 20, ConcurrencyTest 4 (each 200 rounds).
- Edge-case gap review added T22–T26 (all passed first run: they characterise existing behaviour). Mutations: eligibility check moved before duplicate check → T22 failed; eligibility-update lock removed → T26 failed in 3/3 runs. Source restored and diffed identical.
- Suite run three times in a row after adding concurrency tests: 56/56 each time.
- Red runs before implementation: enroll stub 13 errors; drop/eligibility stubs 18 errors.
- Mutation checks (source restored and diffed identical each time): promote regardless of eligibility → 6 failures; stop at first ineligible → 3 errors; no promotion on eligibility update → 2 errors; locks removed → all 3 concurrency tests failed in 3 of 3 runs.
- Demo: `java -jar target/course-registration-1.0.0.jar` (ran on the default JDK 26) printed the expected walkthrough (16 steps after adding the live-eligibility step).

## Candidate independent verification
Not yet performed. To do: read RegistrationService/RegistrationState and the promotion tests, run `mvn clean test` and the demo yourself, record what you checked and any changes in AI_USAGE.md ("Candidate independent review" section).

## Next
1. Candidate review of the final code and docs; any fixes.
2. Candidate fills in the independent review section of AI_USAGE.md.
3. Assemble the local submission package (zip of sources, pom, docs; excludes target/ and .idea/). No upload or push.
