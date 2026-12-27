package com.roomscanner.cp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.roomscanner.cp.account.api.DevCustomerLookup;
import com.roomscanner.cp.shared.config.RedisConfig;
import com.roomscanner.cp.shared.security.SeedBrowser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * The {@code test-data} profile (#161) loads the seed (#30) for the joint test and the demo, and nothing else of the
 * {@code dev} profile: everyone signs in themselves, and payments go to the real Stripe.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test-data")
class TestDataProfileTest {

    @DynamicPropertySource
    static void redis(DynamicPropertyRegistry properties) {
        SeedBrowser.useTestRedis(properties);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void theTestDataIsLoaded(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account", Integer.class)).isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM booking_order", Integer.class)).isEqualTo(46);
    }

    /** What the reviews look like is in {@code ReviewSeedTest}; the full setup also has the reviews profile. */
    @Test
    void theTestReviewsAreSwitchedOn(@Value("${cp.review.seed:false}") boolean reviewSeed) {
        assertThat(reviewSeed).isTrue();
    }

    @Test
    void nobodyIsSignedInUntilTheySignIn(@Autowired @Qualifier(RedisConfig.AUTH) StringRedisTemplate authRedis,
            @Autowired ObjectMapper json) throws Exception {
        mvc.perform(get("/customers/me")).andExpect(status().isUnauthorized());

        SeedBrowser liv = SeedBrowser.signIn(mvc, authRedis, json, "liv.parker@example.com");
        mvc.perform(liv.get("/customers/me")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("liv.parker@example.com"));
    }

    @Test
    void theHelpersOfTheDevProfileStayOff(@Autowired ApplicationContext context) {
        assertThat(context.getBeansOfType(DevCustomerLookup.class)).isEmpty();
        assertThat(context.getBeanDefinitionNames()).contains("realGateway").doesNotContain("pretendGateway");
    }
}
