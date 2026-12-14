package org.example.registration.api;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * HTTP contract tests (A01–A16) through the real application context and seed data
 * (CS101-F26, capacity 2; ana, ben, cara, dev eligible; eli not). Business rules are tested in
 * the core test classes; these check status codes, bodies, and that state after each call is
 * what the contract says. A fresh context per test gives each test a fresh in-memory state.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class RegistrationApiTest {

    private static final String BASE = "/api/offerings/CS101-F26";

    @Autowired
    private MockMvc mvc;

    private ResultActions enroll(String learnerId) throws Exception {
        return mvc.perform(post(BASE + "/enrollments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"learnerId\":\"" + learnerId + "\"}"));
    }

    private ResultActions drop(String learnerId) throws Exception {
        return mvc.perform(delete(BASE + "/enrollments/" + learnerId));
    }

    private ResultActions eligibility(String learnerId, boolean eligible) throws Exception {
        return mvc.perform(put(BASE + "/learners/" + learnerId + "/eligibility")
                .contentType(MediaType.APPLICATION_JSON).content("{\"eligible\":" + eligible + "}"));
    }

    private void expectState(String[] enrolled, String[] waitlist) throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled", equalTo(List.of(enrolled))))
                .andExpect(jsonPath("$.enrolledCount").value(enrolled.length))
                .andExpect(jsonPath("$.availableSeats").value(2 - enrolled.length))
                .andExpect(jsonPath("$.waitlistSize").value(waitlist.length));
        mvc.perform(get(BASE + "/waitlist")).andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[*].learnerId", equalTo(List.of(waitlist))));
    }

    private static String[] ids(String... ids) {
        return ids;
    }

    private static void expectProblem(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.title").isString())
                .andExpect(jsonPath("$.detail").isString())
                .andExpect(jsonPath("$.instance").isString())
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void a01_enrollWithFreeSeatReturns201() throws Exception {
        enroll("ana").andExpect(status().isCreated())
                .andExpect(jsonPath("$.offeringId").value("CS101-F26"))
                .andExpect(jsonPath("$.learnerId").value("ana"))
                .andExpect(jsonPath("$.outcome").value("ENROLLED"));
        expectState(ids("ana"), ids());
    }

    @Test
    void a02_enrollWhenFullReturns202AndQueuesInOrder() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara").andExpect(status().isAccepted()).andExpect(jsonPath("$.outcome").value("WAITLISTED"));
        enroll("dev").andExpect(status().isAccepted());
        expectState(ids("ana", "ben"), ids("cara", "dev"));
        mvc.perform(get(BASE + "/waitlist"))
                .andExpect(jsonPath("$.offeringId").value("CS101-F26"))
                .andExpect(jsonPath("$.entries[0].position").value(1))
                .andExpect(jsonPath("$.entries[0].learnerId").value("cara"))
                .andExpect(jsonPath("$.entries[0].eligible").value(true))
                .andExpect(jsonPath("$.entries[1].position").value(2));
    }

    @Test
    void a03_duplicateEnrollmentReturns409AndChangesNothing() throws Exception {
        enroll("ana");
        expectProblem(enroll("ana"), 409, "ALREADY_ENROLLED");
        expectState(ids("ana"), ids());
    }

    @Test
    void a04_duplicateWaitlistRequestReturns409AndKeepsPosition() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara");
        enroll("dev");
        expectProblem(enroll("cara"), 409, "ALREADY_WAITLISTED");
        expectState(ids("ana", "ben"), ids("cara", "dev"));
    }

    @Test
    void a05_ineligibleLearnerReturns422AndIsNotQueued() throws Exception {
        expectProblem(enroll("eli"), 422, "PREREQUISITE_NOT_MET");
        enroll("ana");
        enroll("ben");
        expectProblem(enroll("eli"), 422, "PREREQUISITE_NOT_MET");
        expectState(ids("ana", "ben"), ids());
    }

    @Test
    void a06_dropPromotesEarliestWaitingLearner() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara");
        enroll("dev");
        drop("ana").andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("DROPPED"))
                .andExpect(jsonPath("$.learnerId").value("ana"))
                .andExpect(jsonPath("$.promoted", contains("cara")));
        expectState(ids("ben", "cara"), ids("dev"));
    }

    @Test
    void a07_ineligibleFrontLearnerIsSkippedButKeepsPosition() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara");
        enroll("dev");
        eligibility("cara", false).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("UPDATED"))
                .andExpect(jsonPath("$.eligible").value(false))
                .andExpect(jsonPath("$.promoted", empty()));
        mvc.perform(get(BASE + "/waitlist")).andExpect(jsonPath("$.entries[0].eligible").value(false));

        drop("ana").andExpect(jsonPath("$.promoted", contains("dev")));
        expectState(ids("ben", "dev"), ids("cara"));
        mvc.perform(get(BASE + "/waitlist"))
                .andExpect(jsonPath("$.entries[0].position").value(1))
                .andExpect(jsonPath("$.entries[0].eligible").value(false));

        eligibility("cara", true).andExpect(jsonPath("$.promoted", empty()));   // no free seat
        drop("ben").andExpect(jsonPath("$.promoted", contains("cara")));
        expectState(ids("dev", "cara"), ids());
    }

    @Test
    void a08_waitingLearnerWhoRegainsEligibilityTakesVacantSeat() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara");
        eligibility("cara", false);
        drop("ana").andExpect(jsonPath("$.promoted", empty()));
        expectState(ids("ben"), ids("cara"));
        eligibility("cara", true).andExpect(jsonPath("$.promoted", contains("cara")));
        enroll("dev").andExpect(status().isAccepted());   // newcomer cannot jump the queue
        expectState(ids("ben", "cara"), ids("dev"));
    }

    @Test
    void a09_repeatedAndInvalidDropsReturn409WithoutPromotion() throws Exception {
        enroll("ana");
        enroll("ben");
        enroll("cara");
        expectProblem(drop("cara"), 409, "NOT_ENROLLED");   // waitlisted, not enrolled
        expectProblem(drop("dev"), 409, "NOT_ENROLLED");    // never enrolled
        drop("ana").andExpect(status().isOk()).andExpect(jsonPath("$.promoted", contains("cara")));
        expectProblem(drop("ana"), 409, "NOT_ENROLLED");    // repeated drop
        expectState(ids("ben", "cara"), ids());
    }

    @Test
    void a10_droppedLearnerMayEnrollAgain() throws Exception {
        enroll("ana");
        drop("ana");
        enroll("ana").andExpect(status().isCreated());
        expectState(ids("ana"), ids());
    }

    static Stream<Arguments> unknownIds() {
        String body = "{\"learnerId\":\"ana\"}";
        return Stream.of(
                Arguments.of("POST", "/api/offerings/NOPE/enrollments", body, 404, "OFFERING_NOT_FOUND"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":\"zoe\"}", 404, "LEARNER_NOT_FOUND"),
                Arguments.of("POST", "/api/offerings/cs101-f26/enrollments", body, 404, "OFFERING_NOT_FOUND"),
                Arguments.of("DELETE", "/api/offerings/NOPE/enrollments/ana", null, 404, "OFFERING_NOT_FOUND"),
                Arguments.of("DELETE", BASE + "/enrollments/zoe", null, 404, "LEARNER_NOT_FOUND"),
                Arguments.of("GET", "/api/offerings/NOPE", null, 404, "OFFERING_NOT_FOUND"),
                Arguments.of("GET", "/api/offerings/NOPE/waitlist", null, 404, "OFFERING_NOT_FOUND"),
                Arguments.of("PUT", "/api/offerings/NOPE/learners/ana/eligibility", "{\"eligible\":true}", 404,
                        "OFFERING_NOT_FOUND"),
                Arguments.of("PUT", BASE + "/learners/zoe/eligibility", "{\"eligible\":true}", 404,
                        "LEARNER_NOT_FOUND"));
    }

    static Stream<Arguments> invalidRequests() {
        String tooLong = "x".repeat(65);
        return Stream.of(
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":\"\"}", 400, "VALIDATION_FAILED"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":\"   \"}", 400, "VALIDATION_FAILED"),
                Arguments.of("POST", BASE + "/enrollments", "{}", 400, "VALIDATION_FAILED"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":null}", 400, "VALIDATION_FAILED"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":\"" + tooLong + "\"}", 400,
                        "VALIDATION_FAILED"),
                Arguments.of("DELETE", BASE + "/enrollments/%20", null, 400, "VALIDATION_FAILED"),
                Arguments.of("DELETE", BASE + "/enrollments/" + tooLong, null, 400, "VALIDATION_FAILED"),
                Arguments.of("PUT", BASE + "/learners/ana/eligibility", "{}", 400, "VALIDATION_FAILED"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":", 400, "MALFORMED_REQUEST"),
                Arguments.of("POST", BASE + "/enrollments", "", 400, "MALFORMED_REQUEST"),
                Arguments.of("POST", BASE + "/enrollments", "{\"learnerId\":\"ana\",\"x\":1}", 400,
                        "MALFORMED_REQUEST"),
                Arguments.of("POST", BASE + "/enrollments", "[\"ana\"]", 400, "MALFORMED_REQUEST"),
                Arguments.of("PUT", BASE + "/learners/ana/eligibility", "{\"eligible\":\"yes\"}", 400,
                        "MALFORMED_REQUEST"));
    }

    private ResultActions perform(String method, String path, String json) throws Exception {
        URI uri = URI.create(path);   // path is already encoded (e.g. %20); do not encode it twice
        var builder = switch (method) {
            case "POST" -> post(uri);
            case "PUT" -> put(uri);
            case "DELETE" -> delete(uri);
            default -> get(uri);
        };
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(builder);
    }

    @ParameterizedTest(name = "{0} {1} {2} -> {3} {4}")
    @MethodSource("unknownIds")
    void a11_unknownOfferingOrLearnerReturns404AndChangesNothing(String method, String path, String json,
                                                                 int status, String code) throws Exception {
        enroll("ana");
        expectProblem(perform(method, path, json), status, code);
        expectState(ids("ana"), ids());
    }

    @ParameterizedTest(name = "{0} {1} {2} -> {3} {4}")
    @MethodSource("invalidRequests")
    void a12_invalidOrMalformedRequestReturns400AndChangesNothing(String method, String path, String json,
                                                                  int status, String code) throws Exception {
        enroll("ana");
        expectProblem(perform(method, path, json), status, code);
        expectState(ids("ana"), ids());
    }

    @Test
    void a13_validationErrorsNameTheField() throws Exception {
        mvc.perform(post(BASE + "/enrollments").contentType(MediaType.APPLICATION_JSON).content("{\"learnerId\":\"\"}"))
                .andExpect(jsonPath("$.errors", hasSize(1)))
                .andExpect(jsonPath("$.errors[0].field").value("learnerId"))
                .andExpect(jsonPath("$.errors[0].message").isString());
    }

    @Test
    void a14_wrongMediaTypeMethodAndPathAreRejectedInTheSameFormat() throws Exception {
        expectProblem(mvc.perform(post(BASE + "/enrollments").contentType(MediaType.TEXT_PLAIN).content("ana")),
                415, "UNSUPPORTED_MEDIA_TYPE");
        expectProblem(mvc.perform(patch(BASE + "/enrollments/ana")), 405, "METHOD_NOT_ALLOWED");
        expectProblem(mvc.perform(get("/api/unknown")), 404, "NOT_FOUND");
        expectState(ids(), ids());
    }

    /** A15: the former command-line demo, step by step, over HTTP. */
    @Test
    void a15_demoWalkthrough() throws Exception {
        enroll("ana").andExpect(status().isCreated());
        enroll("ben").andExpect(status().isCreated());
        enroll("cara").andExpect(status().isAccepted());
        enroll("dev").andExpect(status().isAccepted());
        expectProblem(enroll("cara"), 409, "ALREADY_WAITLISTED");
        expectProblem(enroll("eli"), 422, "PREREQUISITE_NOT_MET");
        eligibility("cara", false).andExpect(status().isOk());
        drop("ana").andExpect(jsonPath("$.promoted", contains("dev")));
        expectProblem(drop("ana"), 409, "NOT_ENROLLED");
        expectProblem(drop("cara"), 409, "NOT_ENROLLED");
        eligibility("cara", true).andExpect(jsonPath("$.promoted", empty()));
        drop("ben").andExpect(jsonPath("$.promoted", contains("cara")));
        enroll("ana").andExpect(status().isAccepted());
        eligibility("eli", true).andExpect(status().isOk());
        enroll("eli").andExpect(status().isAccepted());
        expectState(ids("dev", "cara"), ids("ana", "eli"));
    }
}
