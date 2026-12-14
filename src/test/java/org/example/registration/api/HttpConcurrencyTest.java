package org.example.registration.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * H01–H03: real concurrent HTTP requests against the running server (embedded Tomcat, its own
 * worker threads). Profile "concurrency": offering RACE-1, capacity 1, learners L0..L15.
 * Threads are released together by a latch; every wait is bounded; assertions are on counts and
 * invariants, never on which request wins. Each repetition starts a fresh context. The core
 * ConcurrencyTest runs the same races 200 times without HTTP; these show the HTTP path keeps the
 * same synchronization boundary.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("concurrency")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class HttpConcurrencyTest {

    private static final int THREADS = 16;
    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private ExecutorService pool;

    record Reply(int status, JsonNode body) {
    }

    @BeforeEach
    void startPool() {
        pool = Executors.newFixedThreadPool(THREADS * 2);
    }

    @AfterEach
    void stopPool() throws InterruptedException {
        pool.shutdownNow();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }

    private Reply send(String method, String path, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/offerings/RACE-1" + path))
                .timeout(Duration.ofSeconds(5));
        if (json != null) {
            request.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(json));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), JSON.readTree(response.body()));
    }

    private Reply enroll(String learnerId) throws Exception {
        return send("POST", "/enrollments", "{\"learnerId\":\"" + learnerId + "\"}");
    }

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
            results.add(future.get(10, TimeUnit.SECONDS));
        }
        return results;
    }

    private static long count(List<Reply> replies, int status) {
        return replies.stream().filter(r -> r.status() == status).count();
    }

    private static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(node -> out.add(node.isObject() ? node.get("learnerId").asText() : node.asText()));
        return out;
    }

    /** Reads offering and waitlist and checks every invariant visible over HTTP. */
    private void assertConsistent() throws Exception {
        Reply offering = send("GET", "", null);
        Reply waitlist = send("GET", "/waitlist", null);
        assertThat(offering.status()).isEqualTo(200);
        List<String> enrolled = texts(offering.body().get("enrolled"));
        List<String> waiting = texts(waitlist.body().get("entries"));
        assertThat(enrolled.size()).isLessThanOrEqualTo(1);
        assertThat(offering.body().get("enrolledCount").asInt()).isEqualTo(enrolled.size());
        assertThat(new HashSet<>(enrolled)).hasSameSizeAs(enrolled);
        assertThat(new HashSet<>(waiting)).hasSameSizeAs(waiting);
        assertThat(enrolled).doesNotContainAnyElementsOf(waiting);
    }

    @RepeatedTest(3)
    void h01_concurrentRequestsForTheLastSeatEnrollExactlyOne() throws Exception {
        List<Callable<Reply>> tasks = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            String id = "L" + i;
            tasks.add(() -> enroll(id));
        }
        List<Reply> replies = runTogether(tasks);

        assertThat(count(replies, 201)).isEqualTo(1);
        assertThat(count(replies, 202)).isEqualTo(THREADS - 1);
        Reply offering = send("GET", "", null);
        assertThat(offering.body().get("enrolledCount").asInt()).isEqualTo(1);
        assertThat(offering.body().get("waitlistSize").asInt()).isEqualTo(THREADS - 1);
        assertConsistent();
    }

    @RepeatedTest(3)
    void h02_concurrentDuplicateRequestsCreateOneRecord() throws Exception {
        List<Callable<Reply>> seat = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            seat.add(() -> enroll("L0"));
        }
        List<Reply> seatReplies = runTogether(seat);
        assertThat(count(seatReplies, 201)).isEqualTo(1);
        assertThat(seatReplies).filteredOn(r -> r.status() == 409)
                .hasSize(THREADS - 1)
                .allMatch(r -> r.body().get("code").asText().equals("ALREADY_ENROLLED"));

        List<Callable<Reply>> queue = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            queue.add(() -> enroll("L1"));
        }
        List<Reply> queueReplies = runTogether(queue);
        assertThat(count(queueReplies, 202)).isEqualTo(1);
        assertThat(queueReplies).filteredOn(r -> r.status() == 409)
                .hasSize(THREADS - 1)
                .allMatch(r -> r.body().get("code").asText().equals("ALREADY_WAITLISTED"));

        assertThat(texts(send("GET", "", null).body().get("enrolled"))).containsExactly("L0");
        assertThat(texts(send("GET", "/waitlist", null).body().get("entries"))).containsExactly("L1");
    }

    @RepeatedTest(3)
    void h03_concurrentDropsEnrollmentsAndReadsStayAtomic() throws Exception {
        enroll("L0");
        for (int i = 1; i <= 5; i++) {
            enroll("L" + i);
        }
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            tasks.add(() -> send("DELETE", "/enrollments/L0", null));           // one wins, rest repeat drops
        }
        for (int i = 6; i <= 10; i++) {
            String id = "L" + i;
            tasks.add(() -> enroll(id));                                        // newcomers
        }
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> {                                                   // readers during the race
                assertConsistent();
                return null;
            });
        }
        List<Object> results = runTogether(tasks);

        List<Reply> drops = results.subList(0, 4).stream().map(Reply.class::cast).toList();
        assertThat(count(drops, 200)).isEqualTo(1);
        assertThat(drops).filteredOn(r -> r.status() == 409).hasSize(3)
                .allMatch(r -> r.body().get("code").asText().equals("NOT_ENROLLED"));
        Reply winner = drops.stream().filter(r -> r.status() == 200).findFirst().orElseThrow();
        assertThat(texts(winner.body().get("promoted"))).containsExactly("L1");   // front of queue, same step

        List<Reply> newcomers = results.subList(4, 9).stream().map(Reply.class::cast).toList();
        assertThat(count(newcomers, 202)).isEqualTo(5);                           // never jump the queue

        assertThat(texts(send("GET", "", null).body().get("enrolled"))).containsExactly("L1");
        List<String> waiting = texts(send("GET", "/waitlist", null).body().get("entries"));
        assertThat(waiting.subList(0, 4)).containsExactly("L2", "L3", "L4", "L5");
        assertThat(Set.copyOf(waiting.subList(4, 9))).containsExactlyInAnyOrder("L6", "L7", "L8", "L9", "L10");
        assertConsistent();
    }
}
