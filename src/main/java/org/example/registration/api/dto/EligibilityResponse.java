package org.example.registration.api.dto;

import java.util.List;

/** {@code promoted}: learners moved into a vacant seat because of this update (D11). */
public record EligibilityResponse(String offeringId, String learnerId, boolean eligible, String outcome,
                                  List<String> promoted) {
}
