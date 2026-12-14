# Implementation plan
Historical working document (pre-implementation plan). Increments 1–6 were followed in the Claude Code session of 2026-12-13; actual outcomes are in HANDOVER.md and AI_USAGE.md. Differences: repository interface dropped (D13); Git not used (candidate decision).
1. Preflight: read PDF, check environment, review open decisions. Confirm local project path and no starter/rubric. Record actual decisions.
2. Foundation: create pom.xml (Java release 17, pinned compiler and Surefire plugins, JUnit Jupiter test dependency), standard Maven tree, neutral package, domain records/classes and result types. Compile and test validation.
3. Repository: implement encapsulated ordered state, shared lock, snapshots, controlled eligibility updates, approved atomicity approach. Test storage and invariants.
4. Enrollment: implement validation, duplicate checks, eligibility and capacity/queue behavior. Test T01–04, T07, T11, T13, T15.
5. Drop/promotion: implement single locked operation and FIFO scan, dynamic eligibility, retention, all vacancies. Test T05–06, T08–10, T12, T14.
6. Reliability: concurrency, failure handling, snapshot safety, review edge cases; test T16–21. Add deterministic Main demo and run it.
7. Final review: run clean tests, package and run demo, update design and README with actual commands/results, limitations and AI record. Candidate independently reviews and runs tests. Check all PDF deliverables. Prepare local submission package only after approval.

Suggested assessment effort 7–8 hours overall; planning already done. Prioritize required acceptance criteria and evidence over extra features. Keep commits meaningful if candidate wants Git; no remote push. Update HANDOVER after each increment. Do not fabricate time spent or test results.

## Spring Boot REST copy (2026-12-13)
Followed the 14 steps in the candidate's brief; actual outcomes in HANDOVER.md and AI_USAGE.md.
1–3. Discovery, baseline (61/61), design review: docs/MIGRATION_PLAN.md; decisions Q1–Q3 approved → D14–D16.
4. pom: Spring Boot 3.5.16 parent, web, validation, test starters; artifact `course-registration-springboot`. 61/61.
5–6. Entry point, validated properties and seed, `@Bean` wiring; `InMemoryRegistrationStore` (D14); `RegistrationService` delegates its locked steps to the store; `Main` removed. 61/61 unchanged tests.
7–8. Controller, DTOs, `OutcomeMapper`, `ApiExceptionHandler`.
9. MockMvc contract tests, store failure tests, startup tests.
10. HTTP concurrency tests; full suite 112/112 three times; lock-removal mutation.
11. Live run with `scripts/demo-curl.sh` → docs/DEMO_OUTPUT.txt.
12–14. Documentation, engineering review, submission readiness (candidate independent review still required).
