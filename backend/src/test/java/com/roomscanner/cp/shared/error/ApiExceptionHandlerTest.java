package com.roomscanner.cp.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Validation cases of the shared handler that the country example doesn't reach, using a test-only controller.
 */
@WebMvcTest(ApiExceptionHandlerTest.ProbeController.class)
@Import(ApiExceptionHandlerTest.ProbeController.class)
class ApiExceptionHandlerTest {

    @Autowired
    MockMvc mvc;

    @RestController
    static class ProbeController {

        @GetMapping("/test-probe/comments")
        String comments(@RequestParam(name = "commentsLimit") @Min(1) int limit) {
            return "ok";
        }

        @GetMapping("/test-probe/providers/{providerId}")
        String provider(@PathVariable("providerId") @NotBlank String id) {
            return "ok";
        }

        @GetMapping("/test-probe/broken-answer")
        @NotBlank
        String brokenAnswer() {
            return "";
        }
    }

    @Test
    void invalidParameterIsReportedByTheNameTheClientSent() throws Exception {
        mvc.perform(get("/test-probe/comments").param("commentsLimit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("commentsLimit"));
    }

    @Test
    void invalidPathVariableUsesItsDeclaredName() throws Exception {
        mvc.perform(get("/test-probe/providers/{providerId}", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("providerId"));
    }

    @Test
    void invalidReturnValueIsAServerErrorWithoutTheRule() throws Exception {
        mvc.perform(get("/test-probe/broken-answer"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.details").isEmpty());
    }
}
