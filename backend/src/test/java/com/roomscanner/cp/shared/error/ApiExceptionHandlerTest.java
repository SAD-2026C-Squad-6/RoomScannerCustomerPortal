package com.roomscanner.cp.shared.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.nio.file.FileSystemException;
import org.apache.tomcat.util.http.fileupload.FileUploadException;
import org.apache.tomcat.util.http.fileupload.MultipartStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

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

        @GetMapping("/test-probe/multipart/{problem}")
        String multipart(@PathVariable("problem") String problem) {
            throw switch (problem) {
                case "file" -> new MultipartException("parse", new FileUploadException("wrapper",
                        new FileSystemException("/private/storage", null, "disk full")));
                case "client" -> new MultipartException("parse", new org.apache.coyote.BadRequestException(
                        new java.io.IOException("incomplete request")));
                case "boundary" -> new MultipartException("parse", new FileUploadException("missing boundary"));
                case "truncated" -> new MultipartException("parse",
                        new MultipartStream.MalformedStreamException("unexpected end"));
                case "size" -> new MaxUploadSizeExceededException(1024);
                default -> new MultipartException("invalid form");
            };
        }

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
    void multipartStorageFailureDoesNotExposeServerDetails() throws Exception {
        mvc.perform(get("/test-probe/multipart/file"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().stringValues("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("PROFILE_DEPENDENCY_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("Upload temporarily unavailable."))
                .andExpect(jsonPath("$.details").isEmpty());
    }

    @Test
    void malformedFormAndSizeLimitKeepTheirContractErrors() throws Exception {
        for (String problem : new String[]{"boundary", "truncated", "form", "client"}) {
            mvc.perform(get("/test-probe/multipart/{problem}", problem))
                    .andExpect(status().isBadRequest())
                    .andExpect(header().doesNotExist("Retry-After"))
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(get("/test-probe/multipart/size"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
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
