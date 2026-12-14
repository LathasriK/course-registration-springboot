# Limitations and follow-up risks

Within the scoped feature, as implemented in the Spring Boot REST copy on 2026-12-13:

1. **In-memory only.** All state is lost when the application stops; every start begins from the seed data. No persistence, audit trail or recovery.
2. **Single instance.** The lock is a Java monitor inside one JVM. Two application instances behind a load balancer would each have their own state and could together exceed capacity. A real deployment would need database transactions or row locks around the same check-and-act.
3. **Spring Boot 3.5.16 is out of open-source support** (3.5 OSS ended 2026-06-30, per lifecycle sources). It was chosen to meet the brief's 3.x requirement (D15). It gets no further free security patches; any real use should move to a supported 4.x line.
4. **No authentication or authorization.** Any caller can enroll, drop or change eligibility for any learner. Deliberately out of scope.
5. **The eligibility endpoint stands in for a prerequisite system.** It lets anyone set the flag; a real system would read prerequisite completion from a trusted source.
6. **Serialized writes and O(n) copying.** Every write takes one lock and copies the state. Fine for one offering; it would limit throughput for large waitlists or many offerings.
7. **Fixed learners and capacity.** Learners come from configuration; there is no API to register learners, change capacity or reset state (no unrelated CRUD).
8. **No waitlist withdrawal.** A waitlisted learner cannot leave the queue; DELETE returns 409 NOT_ENROLLED for them. An ineligible learner may therefore wait indefinitely.
9. **Enrolled learners are never removed for losing eligibility.** A deliberate assumption; a real policy might differ.
10. **Re-enrollment interpretation.** "May enroll only once" is read as one active enrollment at a time (D03).
11. **IDs are exact strings.** Case- and whitespace-sensitive; over HTTP limited to 1–64 non-blank characters. No normalisation.
12. **Duplicates return 409, not an idempotent 200.** A client that retries after a timeout sees 409 even though its first request succeeded; it must read the code (`ALREADY_ENROLLED` / `ALREADY_WAITLISTED`) to know it holds the seat or place.
13. **Enroll response has no queue position.** Read it from GET waitlist; positions shift as learners ahead are promoted.
14. **Concurrency tests are probabilistic.** They passed repeatedly and failed when the lock was removed, but cannot prove the absence of all races. The HTTP races run only 3 repetitions each (each needs a fresh Spring context); the 200-round races are at service level.
15. **Verification so far is by the agent.** Candidate independent review is recorded separately in AI_USAGE.md and HANDOVER.md.
