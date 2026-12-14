package org.example.registration.api.dto;

import java.util.List;

/**
 * Entries in FIFO order. {@code position} is 1-based (1 = front). A learner with
 * {@code eligible=false} is skipped by promotion but keeps this position (D02).
 */
public record WaitlistResponse(String offeringId, List<Entry> entries) {

    public record Entry(int position, String learnerId, boolean eligible) {
    }
}
