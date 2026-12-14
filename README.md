# Course waitlist REST service: enrollment, drop and FIFO promotion for one offering

A minimal Spring Boot REST service for the "Focused AI-Assisted Engineering Assessment: Course Waitlist" (docs/ASSESSMENT.pdf). No starter project was supplied. The original submission is a plain Java in-memory service (kept unchanged in a separate folder); this copy exposes the same, unchanged business rules over HTTP. In-memory, one offering; no frontend, database, security or deployment.

## Policy in one paragraph
Learners must currently meet the prerequisite (an `eligible` flag) to enroll, join the waitlist or be promoted. When the offering is full, eligible learners join a FIFO waitlist once. When a seat frees up, the earliest **eligible** waiting learner is promoted in the same atomic step; an ineligible learner at the front is **skipped but keeps their place**. If a waiting learner becomes eligible while a seat is free, they are promoted at once, so a newcomer never takes a seat ahead of them. A dropped learner may enroll again as a new request. Full rationale: docs/REQUIREMENTS.md and docs/DECISIONS.md.

## Prerequisites
- JDK 17 (verified on JetBrains Runtime 17.0.14). Spring Boot 3.5.16 also runs on newer JDKs, but the tests were run on 17.
- Maven 3.9+ (verified with 3.10.2)
- Internet access the first time, for Maven to download Spring Boot and plugins

## Commands
Run from this folder. If your default `java` is not 17, set `JAVA_HOME` first:
```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
```
Run all tests (112: 61 original business tests, 51 new):
```bash
mvn clean test
```
Start the application on http://localhost:8080 (Ctrl+C to stop):
```bash
mvn spring-boot:run
```
Or build the jar (also runs the tests) and start it:
```bash
mvn clean package
```
```bash
java -jar target/course-registration-springboot-1.0.0.jar
```
With the application running, in a second terminal, run the full 20-step workflow over HTTP. Restart the application first if you want to run it again, because state is in memory:
```bash
./scripts/demo-curl.sh
```
A recorded run is in docs/DEMO_OUTPUT.txt.

## IntelliJ IDEA
1. File → Open → select this folder (the `pom.xml`) → Open as Project; trust the Maven project.
2. File → Project Structure → Project → SDK: a JDK 17. Also check Settings → Build Tools → Maven → Runner → JRE is JDK 17.
3. Run the app: open `CourseRegistrationApplication` and click the green run icon next to `main`.
4. Run the tests: right-click `src/test/java` → Run 'All Tests' (or Maven tool window → Lifecycle → test).
5. Try requests: run `scripts/demo-curl.sh` from the IntelliJ terminal, or use the cURL commands below.

## Demonstration data (src/main/resources/application.yml)
Offering `CS101-F26`, capacity 2. Learners `ana`, `ben`, `cara`, `dev` meet the prerequisite; `eli` does not. Every start begins with no enrollments and an empty waitlist.

## API summary
| Request | Success | Business errors |
|---|---|---|
| `POST /api/offerings/{offeringId}/enrollments` body `{"learnerId":"ana"}` | 201 `ENROLLED`, 202 `WAITLISTED` | 409 `ALREADY_ENROLLED` / `ALREADY_WAITLISTED`, 422 `PREREQUISITE_NOT_MET`, 404 `LEARNER_NOT_FOUND` / `OFFERING_NOT_FOUND` |
| `DELETE /api/offerings/{offeringId}/enrollments/{learnerId}` | 200 `DROPPED` + `promoted` | 409 `NOT_ENROLLED` (repeated drop, waitlisted, never enrolled), 404 |
| `PUT /api/offerings/{offeringId}/learners/{learnerId}/eligibility` body `{"eligible":false}` | 200 `UPDATED` + `promoted` | 404 |
| `GET /api/offerings/{offeringId}` | 200 seats and enrolled list | 404 |
| `GET /api/offerings/{offeringId}/waitlist` | 200 entries with 1-based `position` and `eligible` | 404 |

Invalid or malformed input returns 400 (`VALIDATION_FAILED`, `MALFORMED_REQUEST`). Every error uses one format (RFC 9457 Problem Details plus `code` and `errors`). Full contract, examples and status mapping: docs/TECHNICAL_DESIGN.md §3.

Example:
```bash
curl -i -X POST http://localhost:8080/api/offerings/CS101-F26/enrollments -H 'Content-Type: application/json' -d '{"learnerId":"ana"}'
```

## Layout
- `src/main/java/org/example/registration/`: business service and domain (framework-free): `RegistrationService`, `InMemoryRegistrationStore` (repository + lock), `RegistrationState`, records and result types; `CourseRegistrationApplication` (entry point)
- `.../registration/api/`: `RegistrationController`, `ApiExceptionHandler`, `OutcomeMapper`, `dto/`
- `.../registration/config/`: `RegistrationProperties`, `RegistrationConfiguration`
- `src/test/java/...`: 6 original business test classes, plus store, startup, MockMvc, failure-handling and HTTP concurrency tests (docs/TEST_PLAN.md)

## Documents
| Deliverable | File |
|---|---|
| Design specification (incl. REST contract) | docs/TECHNICAL_DESIGN.md |
| Requirements and assumptions | docs/REQUIREMENTS.md |
| Decision record | docs/DECISIONS.md |
| Test plan and traceability | docs/TEST_PLAN.md |
| AI prompt and use record | docs/AI_USAGE.md |
| Limitations and follow-up risks | docs/LIMITATIONS.md |
| Current status and verification | docs/HANDOVER.md |
| Migration discovery record | docs/MIGRATION_PLAN.md |
