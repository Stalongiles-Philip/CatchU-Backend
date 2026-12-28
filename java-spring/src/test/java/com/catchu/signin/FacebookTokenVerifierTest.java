package com.catchu.signin;

import static com.catchu.testing.ProviderStub.FACEBOOK_APP_ID;
import static com.catchu.testing.ProviderStub.FACEBOOK_APP_SECRET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catchu.shared.ServiceUnavailableException;
import com.catchu.shared.UnauthorizedException;
import com.catchu.testing.ProviderStub;
import com.catchu.testing.ProviderStub.FacebookUser;
import com.catchu.user.IdentityProvider;
import com.catchu.user.ProviderIdentity;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class FacebookTokenVerifierTest {

    private static final ProviderStub FACEBOOK = new ProviderStub();

    private static FacebookTokenVerifier verifier(String appId, String appSecret) {
        return new FacebookTokenVerifier(new SignInProperties(Duration.ofSeconds(2), null,
                new SignInProperties.Facebook(appId, appSecret, FACEBOOK.facebookGraphUrl(), null), null),
                RestClient.builder());
    }

    private final FacebookTokenVerifier verifier = verifier(FACEBOOK_APP_ID, FACEBOOK_APP_SECRET);

    @AfterEach
    void facebookBackUp() {
        FACEBOOK.setFacebookDown(false);
    }

    @Test
    void readsTheIdentityAndNeverTrustsTheEmail() {
        FACEBOOK.addFacebookToken("fb-valid", new FacebookUser(FACEBOOK_APP_ID, "10001", "Arjun", "arjun@example.com"));

        assertThat(verifier.verify("fb-valid")).isEqualTo(new ProviderIdentity(IdentityProvider.FACEBOOK, "10001",
                "arjun@example.com", false, "Arjun", "https://platform-lookaside.fbsbx.com/10001"));
    }

    @Test
    void worksWithoutAnEmail() {
        FACEBOOK.addFacebookToken("fb-no-email", new FacebookUser(FACEBOOK_APP_ID, "10002", "Noor", null));

        assertThat(verifier.verify("fb-no-email").email()).isNull();
    }

    @Test
    void rejectsATokenIssuedToAnotherApp() {
        FACEBOOK.addFacebookToken("fb-other-app", new FacebookUser("999", "10003", "Sam", null));

        assertThatThrownBy(() -> verifier.verify("fb-other-app")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void rejectsAnUnknownToken() {
        assertThatThrownBy(() -> verifier.verify("fb-made-up")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void wrongAppCredentialsReject() {
        FACEBOOK.addFacebookToken("fb-valid-2", new FacebookUser(FACEBOOK_APP_ID, "10004", "Ira", null));

        // The stub, like Facebook, refuses debug_token and /me without the right secret.
        assertThatThrownBy(() -> verifier(FACEBOOK_APP_ID, "wrong-secret").verify("fb-valid-2"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void facebookBeingDownIsNotTheUsersFault() {
        FACEBOOK.setFacebookDown(true);

        assertThatThrownBy(() -> verifier.verify("fb-valid"))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("PROVIDER_UNAVAILABLE");
    }

    @Test
    void withoutAppIdAndSecretFacebookSignInIsOff() {
        assertThatThrownBy(() -> verifier(FACEBOOK_APP_ID, "").verify("fb-valid"))
                .isInstanceOf(ServiceUnavailableException.class)
                .extracting("code").isEqualTo("SIGN_IN_NOT_CONFIGURED");
    }
}
