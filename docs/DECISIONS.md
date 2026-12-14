# Decision record
Confirmed by candidate in planning conversation unless marked proposed. D11–D13 approved by the candidate in Claude Code on 2026-12-13 ("go with your recommendations"). D14–D19 belong to the Spring Boot REST copy: the candidate asked for the Spring Boot extension, and approved the three proposals Q1–Q3 in docs/MIGRATION_PLAN.md on 2026-12-13 ("go with your recommendations.."); D17–D19 are the agent's detailed choices within that approved plan, open to candidate review.

| ID | Decision | Rationale/status |
|---|---|---|
| D01 | Minimal plain Java 17/Maven/JUnit 5 service, in-memory | No starter; avoid infrastructure |
| D02 | Skip ineligible waiting learners but retain original position | Preserve FIFO among eligible; candidate confirmed |
| D03 | Allow re-enrollment after drop | One active enrollment interpretation; candidate confirmed |
| D04 | Fill all vacancies on successful drop | Candidate changed earlier one-promotion choice to all. Implemented by `fillVacancies`; with D11 each event promotes at most one learner in practice |
| D05 | Dynamic eligibility | Candidate confirmed; no stale snapshots |
| D06 | Promotion trigger is successful drop | Candidate confirmed; no capacity-change trigger |
| D07 | Unique learner ID | Candidate confirmed |
| D08 | Shared synchronization boundary | Single JVM consistency; planning recommendation |
| D09 | Positive fixed capacity supplied at construction | PDF has no numeric capacity; no capacity-change feature |
| D10 | Neutral package `org.example.registration`; insertion-ordered collection for the waitlist | Implemented as an insertion-ordered set of learner ids (no sequence number); queue order = order accepted under the lock |
| D11 | Vacancy fairness: when a waiting learner regains eligibility while a seat is vacant, run the same FIFO promotion immediately | Resolves open refinement 1. Maintains the invariant "no vacant seat while an eligible learner waits", so a newcomer can never take a seat ahead of an eligible waiting learner and AC1 still holds. Extends D06: triggers are successful drop and eligibility update. Rejected: (A) drop-only with documented gap; (B) promote-before-admit inside enroll |
| D12 | Atomicity: staged copy of immutable state, validated and published by a single reference swap under the shared lock | Resolves open refinement 2. Any exception before publication leaves the previous state intact. O(n) copy per write accepted for one bounded offering. No claim of durability or recovery from JVM failure |
| D13 | No repository interface or separate WaitlistService; one lock-owning RegistrationService plus immutable RegistrationState | Simplification of D10 / design; single implementation and single JVM make the extra abstraction unnecessary |

## Spring Boot REST copy

| ID | Decision | Rationale/status |
|---|---|---|
| D14 | Repository layer = `InMemoryRegistrationStore`, which owns both the lock and the state reference and runs each operation as one `update(function)` under the lock. Supersedes the "no repository" part of D13 (still no interface, still no separate WaitlistService). | Candidate asked for a repository layer (Q2). Keeping lock and state in one object means they can never be split across beans; rules in `RegistrationService` unchanged, only the `synchronized` blocks moved. Rejected: keeping D13 unchanged |
| D15 | Spring Boot 3.5.16 | Q1. Brief asked for a "supported 3.x"; none is in open-source support any more (3.5 OSS ended 2026-06-30, 3.5.16 the final OSS patch). Chosen to honour the 3.x stack; lack of patches recorded in LIMITATIONS. Rejected: 4.1.x (supported, but not 3.x) |
| D16 | Add `PUT /api/offerings/{id}/learners/{learnerId}/eligibility` | Q3. Without it the HTTP workflow cannot show skip-and-retain (D02) or promotion on regain (D11). Not a general learner CRUD API |
| D17 | HTTP mapping: ENROLLED 201, WAITLISTED 202, duplicates and NOT_ENROLLED 409, PREREQUISITE_NOT_MET 422, unknown ids 404, invalid/malformed 400; all errors as RFC 9457 Problem Details with `code` and `errors` | Duplicates are reported, not silently accepted, so a client sees its retry was a no-op; state is unchanged either way. Proposed in MIGRATION_PLAN and approved with it |
| D18 | Offering and learners seeded from `application.yml`; state resets on restart; CLI `Main` removed; demo becomes `scripts/demo-curl.sh` and test A15 | One entry point; deterministic demo with no extra infrastructure; no reset or seed API (avoids unrelated CRUD) |
| D19 | HTTP-layer input rules: ids non-blank, at most 64 chars; unknown JSON fields and wrongly typed values rejected; enroll response has no queue position (read it from GET waitlist) | Keeps bad input out of the service. Position omitted because computing it would need a second read outside the enroll operation, which could be stale |

## Resolved refinements (history)
1. Vacancy fairness — originally open: after a drop leaves vacant seats because all waiting learners were ineligible, a waiting learner may later become eligible; with drop-only promotion a newcomer could take the vacancy first. Resolved by D11.
2. Atomicity — originally open: staged copy versus direct mutation. Resolved by D12.
