package org.example.registration;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable registration state for one offering (D12).
 *
 * <p>Writers never modify a published state. They take a {@link Draft} copy, change it, and call
 * {@link Draft#publish()}, which builds a new state and checks every invariant. If anything throws
 * before the service swaps its reference, the previously published state is untouched.
 *
 * <p>Invariants checked on construction:
 * <ul>
 *   <li>enrolled count &lt;= capacity</li>
 *   <li>no learner is both enrolled and waitlisted (sets also prevent duplicates within each)</li>
 *   <li>every enrolled or waitlisted id is a known learner</li>
 *   <li>no vacant seat while an eligible learner is waiting (D11)</li>
 * </ul>
 */
final class RegistrationState {

    private final CourseOffering offering;
    private final Map<String, Learner> learners;
    /** Enrollment order. */
    private final Set<String> enrolled;
    /** FIFO order: iteration order is queue order (insertion-ordered set, D10). */
    private final Set<String> waitlist;

    RegistrationState(CourseOffering offering, Map<String, Learner> learners,
                      Set<String> enrolled, Set<String> waitlist) {
        this.offering = offering;
        this.learners = Collections.unmodifiableMap(new LinkedHashMap<>(learners));
        this.enrolled = Collections.unmodifiableSet(new LinkedHashSet<>(enrolled));
        this.waitlist = Collections.unmodifiableSet(new LinkedHashSet<>(waitlist));
        checkInvariants();
    }

    private void checkInvariants() {
        if (enrolled.size() > offering.capacity()) {
            throw new IllegalStateException("Enrolled " + enrolled.size() + " exceeds capacity " + offering.capacity());
        }
        for (String id : enrolled) {
            if (!learners.containsKey(id)) {
                throw new IllegalStateException("Unknown enrolled learner " + id);
            }
            if (waitlist.contains(id)) {
                throw new IllegalStateException("Learner " + id + " is both enrolled and waitlisted");
            }
        }
        boolean vacancy = enrolled.size() < offering.capacity();
        for (String id : waitlist) {
            Learner learner = learners.get(id);
            if (learner == null) {
                throw new IllegalStateException("Unknown waitlisted learner " + id);
            }
            if (vacancy && learner.eligible()) {
                throw new IllegalStateException("Seat vacant while eligible learner " + id + " waits");
            }
        }
    }

    CourseOffering offering() {
        return offering;
    }

    Learner learner(String id) {
        return learners.get(id);
    }

    boolean isEnrolled(String id) {
        return enrolled.contains(id);
    }

    boolean isWaitlisted(String id) {
        return waitlist.contains(id);
    }

    boolean hasVacancy() {
        return enrolled.size() < offering.capacity();
    }

    RegistrationSnapshot snapshot() {
        Set<String> ineligibleWaiting = new LinkedHashSet<>();
        for (String id : waitlist) {
            if (!learners.get(id).eligible()) {
                ineligibleWaiting.add(id);
            }
        }
        return new RegistrationSnapshot(offering.id(), offering.capacity(), List.copyOf(enrolled), List.copyOf(waitlist),
                ineligibleWaiting);
    }

    Draft draft() {
        return new Draft();
    }

    /** Mutable working copy. Never shared outside one locked operation. */
    final class Draft {
        private final Map<String, Learner> draftLearners = new LinkedHashMap<>(learners);
        private final Set<String> draftEnrolled = new LinkedHashSet<>(enrolled);
        private final Set<String> draftWaitlist = new LinkedHashSet<>(waitlist);

        Learner learner(String id) {
            return draftLearners.get(id);
        }

        void putLearner(Learner learner) {
            draftLearners.put(learner.id(), learner);
        }

        boolean hasVacancy() {
            return draftEnrolled.size() < offering.capacity();
        }

        void addEnrollment(String id) {
            draftEnrolled.add(id);
        }

        void removeEnrollment(String id) {
            draftEnrolled.remove(id);
        }

        void appendToWaitlist(String id) {
            draftWaitlist.add(id);
        }

        void removeFromWaitlist(String id) {
            draftWaitlist.remove(id);
        }

        /** Waiting learner ids, front of the queue first. Returns a copy safe to iterate while editing. */
        List<String> waitlistInOrder() {
            return List.copyOf(draftWaitlist);
        }

        RegistrationState publish() {
            return new RegistrationState(offering, draftLearners, draftEnrolled, draftWaitlist);
        }
    }
}
