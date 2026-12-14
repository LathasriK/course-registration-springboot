package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * T16–T18, T26. Not required by the PDF (no starter with concurrent requests); added because the service
 * claims single-JVM thread safety (FR-11). Threads are released together by a latch and every wait
 * is bounded. Assertions are on counts and invariants, never on which thread wins.
 * Each scenario is repeated to raise the chance of exposing a race.
 */
class ConcurrencyTest {

    private static final String OFFERING = "CS101";
    private static final int ROUNDS = 200;
    private static final int THREADS = 16;

    private ExecutorService pool;

    @BeforeEach
    void startPool() {
        pool = Executors.newFixedThreadPool(THREADS);
    }

    @AfterEach
    void stopPool() throws InterruptedException {
        pool.shutdownNow();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS), "pool did not stop");
    }

    /** Submits all tasks, releases them at once, and returns results in submission order. */
    private <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> task : tasks) {
            futures.add(pool.submit(() -> {
                start.await();
                return task.call();
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(5, TimeUnit.SECONDS));
        }
        return results;
    }

    private static List<Learner> eligible(String prefix, int count) {
        return IntStream.range(0, count).mapToObj(i -> new Learner(prefix + i, true)).toList();
    }

    private static void assertInvariants(RegistrationSnapshot snapshot) {
        assertTrue(snapshot.enrolled().size() <= snapshot.capacity(), "over capacity: " + snapshot);
        assertEquals(snapshot.enrolled().size(), new HashSet<>(snapshot.enrolled()).size(), "duplicate seat");
        assertEquals(snapshot.waitlist().size(), new HashSet<>(snapshot.waitlist()).size(), "duplicate queue entry");
        Set<String> both = new HashSet<>(snapshot.enrolled());
        both.retainAll(snapshot.waitlist());
        assertTrue(both.isEmpty(), "enrolled and waitlisted: " + both);
    }

    @Test
    void t16_concurrentRequestsForLastSeatProduceExactlyOneEnrollment() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            List<Learner> learners = eligible("L", THREADS);
            RegistrationService service = new RegistrationService(new CourseOffering(OFFERING, 1), learners);

            List<Callable<EnrollmentStatus>> tasks = new ArrayList<>();
            for (Learner learner : learners) {
                tasks.add(() -> service.enroll(learner.id(), OFFERING));
            }
            List<EnrollmentStatus> results = runTogether(tasks);

            assertEquals(1, results.stream().filter(s -> s == EnrollmentStatus.ENROLLED).count(), "round " + round);
            assertEquals(THREADS - 1, results.stream().filter(s -> s == EnrollmentStatus.WAITLISTED).count());
            RegistrationSnapshot snapshot = service.snapshot();
            assertInvariants(snapshot);
            assertEquals(1, snapshot.enrolled().size());
            assertEquals(THREADS - 1, snapshot.waitlist().size());
        }
    }

    @Test
    void t17_concurrentDuplicateRequestsCreateOneRecord() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            // Full offering, so the duplicate race is on the waitlist path; seat path is covered too.
            for (int capacity : new int[] {1, 2}) {
                RegistrationService service = new RegistrationService(new CourseOffering(OFFERING, capacity),
                        List.of(new Learner("E", true), new Learner("A", true)));
                if (capacity == 1) {
                    service.enroll("E", OFFERING);
                }

                List<Callable<EnrollmentStatus>> tasks = new ArrayList<>();
                for (int i = 0; i < THREADS; i++) {
                    tasks.add(() -> service.enroll("A", OFFERING));
                }
                List<EnrollmentStatus> results = runTogether(tasks);

                EnrollmentStatus success = capacity == 1 ? EnrollmentStatus.WAITLISTED : EnrollmentStatus.ENROLLED;
                EnrollmentStatus duplicate = capacity == 1
                        ? EnrollmentStatus.ALREADY_WAITLISTED : EnrollmentStatus.ALREADY_ENROLLED;
                assertEquals(1, results.stream().filter(s -> s == success).count(), "round " + round);
                assertEquals(THREADS - 1, results.stream().filter(s -> s == duplicate).count());
                RegistrationSnapshot snapshot = service.snapshot();
                assertInvariants(snapshot);
                long recordsForA = snapshot.enrolled().stream().filter("A"::equals).count()
                        + snapshot.waitlist().stream().filter("A"::equals).count();
                assertEquals(1, recordsForA);
            }
        }
    }

    @Test
    void t18_concurrentDropsEnrollsAndReadsKeepInvariantsAndPromoteEachLearnerOnce() throws Exception {
        int capacity = 5;
        for (int round = 0; round < ROUNDS; round++) {
            List<Learner> learners = new ArrayList<>();
            learners.addAll(eligible("E", capacity));   // seated
            learners.addAll(eligible("Q", 10));         // queued, in order Q0..Q9
            learners.addAll(eligible("N", 5));          // newcomers racing the drops
            RegistrationService service = new RegistrationService(new CourseOffering(OFFERING, capacity), learners);
            learners.stream().filter(l -> !l.id().startsWith("N")).forEach(l -> service.enroll(l.id(), OFFERING));

            List<Callable<Object>> tasks = new ArrayList<>();
            for (int i = 0; i < capacity; i++) {
                String id = "E" + i;
                tasks.add(() -> service.drop(id, OFFERING));
                tasks.add(() -> service.drop(id, OFFERING)); // repeated drop races the first
            }
            for (int i = 0; i < 5; i++) {
                String id = "N" + i;
                tasks.add(() -> service.enroll(id, OFFERING));
            }
            for (int i = 0; i < 4; i++) {
                tasks.add(() -> {
                    RegistrationSnapshot snapshot = service.snapshot();
                    assertInvariants(snapshot);
                    return snapshot;
                });
            }
            List<Object> results = runTogether(tasks);

            List<String> promoted = new ArrayList<>();
            int successfulDrops = 0;
            for (Object result : results) {
                if (result instanceof DropResult drop) {
                    if (drop.status() == DropResult.Status.DROPPED) {
                        successfulDrops++;
                        promoted.addAll(drop.promoted());
                    } else {
                        assertEquals(DropResult.Status.NOT_ENROLLED, drop.status());
                        assertTrue(drop.promoted().isEmpty());
                    }
                } else if (result instanceof EnrollmentStatus status) {
                    // Queue always holds eligible learners, so seats are refilled at once and a
                    // newcomer can never find a free seat (D11).
                    assertEquals(EnrollmentStatus.WAITLISTED, status, "round " + round);
                }
            }

            assertEquals(capacity, successfulDrops, "each seated learner drops exactly once");
            // Results are gathered in submission order, not lock order, so compare as a set here;
            // the final enrolled list below shows the actual (FIFO) promotion order.
            assertEquals(capacity, promoted.size(), "each promotion reported once");
            assertEquals(Set.of("Q0", "Q1", "Q2", "Q3", "Q4"), new HashSet<>(promoted), "no duplicate promotion");
            RegistrationSnapshot end = service.snapshot();
            assertInvariants(end);
            assertEquals(List.of("Q0", "Q1", "Q2", "Q3", "Q4"), end.enrolled());
            assertEquals(List.of("Q5", "Q6", "Q7", "Q8", "Q9"), end.waitlist().subList(0, 5),
                    "earlier queue order kept ahead of newcomers");
            assertEquals(10, end.waitlist().size());
        }
    }

    @Test
    void t26_eligibilityUpdatesRacingDropsNeverDoublePromoteOrBreakQueueOrder() throws Exception {
        int capacity = 3;
        List<String> queue = List.of("Q0", "Q1", "Q2", "Q3", "Q4", "Q5");
        for (int round = 0; round < ROUNDS; round++) {
            List<Learner> learners = new ArrayList<>(eligible("E", capacity));
            learners.addAll(eligible("Q", queue.size()));
            RegistrationService service = new RegistrationService(new CourseOffering(OFFERING, capacity), learners);
            learners.forEach(l -> service.enroll(l.id(), OFFERING));

            List<Callable<List<String>>> tasks = new ArrayList<>();
            for (int i = 0; i < capacity; i++) {
                String id = "E" + i;
                tasks.add(() -> service.drop(id, OFFERING).promoted());
            }
            for (String id : queue) {
                // Each queued learner briefly loses and regains eligibility while drops run.
                tasks.add(() -> {
                    List<String> promoted = new ArrayList<>(service.updateEligibility(id, false).promoted());
                    promoted.addAll(service.updateEligibility(id, true).promoted());
                    return promoted;
                });
            }
            List<String> allPromoted = new ArrayList<>();
            runTogether(tasks).forEach(allPromoted::addAll);

            RegistrationSnapshot end = service.snapshot();
            assertInvariants(end);
            assertEquals(capacity, end.enrolled().size(), "round " + round);
            assertEquals(queue.size() - capacity, end.waitlist().size());
            assertEquals(capacity, allPromoted.size(), "each promotion reported exactly once");
            assertEquals(new HashSet<>(end.enrolled()), new HashSet<>(allPromoted));
            // Learners still waiting keep their original relative order.
            List<String> expectedOrder = queue.stream().filter(end.waitlist()::contains).toList();
            assertEquals(expectedOrder, end.waitlist());
        }
    }
}
