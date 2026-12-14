package org.example.registration;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.example.registration.InMemoryRegistrationStore.Change;

/**
 * Enrollment, drop and FIFO waitlist promotion for one course offering (business service layer).
 *
 * <p>Concurrency (D08, D12, D14): every operation is passed as one function to
 * {@link InMemoryRegistrationStore#update}, which runs it under the store's lock: read the current
 * state, build a draft, publish a validated new state. The rules below are unchanged from the plain
 * Java build; only the {@code synchronized} blocks moved into the store. This class has no Spring
 * or HTTP dependencies.
 */
public final class RegistrationService {

    private final InMemoryRegistrationStore store;

    public RegistrationService(InMemoryRegistrationStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    /** Convenience for tests and plain Java use: a service over a new store. */
    public RegistrationService(CourseOffering offering, Collection<Learner> learners) {
        this(new InMemoryRegistrationStore(offering, learners));
    }

    /**
     * Requests a seat. An eligible learner is enrolled if a seat is free, otherwise appended to the
     * waitlist. Because of the D11 invariant, a free seat never coexists with an eligible waiting
     * learner, so admitting a newcomer to a free seat never jumps the queue.
     */
    public EnrollmentStatus enroll(String learnerId, String offeringId) {
        return store.update(state -> {
            EnrollmentStatus rejection = validateEnroll(state, learnerId, offeringId);
            if (rejection != null) {
                return Change.none(rejection);
            }
            RegistrationState.Draft draft = state.draft();
            EnrollmentStatus outcome;
            if (draft.hasVacancy()) {
                draft.addEnrollment(learnerId);
                outcome = EnrollmentStatus.ENROLLED;
            } else {
                draft.appendToWaitlist(learnerId);
                outcome = EnrollmentStatus.WAITLISTED;
            }
            return Change.publish(draft.publish(), outcome);
        });
    }

    /** Returns the rejection status, or null if the request may proceed. Runs under the store lock. */
    private static EnrollmentStatus validateEnroll(RegistrationState state, String learnerId, String offeringId) {
        if (isBlank(learnerId) || isBlank(offeringId)) {
            return EnrollmentStatus.INVALID_REQUEST;
        }
        if (!state.offering().id().equals(offeringId)) {
            return EnrollmentStatus.OFFERING_NOT_FOUND;
        }
        Learner learner = state.learner(learnerId);
        if (learner == null) {
            return EnrollmentStatus.LEARNER_NOT_FOUND;
        }
        if (state.isEnrolled(learnerId)) {
            return EnrollmentStatus.ALREADY_ENROLLED;
        }
        if (state.isWaitlisted(learnerId)) {
            return EnrollmentStatus.ALREADY_WAITLISTED;
        }
        if (!learner.eligible()) {
            return EnrollmentStatus.PREREQUISITE_NOT_MET;
        }
        return null;
    }

    /**
     * Releases the learner's seat and, in the same atomic step, fills vacant seats from the
     * waitlist in FIFO order, skipping (and keeping) learners who are currently ineligible.
     * A rejected drop changes nothing and promotes no one.
     */
    public DropResult drop(String learnerId, String offeringId) {
        return store.update(state -> {
            if (isBlank(learnerId) || isBlank(offeringId)) {
                return Change.none(DropResult.rejected(DropResult.Status.INVALID_REQUEST));
            }
            if (!state.offering().id().equals(offeringId)) {
                return Change.none(DropResult.rejected(DropResult.Status.OFFERING_NOT_FOUND));
            }
            if (state.learner(learnerId) == null) {
                return Change.none(DropResult.rejected(DropResult.Status.LEARNER_NOT_FOUND));
            }
            if (!state.isEnrolled(learnerId)) {
                return Change.none(DropResult.rejected(DropResult.Status.NOT_ENROLLED));
            }
            RegistrationState.Draft draft = state.draft();
            draft.removeEnrollment(learnerId);
            List<String> promoted = fillVacancies(draft);
            return Change.publish(draft.publish(), new DropResult(DropResult.Status.DROPPED, promoted));
        });
    }

    /**
     * Sets a learner's prerequisite flag (stands in for prerequisite completion changing). If this
     * makes a waiting learner eligible while a seat is vacant, they are promoted at once (D11).
     * An enrolled learner who becomes ineligible keeps their seat.
     */
    public EligibilityUpdateResult updateEligibility(String learnerId, boolean eligible) {
        return store.update(state -> applyEligibility(state, learnerId, eligible));
    }

    /** As {@link #updateEligibility(String, boolean)}, but first checks the offering id (REST path). */
    public EligibilityUpdateResult updateEligibility(String learnerId, String offeringId, boolean eligible) {
        return store.update(state -> {
            if (isBlank(learnerId) || isBlank(offeringId)) {
                return Change.none(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.INVALID_REQUEST));
            }
            if (!state.offering().id().equals(offeringId)) {
                return Change.none(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.OFFERING_NOT_FOUND));
            }
            return applyEligibility(state, learnerId, eligible);
        });
    }

    private static Change<EligibilityUpdateResult> applyEligibility(RegistrationState state, String learnerId,
                                                                    boolean eligible) {
        if (isBlank(learnerId)) {
            return Change.none(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.INVALID_REQUEST));
        }
        Learner learner = state.learner(learnerId);
        if (learner == null) {
            return Change.none(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.LEARNER_NOT_FOUND));
        }
        RegistrationState.Draft draft = state.draft();
        draft.putLearner(learner.withEligibility(eligible));
        List<String> promoted = fillVacancies(draft);
        return Change.publish(draft.publish(),
                new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, promoted));
    }

    /**
     * The single promotion rule: one pass over the waitlist, front to back, while seats remain.
     * Eligible learners move into seats; ineligible learners are skipped and keep their position.
     * Terminates after at most one pass, even if every waiting learner is ineligible.
     */
    private static List<String> fillVacancies(RegistrationState.Draft draft) {
        List<String> promoted = new ArrayList<>();
        for (String waitingId : draft.waitlistInOrder()) {
            if (!draft.hasVacancy()) {
                break;
            }
            if (draft.learner(waitingId).eligible()) {
                draft.removeFromWaitlist(waitingId);
                draft.addEnrollment(waitingId);
                promoted.add(waitingId);
            }
        }
        return promoted;
    }

    /** A consistent, immutable view of enrolled learners and the waitlist. */
    public RegistrationSnapshot snapshot() {
        return store.read(RegistrationState::snapshot);
    }

    /** The snapshot if {@code offeringId} names the managed offering, otherwise empty. */
    public Optional<RegistrationSnapshot> snapshot(String offeringId) {
        RegistrationSnapshot snapshot = snapshot();
        return snapshot.offeringId().equals(offeringId) ? Optional.of(snapshot) : Optional.empty();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
