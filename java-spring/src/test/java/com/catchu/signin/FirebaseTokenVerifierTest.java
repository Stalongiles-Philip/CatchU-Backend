package com.catchu.signin;

import static com.catchu.testing.ProviderStub.FIREBASE_PROJECT_ID;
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
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FirebaseTokenVerifierTest {

    private static final ProviderStub FIREBASE = new ProviderStub();

    private static FirebaseTokenVerifier verifier(String projectId) {
        return new FirebaseTokenVerifier(new SignInProperties(Duration.ofSeconds(2), null, null,
                new SignInProperties.Firebase(projectId, FIREBASE.firebaseJwksUri())));
    }

    private final FirebaseTokenVerifier verifier = verifier(FIREBASE_PROJECT_ID);

    @AfterEach
    void firebaseBackUp() {
        FIREBASE.setFirebaseDown(false);
    }

    @Test
    void readsTheIdentityFromAValidToken() {
        ProviderIdentity identity = verifier.verify(FIREBASE.firebasePhoneToken("uid-1", "+919876543210"));

        // The number itself is not kept: Firebase's user id is enough to find the account again.
        assertThat(identity).isEqualTo(new ProviderIdentity(IdentityProvider.PHONE, "uid-1", null, false, null, null));
    }

    @Test
    void rejectsATokenForAnotherProject() {
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210",
                claims -> claims.audience("someone-elses-project"));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsATokenFromAnotherIssuer() {
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210",
                claims -> claims.issuer("https://securetoken.google.com/someone-elses-project"));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAnExpiredToken() {
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210", claims -> claims
                .issueTime(Date.from(twoHoursAgo))
                .claim("auth_time", twoHoursAgo.getEpochSecond())
                .expirationTime(Date.from(twoHoursAgo.plus(Duration.ofHours(1)))));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsASignInTimeInTheFuture() {
        long inAnHour = Instant.now().plus(Duration.ofHours(1)).getEpochSecond();
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210",
                claims -> claims.claim("auth_time", inAnHour));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsATokenWithoutASignInTime() {
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210", claims -> claims.claim("auth_time", null));
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAForgedToken() throws Exception {
        var notFirebase = new RSAKeyGenerator(2048).keyID(FIREBASE.firebaseKey.getKeyID()).generate();
        String token = ProviderStub.signFirebaseToken(notFirebase, "uid-1", "+919876543210", claims -> {});
        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAFirebaseSignInThatIsNotByPhone() {
        String anonymous = FIREBASE.firebasePhoneToken("uid-1", "+919876543210",
                claims -> claims.claim("firebase", Map.of("sign_in_provider", "anonymous")));
        String withoutNumber = FIREBASE.firebasePhoneToken("uid-1", "+919876543210",
                claims -> claims.claim("phone_number", null));

        assertThatThrownBy(() -> verifier.verify(anonymous)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verify(withoutNumber)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> verifier.verify("not-a-jwt")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void firebaseBeingUnreachableIsNotTheUsersFault() {
        FIREBASE.setFirebaseDown(true);
        FirebaseTokenVerifier fresh = verifier(FIREBASE_PROJECT_ID); // nothing cached yet
        String token = FIREBASE.firebasePhoneToken("uid-1", "+919876543210");

        assertThatThrownBy(() -> fresh.verify(token))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("PROVIDER_UNAVAILABLE");
    }

    @Test
    void withoutAProjectIdPhoneSignInIsOff() {
        assertThatThrownBy(() -> verifier(" ").verify("anything"))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("SIGN_IN_NOT_CONFIGURED");
    }
}
