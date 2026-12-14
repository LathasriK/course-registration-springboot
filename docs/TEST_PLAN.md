# Test plan and traceability

JUnit 5 and Spring Boot Test. Business rules are tested on the real in-memory service without Spring (T-tests, unchanged from the plain Java build). HTTP contracts are tested with MockMvc against the real application context and seed data (A-tests); real concurrent HTTP with the JDK HttpClient against an embedded server on a random port (H-tests). Only A16 uses a mock (to force an unexpected exception). Each behavioural test asserts the returned result **and** the resulting state. API tests do not repeat every business rule: they cover each status code, the error format, and the AC scenarios end to end. Command: `mvn clean test`. Actual results are recorded in HANDOVER.md and AI_USAGE.md, not here.

| ID | Scenario | Expected | AC | Test (class.method) |
|---|---|---|---|---|
| T01 | Eligible learner, seats remain | ENROLLED, seat count drops | 1 | EnrollTest.t01_eligibleLearnerEnrollsWhileSeatsRemain |
| T02 | Full offering | WAITLISTED, in request order | 2 | EnrollTest.t02_eligibleLearnersJoinWaitlistInRequestOrderWhenFull |
| T03 | Repeat request from enrolled learner | ALREADY_ENROLLED, unchanged | 2 | EnrollTest.t03_repeatRequestFromEnrolledLearnerChangesNothing |
| T04 | Repeat request from waitlisted learner | ALREADY_WAITLISTED, position kept | 2 | EnrollTest.t04_repeatRequestFromWaitlistedLearnerKeepsOriginalPosition |
| T05 | Drop with empty waitlist | DROPPED, seat opens | 3 | DropAndPromotionTest.t05_dropWithEmptyWaitlistOpensSeat |
| T06 | Full, A/B/C queued, drop | A promoted, B/C stay in order | 3 | DropAndPromotionTest.t06_dropPromotesEarliestWaitingLearnerAndKeepsRestInOrder |
| T07 | Ineligible new learner, seats free and full | PREREQUISITE_NOT_MET, not waitlisted | 4 | EnrollTest.t07_* (2 tests) |
| T08 | A ineligible at front, drop | B promoted, A/C keep order | 3–4 | DropAndPromotionTest.t08_ineligibleFrontLearnerIsSkippedButKeepsPosition |
| T09 | All waiting ineligible, drop | Seat vacant, queue unchanged | 4 | DropAndPromotionTest.t09_allWaitingIneligibleLeavesSeatVacantAndQueueUnchanged |
| T10 | Skipped learner eligible again, next drop | Original priority restored | 3–4 | DropAndPromotionTest.t10_skippedLearnerRegainsOriginalPriorityAtNextDrop |
| T11 | Null/blank ids, unknown learner/offering (enroll and drop) | Clear status, unchanged | 5 | EnrollTest.t11_* and DropAndPromotionTest.t11_* (parameterized, 12 cases) |
| T12 | Drop by waitlisted / never-enrolled learner; repeated drop | NOT_ENROLLED, no promotion | 5 | DropAndPromotionTest.t12_* (2 tests) |
| T13 | Re-enroll after drop | New request at back of queue, no duplicate | D03 | DropAndPromotionTest.t13_droppedLearnerMayEnrollAgainWithoutOldPriority |
| T14 | Two vacancies left by all-ineligible queue | Filled in turn as learners regain eligibility; no promotion once full | D04, D11 | DropAndPromotionTest.t14_vacanciesLeftByIneligibleQueueAreFilledAsEligibilityReturns |
| T15 | Vacancy, waiting learner regains eligibility, newcomer requests | Waiting learner promoted first; newcomer waitlisted | D11 | DropAndPromotionTest.t15_waitingLearnerWhoRegainsEligibilityGetsVacantSeatBeforeNewcomer |
| T16 | 16 threads race for last seat (200 rounds) | Exactly 1 ENROLLED, 15 WAITLISTED | 6 (extension) | ConcurrencyTest.t16_* |
| T17 | 16 identical concurrent requests, seat path and queue path (200 rounds) | One record, rest duplicates | 6 (extension) | ConcurrencyTest.t17_* |
| T18 | Concurrent drops, repeated drops, newcomer enrolls and snapshot reads (200 rounds) | Invariants hold in every read; each learner promoted once; final enrolled in FIFO order | 6 (extension) | ConcurrencyTest.t18_* |
| T22 | Waitlisted learner becomes ineligible, asks again | ALREADY_WAITLISTED, position kept | 2, 4 | EnrollTest.t22_waitlistedLearnerWhoBecameIneligibleAndAsksAgainKeepsPosition |
| T23 | Rejected learner later meets prerequisite, asks again | ENROLLED (eligibility read live) | 1, D05 | EnrollTest.t23_rejectedLearnerWhoLaterMeetsPrerequisiteCanEnroll |
| T24 | Dropped learner asks again while a seat is free | ENROLLED | D03 | DropAndPromotionTest.t24_droppedLearnerMayEnrollAgainWhileSeatIsFree |
| T25 | Eligibility update to the value it already has | UPDATED, no promotion, state unchanged | 5 | DropAndPromotionTest.t25_eligibilityUpdateToSameValueChangesNothing |
| T26 | Eligibility toggles racing drops (200 rounds) | Seats full, each promotion reported once, waiting learners keep relative order | 6 (extension) | ConcurrencyTest.t26_eligibilityUpdatesRacingDropsNeverDoublePromoteOrBreakQueueOrder |
| T27 | Operation throws after editing its draft; invariant fails during publish | Published state unchanged, lock released, next operation works | 5 / quality | InMemoryRegistrationStoreTest.t27_* (2 tests) |
| T28 | Rejected request | State reference not replaced | 5 | InMemoryRegistrationStoreTest.t28_noChangeResultPublishesNothing |
| T29 | Application startup; invalid config (capacity 0, blank offering id, duplicate learner) | Context starts with seed data; bad config fails startup | Deliverable | ApplicationStartupTest (3 tests) |
| T19 | Invalid capacity / ids / duplicate learners at setup | Fail fast | Quality | DomainTest.*, RegistrationServiceSetupTest.* |
| T20 | Failure before publish | Original state unchanged; invalid state cannot be built | Quality | RegistrationStateTest.failedPublishLeavesOriginalIntact, draftChangesDoNotLeakIntoOriginalUntilPublished, rejects* |
| T21 | Snapshot immutability | Lists unmodifiable | Quality | RegistrationServiceSetupTest.snapshotListsAreUnmodifiable |

