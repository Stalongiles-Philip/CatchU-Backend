package com.catchu.signin;

import static com.catchu.testing.ProviderStub.GOOGLE_CLIENT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catchu.shared.ServiceUnavailableException;
import com.catchu.shared.UnauthorizedException;
import com.catchu.testing.ProviderStub;
import com.catchu.user.IdentityProvider;
import com.catchu.user.ProviderIdentity;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GoogleTokenVerifierTest {

    private static final ProviderStub GOOGLE = new ProviderStub();

    private static GoogleTokenVerifier verifier(List<String> clientIds, List<String> androidClientIds) {
        return new GoogleTokenVerifier(new SignInProperties(Duration.ofSeconds(2),
                new SignInProperties.Google(clientIds, androidClientIds, GOOGLE.googleJwksUri()), null, null));
    }

    private final GoogleTokenVerifier verifier = verifier(List.of(GOOGLE_CLIENT_ID), List.of());

    @AfterEach
    void googleBackUp() {
        GOOGLE.setGoogleDown(false);
    }

    @Test
    void readsTheIdentityFromAValidToken() {
        ProviderIdentity identity = verifier.verify(GOOGLE.googleIdToken("g-1", "priya@gmail.com", true, "Priya"));

        assertThat(identity).isEqualTo(new ProviderIdentity(IdentityProvider.GOOGLE, "g-1", "priya@gmail.com",
                true, "Priya", "https://lh3.googleusercontent.com/a/g-1"));
    }

    @Test
    void anUnverifiedEmailStaysUnverified() {
        assertThat(verifier.verify(GOOGLE.googleIdToken("g-2", "x@example.com", false, "X")).emailVerified())
                .isFalse();
    }

    @Test
    void rejectsATokenForAnotherApp() {
        String token = GOOGLE.googleIdToken("g-1", "a@gmail.com", true, "A",
                claims -> claims.audience("someone-elses-app.apps.googleusercontent.com"));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAnExpiredToken() {
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        String token = GOOGLE.googleIdToken("g-1", "a@gmail.com", true, "A", claims -> claims
                .issueTime(Date.from(twoHoursAgo))
                .expirationTime(Date.from(twoHoursAgo.plus(Duration.ofHours(1)))));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsATokenFromAnotherIssuer() {
        String token = GOOGLE.googleIdToken("g-1", "a@gmail.com", true, "A",
                claims -> claims.issuer("https://evil.example.com"));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAForgedToken() throws Exception {
        var notGoogle = new RSAKeyGenerator(2048).keyID(GOOGLE.googleKey.getKeyID()).generate();
        String token = ProviderStub.signGoogleToken(notGoogle, "g-1", "a@gmail.com", true, "A", claims -> {});
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> verifier.verify("not-a-jwt")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void checksTheRequestingAndroidAppWhenConfigured() {
        String token = GOOGLE.googleIdToken("g-1", "a@gmail.com", true, "A");

        assertThat(verifier(List.of(GOOGLE_CLIENT_ID), List.of("test-android-client.apps.googleusercontent.com"))
                .verify(token).subject()).isEqualTo("g-1");
        assertThatThrownBy(() -> verifier(List.of(GOOGLE_CLIENT_ID), List.of("other-android-client"))
                .verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void googleBeingUnreachableIsNotTheUsersFault() {
        GOOGLE.setGoogleDown(true);
        GoogleTokenVerifier fresh = verifier(List.of(GOOGLE_CLIENT_ID), List.of()); // nothing cached yet
        String token = GOOGLE.googleIdToken("g-1", "a@gmail.com", true, "A");

        assertThatThrownBy(() -> fresh.verify(token))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("PROVIDER_UNAVAILABLE");
    }

    @Test
    void withoutAClientIdGoogleSignInIsOff() {
        assertThatThrownBy(() -> verifier(List.of(), List.of()).verify("anything"))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("SIGN_IN_NOT_CONFIGURED");
    }
}
