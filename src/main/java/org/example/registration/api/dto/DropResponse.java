package org.example.registration.api.dto;

import java.util.List;

/** {@code promoted}: learners moved from the waitlist into seats by this drop, in promotion order. */
public record DropResponse(String offeringId, String learnerId, String outcome, List<String> promoted) {
}
