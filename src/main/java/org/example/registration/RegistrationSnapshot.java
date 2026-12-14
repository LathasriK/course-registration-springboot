package org.example.registration;

import java.util.List;
import java.util.Set;

/**
 * Immutable, consistent read of the offering at one instant. {@code enrolled} is in enrollment
 * order; {@code waitlist} is in FIFO order (front of the queue first). {@code ineligibleWaitlisted}
 * holds the waiting learners who currently do not meet the prerequisite and would be skipped,
 * while keeping their position, by the next promotion.
 */
public record RegistrationSnapshot(String offeringId, int capacity, List<String> enrolled, List<String> waitlist,
                                   Set<String> ineligibleWaitlisted) {

    public RegistrationSnapshot {
        enrolled = List.copyOf(enrolled);
        waitlist = List.copyOf(waitlist);
        ineligibleWaitlisted = Set.copyOf(ineligibleWaitlisted);
    }

    public int availableSeats() {
        return capacity - enrolled.size();
    }

    /** 1-based queue position, or 0 if the learner is not waiting. */
    public int waitlistPosition(String learnerId) {
        return waitlist.indexOf(learnerId) + 1;
    }
}
