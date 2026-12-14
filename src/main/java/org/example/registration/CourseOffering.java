package org.example.registration;

/**
 * The single course offering managed by the service. Capacity is fixed at construction (D09).
 */
public record CourseOffering(String id, int capacity) {

    public CourseOffering {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Offering id must not be blank");
        }
        if (capacity <= 0) {
            throw new IllegalArgumentException("Capacity must be positive, was " + capacity);
        }
    }
}
