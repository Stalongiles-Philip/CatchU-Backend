package com.catchu.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessTokensTest {

    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private static AuthProperties properties(String issuer, String privateKey, boolean ephemeral) {
        return new AuthProperties(Map.of(), Duration.ofMinutes(15), Duration.ofDays(30),
                new AuthProperties.Jwt(issuer, privateKey, ephemeral));
    }

    private static final AccessTokens TOKENS = new AccessTokens(properties("catchu", "", true));

    @Test
    void anIssuedTokenNamesItsUser() {
        assertThat(TOKENS.verify(TOKENS.issue(USER))).contains(USER);
    }

    @Test
    void anExpiredTokenIsRejected() {
        // Issued 16 minutes ago, so it expired a minute ago, past the 60 seconds of allowed clock skew.
        var past = Clock.fixed(Instant.now().minus(Duration.ofMinutes(17)), ZoneOffset.UTC);
        String expired = new AccessTokens(properties("catchu", "", true), past).issue(USER);
        assertThat(new AccessTokens(properties("catchu", "", true)).verify(expired)).isEmpty();
        assertThat(TOKENS.verify(expired)).isEmpty();
    }

    @Test
    void aTokenSignedWithAnotherKeyIsRejected() {
        String foreign = new AccessTokens(properties("catchu", "", true)).issue(USER);
        assertThat(TOKENS.verify(foreign)).isEmpty();
    }

    @Test
    void aTokenFromAnotherIssuerIsRejected() throws Exception {
        String key = newKey();
        String other = new AccessTokens(properties("someone-else", key, false)).issue(USER);
        assertThat(new AccessTokens(properties("catchu", key, false)).verify(other)).isEmpty();
    }

    @Test
    void garbageIsRejected() {
        assertThat(TOKENS.verify("dev-asha")).isEmpty();
        assertThat(TOKENS.verify("a.b.c")).isEmpty();
        assertThat(TOKENS.verify("")).isEmpty();
    }

    @Test
    void aConfiguredKeyWorksAcrossRestarts() throws Exception {
        String key = newKey();
        String token = new AccessTokens(properties("catchu", key, false)).issue(USER);
        String pem = "-----BEGIN PRIVATE KEY-----\n" + key + "\n-----END PRIVATE KEY-----\n";
        assertThat(new AccessTokens(properties("catchu", pem, false)).verify(token)).contains(USER);
    }

    @Test
    void productionRefusesToStartWithoutAKey() {
        assertThatThrownBy(() -> new AccessTokens(properties("catchu", "", false)))
                .hasMessageContaining("CATCHU_JWT_PRIVATE_KEY")
                .hasMessageContaining("signInSetup");
    }

    @Test
    void aBrokenKeyIsReportedWithoutRevealingIt() {
        assertThatThrownBy(() -> new AccessTokens(properties("catchu", "bm90LWEta2V5", false)))
                .hasMessageContaining("not a valid RSA private key")
                .message()
                .doesNotContain("bm90LWEta2V5");
    }

    private static String newKey() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
    }
}
