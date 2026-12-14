package org.example.registration.api;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.example.registration.RegistrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * A16: an unexpected exception from the service (for example a failed invariant check) becomes a
 * 500 in the standard error format, without internal details. That the store keeps the previous
 * state when an operation throws is shown in InMemoryRegistrationStoreTest (T27).
 */
@WebMvcTest(RegistrationController.class)
class ApiFailureHandlingTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrationService service;

    @Test
    void a16_unexpectedFailureReturns500WithoutInternals() throws Exception {
        given(service.enroll(anyString(), anyString()))
                .willThrow(new IllegalStateException("Enrolled 3 exceeds capacity 2"));

        mvc.perform(post("/api/offerings/CS101-F26/enrollments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"ana\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("Unexpected error; no change was made"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("exceeds capacity"))));
    }
}
