package org.example.registration.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The single offering and its known learners, read from {@code application.yml} at startup.
 * Validated before the context starts; the domain constructors also fail fast (duplicate ids).
 */
@Validated
@ConfigurationProperties(prefix = "registration")
public record RegistrationProperties(@NotNull @Valid Offering offering, @NotEmpty List<@Valid @NotNull LearnerSeed> learners) {

    public record Offering(@NotBlank String id, @Positive int capacity) {
    }

    public record LearnerSeed(@NotBlank String id, boolean eligible) {
    }
}
