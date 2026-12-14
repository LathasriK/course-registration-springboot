package org.example.registration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.example.registration.api.RegistrationController;
import org.example.registration.config.RegistrationConfiguration;
import org.example.registration.config.RegistrationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.annotation.DirtiesContext;

/** T29: the application starts with the configured offering and seed learners; bad config fails fast. */
@SpringBootTest
@DirtiesContext   // the first test changes state; do not leak it into a cached context
class ApplicationStartupTest {

    @Autowired
    private RegistrationService service;

    @Autowired
    private RegistrationController controller;

    @Test
    void contextStartsWithSeededOfferingAndEmptyState() {
        assertThat(controller).isNotNull();
        RegistrationSnapshot snapshot = service.snapshot();
        assertThat(snapshot.offeringId()).isEqualTo("CS101-F26");
        assertThat(snapshot.capacity()).isEqualTo(2);
        assertThat(snapshot.enrolled()).isEmpty();
        assertThat(snapshot.waitlist()).isEmpty();
        assertThat(service.enroll("eli", "CS101-F26")).isEqualTo(EnrollmentStatus.PREREQUISITE_NOT_MET);
        assertThat(service.enroll("ana", "CS101-F26")).isEqualTo(EnrollmentStatus.ENROLLED);
    }

    /** Not a @Configuration, so @SpringBootTest above still uses the real application class. */
    @EnableConfigurationProperties(RegistrationProperties.class)
    static class ConfigOnly {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(ConfigOnly.class, RegistrationConfiguration.class);

    @Test
    void validConfigurationBuildsTheService() {
        runner.withPropertyValues("registration.offering.id=X1", "registration.offering.capacity=1",
                        "registration.learners[0].id=a", "registration.learners[0].eligible=true")
                .run(context -> assertThat(context.getBean(RegistrationService.class).snapshot().capacity()).isEqualTo(1));
    }

    @Test
    void invalidConfigurationFailsStartup() {
        for (List<String> props : List.of(
                List.of("registration.offering.id=X1", "registration.offering.capacity=0",
                        "registration.learners[0].id=a"),
                List.of("registration.offering.id= ", "registration.offering.capacity=1",
                        "registration.learners[0].id=a"),
                List.of("registration.offering.id=X1", "registration.offering.capacity=1",
                        "registration.learners[0].id=a", "registration.learners[1].id=a"))) {
            runner.withPropertyValues(props.toArray(String[]::new))
                    .run(context -> assertThat(context).as(props.toString()).hasFailed());
        }
    }
}
