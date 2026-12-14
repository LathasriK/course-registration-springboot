# Requirements Specification and Domain Design
Status: final; matches implemented behaviour of the Spring Boot REST copy (2026-12-13). Source: ASSESSMENT.pdf pp. 1–2, checked against ASSESSMENT.txt. No starter or rubric supplied (candidate-reported recruiter confirmation), so no rubric scores are claimed.

## Objective and scope
Implement enrollment, drop and FIFO waitlist promotion for exactly one course offering as a minimal Java service with in-memory storage. This copy exposes that service through a minimal Spring Boot REST API at the candidate's request (an extension beyond the PDF's minimal fallback; the business rules are unchanged and framework-free). Out of scope: frontend, catalog, payments, identity integration, multi-term registration, deployment, database, JPA, security/authentication, messaging, containers, multiple offerings, separate scenario implementations, configurable policy engine, learner or offering CRUD APIs.

## Functional requirements
| ID | Behaviour | Assessment criterion | Tests |
|---|---|---|---|
| FR-01 | Eligible known learner enrolls if a seat remains | AC1 | T01 |
| FR-02 | Eligible learner joins FIFO waitlist once when full | AC2 | T02 |
| FR-03 | Duplicate enrollment/waitlist requests leave state unchanged | AC2 | T03, T04, T17 |
| FR-04 | Successful drop removes the enrollment and triggers promotion | AC3 | T05, T06 |
| FR-05 | Promote earliest currently eligible waiting learner, preserving FIFO among eligible learners | AC3–4 | T06, T08, T10 |
| FR-06 | Reject ineligible new requests; skip and retain ineligible waiting entries | AC4 | T07, T08, T09 |
| FR-07 | Invalid ids, unknown learner/offering and repeated/non-enrolled drops return clear results without mutation | AC5 | T11, T12 |
| FR-08 | A dropped learner may request enrollment again, without keeping old queue priority | Assumption (D03) | T13 |
| FR-09 | No seat stays vacant while an eligible learner waits: promotion runs on successful drop and on eligibility update | Assumption (D04, D06, D11) | T14, T15 |
| FR-10 | Eligibility is read at enrollment and at promotion | Assumption (D05) | T08, T10 |
| FR-11 | Concurrent requests preserve capacity and uniqueness in one JVM | Quality goal; beyond AC6 (no starter) | T16–T18 |
| FR-12 | Focused automated tests and genuine AI usage/verification evidence | AC6–7 | all; AI_USAGE.md |
| FR-13 | REST API for enroll, drop, eligibility update, offering and waitlist reads, with documented status codes and one error format | Extension (D16, D17) | A01–A16 |
| FR-14 | Invalid and malformed HTTP requests rejected with 400 and no state change | AC5 | A12–A14 |
| FR-15 | Concurrent HTTP requests keep capacity, uniqueness and drop-and-promote atomicity; reads are consistent snapshots | Quality goal (FR-11 over HTTP) | H01–H03 |
| FR-16 | An unexpected failure leaves the previous state intact and returns 500 without internals | AC5 / quality | T27, A16 |
| FR-17 | Application starts with deterministic demo data; invalid configuration fails startup | Deliverable: runnable code | T29 |

## Prerequisite and waitlist assumptions (as required by the PDF)
- **Prerequisite rule:** each learner has a current `eligible` flag standing in for prerequisite completion. Only eligible learners are enrolled, waitlisted or promoted. An ineligible new request is rejected (PREREQUISITE_NOT_MET) and is not waitlisted.
- **Ineligible learner at the front of the queue:** skipped, not removed. They keep their original position and are promoted ahead of later learners once eligible and a seat is free.
- **Eligibility changes while waiting:** a waiting learner who becomes eligible while a seat is vacant is promoted immediately (D11). An enrolled learner who becomes ineligible keeps the seat.
- **"A learner may enroll only once":** interpreted as one active enrollment at a time. A dropped learner may request again and joins as a new request.
- **Capacity:** fixed positive capacity per offering, set at construction.
- **Identity:** learner ids are unique, known at setup (from `application.yml`), compared exactly. Over HTTP an id must be non-blank and at most 64 characters (D19).

## State transitions
NONE → ENROLLED (eligible, seat free); NONE → WAITLISTED (eligible, full); WAITLISTED → ENROLLED (promotion on drop or eligibility regain); ENROLLED → NONE (drop). Invalid or duplicate requests make no transition. An ineligible waitlisted learner stays WAITLISTED in place.

## Invariants
Enrolled count ≤ capacity; no duplicate ids in enrolled or waitlist; no learner in both; every id is a known learner; no vacant seat while an eligible learner waits; rejected requests leave state unchanged; readers never observe partial updates.

## Deliverables
Runnable code and focused tests (`src/`), design specification (TECHNICAL_DESIGN.md), AI prompt and use record (AI_USAGE.md), setup and run instructions (README.md), limitations (LIMITATIONS.md). Candidate independently reviews and verifies before submission.
