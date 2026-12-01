package com.kindlerss.config;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Payments are paused: application.yml hardcodes app.billing.enabled to false, so the
 * production BILLING_ENABLED=true must have no effect.
 */
@SpringBootTest(properties = "BILLING_ENABLED=true")
class BillingPausedIntegrationTest {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        postgres = EmbeddedPostgres.builder().start();
        registry.add("spring.datasource.url",
                () -> "jdbc:postgresql://localhost:" + postgres.getPort() + "/postgres");
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("app.mail-from", () -> "noreply@example.com");
        registry.add("app.remember-me-key", () -> "billing-paused-it-remember-key");
    }

    @Autowired AppProperties properties;

    @Test
    void billingStaysOffEvenWhenTheEnvironmentVariableSaysTrue() {
        assertFalse(properties.billing().enabled());
    }
}