### HTTP contract (MockMvc, `api.RegistrationApiTest`, fresh context per test; seed CS101-F26, capacity 2)
| ID | Scenario | Expected | AC |
|---|---|---|---|
| A01 | Enroll with free seat | 201 ENROLLED; GET shows ana | 1 |
| A02 | Enroll when full | 202 WAITLISTED; waitlist positions 1, 2 in request order | 2 |
| A03 | Duplicate enroll (enrolled) | 409 ALREADY_ENROLLED; unchanged | 2 |
| A04 | Duplicate enroll (waitlisted) | 409 ALREADY_WAITLISTED; position kept | 2 |
| A05 | Ineligible learner, seats free and full | 422 PREREQUISITE_NOT_MET; not queued | 4 |
| A06 | Drop with queue | 200, promoted [cara]; dev stays | 3 |
| A07 | Ineligible front learner (via PUT eligibility) | Skipped, keeps position 1 with eligible=false; promoted ahead of later learners once eligible | 3–4 |
| A08 | Vacancy, waiting learner regains eligibility, newcomer | Waiting learner promoted by the PUT; newcomer 202 | D11 |
| A09 | Drop by waitlisted / never enrolled / repeated | 409 NOT_ENROLLED; no promotion | 5 |
| A10 | Re-enroll after drop | 201 | D03 |
| A11 | Unknown offering or learner on every endpoint (9 cases) | 404 OFFERING_NOT_FOUND / LEARNER_NOT_FOUND; unchanged | 5 |
| A12 | Blank, missing, null, too-long ids; whitespace path id; missing `eligible`; malformed JSON; empty body; unknown field; JSON array; wrong type (13 cases) | 400 VALIDATION_FAILED / MALFORMED_REQUEST; unchanged | 5 |
| A13 | Validation error detail | `errors[0].field` = learnerId | 5 |
| A14 | Wrong media type, method, path | 415, 405, 404 in the same error format | 5 |
| A15 | Former CLI demo walkthrough over HTTP | Every step's status and final state | 1–5 |
| A16 | Service throws unexpectedly (`@WebMvcTest`, mocked service) | 500 INTERNAL_ERROR, generic detail, no internals | 5 |

Every error assertion also checks the Problem Details shape (`type`, `title`, `status`, `detail`, `instance`, `code`, `errors`, content type `application/problem+json`, no `trace`).

### HTTP concurrency (`api.HttpConcurrencyTest`, profile `concurrency`: RACE-1, capacity 1, L0..L15; each test repeated 3 times, fresh context each)
| ID | Scenario | Expected |
|---|---|---|
| H01 | 16 concurrent POSTs for the last seat | Exactly one 201, fifteen 202; invariants hold |
| H02 | 16 identical POSTs, seat path then queue path | One 201 / one 202; the rest 409 ALREADY_ENROLLED / ALREADY_WAITLISTED; one record each |
| H03 | 4 drops of the same learner, 5 newcomer POSTs and 6 readers at once | One 200 (promoted [L1]), three 409; newcomers all 202 behind L2–L5; every read consistent |

Extra edge tests: enrolled learner losing eligibility keeps seat; lone ineligible waiter never promoted; eligibility update with invalid/unknown id.

Notes:
- T20 is covered at the state level. The service publishes only states that pass construction, so an exception inside an operation leaves the old state; there is no test seam to inject a failure mid-operation in the service itself (deliberately not added).
- Concurrency tests release threads with a latch, bound every wait (5 s), and assert counts and invariants, not thread order. A passing run does not prove absence of races; see the mutation checks in AI_USAGE.md (removing all locks failed T16–T18; removing only the eligibility-update lock failed T26).
- T27 now injects a failure inside a real store operation (the plain Java build could only show this at state level).
- H-tests use 3 repetitions each because every repetition starts a Spring context; the 200-round races stay in ConcurrencyTest. Mutation check: removing the store's `synchronized` failed all 4 ConcurrencyTest tests and 5–6 of the 9 H-test repetitions in each of 3 runs (AI_USAGE.md).
- AC7 is evidenced by AI_USAGE.md, not by a unit test.
