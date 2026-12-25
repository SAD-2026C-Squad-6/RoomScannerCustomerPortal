package com.roomscanner.cp.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.roomscanner.cp.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The search limit in the full app: the filter is really in front of the search endpoints. A limit of 1, in its own
 * app context, so no other test's calls count here.
 */
@SpringBootTest(properties = "cp.search.guest-limit-per-minute=1")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SearchLimitIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void theCallAfterTheLimitGets429WithRetryAfter() throws Exception {
        assertThat(call().getStatus()).isEqualTo(200);

        // The count starts again each clock minute. If the minute turns between two calls, the next one passes,
        // but it can turn only once in a few milliseconds, so the third call at the latest is refused.
        MockHttpServletResponse refused = call();
        if (refused.getStatus() == 200) {
            refused = call();
        }

        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(refused.getHeader("Retry-After"))).isBetween(1, 60);
        assertThat(refused.getContentAsString()).contains("\"code\":\"SEARCH_RATE_LIMITED\"");
    }

    private MockHttpServletResponse call() throws Exception {
        return mvc.perform(get("/cities")).andReturn().getResponse();
    }
}
