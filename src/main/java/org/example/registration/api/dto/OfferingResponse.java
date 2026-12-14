package org.example.registration.api.dto;

import java.util.List;

/** {@code enrolled} is in enrollment order. */
public record OfferingResponse(String offeringId, int capacity, int enrolledCount, int availableSeats,
                               List<String> enrolled, int waitlistSize) {
}
