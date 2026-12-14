package org.example.registration;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Repository layer and in-memory data store for the single offering (D14).
 *
 * <p>Holds the one reference to the current immutable {@link RegistrationState} together with the
 * lock that guards it, so the two can never be separated. Every write runs a whole check-and-act
 * step inside the lock: the operation reads the current state, builds a draft, and returns either
 * "no change" or a validated new state, which is then published by a single reference assignment.
 * If the operation throws, nothing is assigned and the previous state stays published (D12).
 *
 * <p>Atomicity does not come from Spring: the bean is a singleton, but Spring adds no locking, and
 * {@code @Transactional} has no effect on plain Java objects. The monitor below is the boundary.
 */
public final class InMemoryRegistrationStore {

    /** Result of one write: {@code next} is the state to publish, or null for "no change". */
    record Change<T>(RegistrationState next, T result) {

        static <T> Change<T> none(T result) {
            return new Change<>(null, result);
        }

        static <T> Change<T> publish(RegistrationState next, T result) {
            return new Change<>(Objects.requireNonNull(next, "next"), result);
        }
    }

    private final Object lock = new Object();
    /** Guarded by {@link #lock}. */
    private RegistrationState state;

    /** Fails fast on null arguments or duplicate learner ids. */
    public InMemoryRegistrationStore(CourseOffering offering, Collection<Learner> learners) {
        Objects.requireNonNull(offering, "offering");
        Objects.requireNonNull(learners, "learners");
        Map<String, Learner> byId = new LinkedHashMap<>();
        for (Learner learner : learners) {
            Objects.requireNonNull(learner, "learner");
            if (byId.putIfAbsent(learner.id(), learner) != null) {
                throw new IllegalArgumentException("Duplicate learner id " + learner.id());
            }
        }
        this.state = new RegistrationState(offering, byId, Set.of(), Set.of());
    }

    /** Runs a read against one consistent state. */
    <T> T read(Function<RegistrationState, T> reader) {
        synchronized (lock) {
            return reader.apply(state);
        }
    }

    /** Runs one atomic check-and-act. Publishes {@code next} only if the operation returns normally. */
    <T> T update(Function<RegistrationState, Change<T>> operation) {
        synchronized (lock) {
            Change<T> change = operation.apply(state);
            if (change.next() != null) {
                state = change.next();
            }
            return change.result();
        }
    }
}
