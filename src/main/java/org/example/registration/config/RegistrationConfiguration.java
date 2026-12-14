package org.example.registration.config;

import java.util.List;
import org.example.registration.CourseOffering;
import org.example.registration.InMemoryRegistrationStore;
import org.example.registration.Learner;
import org.example.registration.RegistrationService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the framework-free domain classes as beans (constructor injection only). One store, and so
 * one lock, per application context; the store starts empty with the configured learners.
 */
@Configuration(proxyBeanMethods = false)
public class RegistrationConfiguration {

    @Bean
    InMemoryRegistrationStore registrationStore(RegistrationProperties properties) {
        CourseOffering offering = new CourseOffering(properties.offering().id(), properties.offering().capacity());
        List<Learner> learners = properties.learners().stream()
                .map(seed -> new Learner(seed.id(), seed.eligible()))
                .toList();
        return new InMemoryRegistrationStore(offering, learners);
    }

    @Bean
    RegistrationService registrationService(InMemoryRegistrationStore store) {
        return new RegistrationService(store);
    }
}
