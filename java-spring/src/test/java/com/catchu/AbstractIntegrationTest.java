package com.catchu;

import com.catchu.testing.ProviderStub;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Starts the whole application against a throwaway Postgres in Docker, shared by all tests.
 * Google and Facebook are {@link ProviderStub}, also shared.
 *
 * <p>Public so that a test in a module's own package, such as {@code com.catchu.auth}, can extend it and
 * call that module's package-private services directly.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static final ProviderStub PROVIDERS = ProviderStub.shared();

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void signInProviders(DynamicPropertyRegistry registry) {
        registry.add("catchu.sign-in.google.jwks-uri", () -> PROVIDERS.googleJwksUri().toString());
        registry.add("catchu.sign-in.facebook.graph-url", () -> PROVIDERS.facebookGraphUrl().toString());
        registry.add("catchu.sign-in.firebase.jwks-uri", () -> PROVIDERS.firebaseJwksUri().toString());
    }
}
