package org.example.registration.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import org.example.registration.DropResult;
import org.example.registration.EligibilityUpdateResult;
import org.example.registration.EnrollmentStatus;
import org.example.registration.RegistrationService;
import org.example.registration.RegistrationSnapshot;
import org.example.registration.api.dto.DropResponse;
import org.example.registration.api.dto.EligibilityRequest;
import org.example.registration.api.dto.EligibilityResponse;
import org.example.registration.api.dto.EnrollmentRequest;
import org.example.registration.api.dto.EnrollmentResponse;
import org.example.registration.api.dto.OfferingResponse;
import org.example.registration.api.dto.WaitlistResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP adapter over {@link RegistrationService}. Each request makes exactly one service call, which
 * is one atomic operation; this class only validates input shape, maps outcomes to HTTP and
 * builds DTOs from immutable results. It holds no state and no business rule.
 */
@RestController
@RequestMapping(path = "/api/offerings/{offeringId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class RegistrationController {

    private final RegistrationService service;

    public RegistrationController(RegistrationService service) {
        this.service = service;
    }

    @PostMapping(path = "/enrollments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EnrollmentResponse> enroll(@PathVariable @NotBlank @Size(max = 64) String offeringId,
                                                     @Valid @RequestBody EnrollmentRequest request) {
        EnrollmentStatus outcome = service.enroll(request.learnerId(), offeringId);
        HttpStatus status = OutcomeMapper.status(outcome);
        rejectIfError(status, outcome.name(), request.learnerId(), offeringId);
        return ResponseEntity.status(status)
                .body(new EnrollmentResponse(offeringId, request.learnerId(), outcome.name()));
    }

    @DeleteMapping("/enrollments/{learnerId}")
    public DropResponse drop(@PathVariable @NotBlank @Size(max = 64) String offeringId,
                             @PathVariable @NotBlank @Size(max = 64) String learnerId) {
        DropResult result = service.drop(learnerId, offeringId);
        rejectIfError(OutcomeMapper.status(result.status()), result.status().name(), learnerId, offeringId);
        return new DropResponse(offeringId, learnerId, result.status().name(), result.promoted());
    }

    @PutMapping(path = "/learners/{learnerId}/eligibility", consumes = MediaType.APPLICATION_JSON_VALUE)
    public EligibilityResponse updateEligibility(@PathVariable @NotBlank @Size(max = 64) String offeringId,
                                                 @PathVariable @NotBlank @Size(max = 64) String learnerId,
                                                 @Valid @RequestBody EligibilityRequest request) {
        EligibilityUpdateResult result = service.updateEligibility(learnerId, offeringId, request.eligible());
        rejectIfError(OutcomeMapper.status(result.status()), result.status().name(), learnerId, offeringId);
        return new EligibilityResponse(offeringId, learnerId, request.eligible(), result.status().name(),
                result.promoted());
    }

    @GetMapping
    public OfferingResponse offering(@PathVariable @NotBlank @Size(max = 64) String offeringId) {
        RegistrationSnapshot s = snapshotOrReject(offeringId);
        return new OfferingResponse(s.offeringId(), s.capacity(), s.enrolled().size(), s.availableSeats(),
                s.enrolled(), s.waitlist().size());
    }

    @GetMapping("/waitlist")
    public WaitlistResponse waitlist(@PathVariable @NotBlank @Size(max = 64) String offeringId) {
        RegistrationSnapshot s = snapshotOrReject(offeringId);
        List<WaitlistResponse.Entry> entries = new ArrayList<>();
        for (String learnerId : s.waitlist()) {
            entries.add(new WaitlistResponse.Entry(entries.size() + 1, learnerId,
                    !s.ineligibleWaitlisted().contains(learnerId)));
        }
        return new WaitlistResponse(s.offeringId(), entries);
    }

    private RegistrationSnapshot snapshotOrReject(String offeringId) {
        return service.snapshot(offeringId).orElseThrow(() -> new RegistrationRejectedException(
                "OFFERING_NOT_FOUND", HttpStatus.NOT_FOUND, OutcomeMapper.detail("OFFERING_NOT_FOUND", null, offeringId)));
    }

    private static void rejectIfError(HttpStatus status, String outcome, String learnerId, String offeringId) {
        if (status.isError()) {
            throw new RegistrationRejectedException(outcome, status,
                    OutcomeMapper.detail(outcome, learnerId, offeringId));
        }
    }
}
