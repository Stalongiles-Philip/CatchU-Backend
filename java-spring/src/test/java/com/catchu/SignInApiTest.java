package com.catchu;

import static com.catchu.testing.ProviderStub.FACEBOOK_APP_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.catchu.testing.ProviderStub.FacebookUser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Sign-in with Google and Facebook, and the session that follows: the calls behind the app's Splash. */
class SignInApiTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    @AfterEach
    void providersBackUp() {
        PROVIDERS.setGoogleDown(false);
        PROVIDERS.setFacebookDown(false);
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions signInWithGoogle(String idToken) throws Exception {
        return postJson("/v1/auth/google", "{\"idToken\":\"" + idToken + "\"}");
    }

    private ResultActions signInWithPhone(String idToken) throws Exception {
        return postJson("/v1/auth/phone", "{\"idToken\":\"" + idToken + "\"}");
    }

    private JsonNode body(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsString());
    }

    private JsonNode newGoogleSession() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        return body(signInWithGoogle(PROVIDERS.googleIdToken(subject, subject + "@gmail.com", true, "Dev"))
                .andExpect(status().isOk()));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/v1/auth/refresh", "{\"refreshToken\":\"" + refreshToken + "\"}");
    }

    @Test
    void firstGoogleSignInCreatesAnAccountThatNeedsOnboarding() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        JsonNode session = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "priya@gmail.com", true, "Priya"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(true))
                .andExpect(jsonPath("$.tokens.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.user.displayName").value("Priya"))
                .andExpect(jsonPath("$.user.email").value("priya@gmail.com"))
                .andExpect(jsonPath("$.user.onboardingCompleted").value(false))
                .andExpect(jsonPath("$.user.identities", contains("GOOGLE")))
                // The contract never sends explicit nulls.
                .andExpect(jsonPath("$.user.city").doesNotExist())
                .andExpect(jsonPath("$.user.phoneNumber").doesNotExist()));

        mvc.perform(get("/v1/me").header("Authorization", "Bearer " + session.at("/tokens/accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(session.at("/user/id").asText()))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Test
    void firstPhoneSignInCreatesAnAccountThatStillNeedsAName() throws Exception {
        String uid = "firebase-" + UUID.randomUUID();
        String first = body(signInWithPhone(PROVIDERS.firebasePhoneToken(uid, "+919812345678"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(true))
                .andExpect(jsonPath("$.user.onboardingCompleted").value(false))
                .andExpect(jsonPath("$.user.identities", contains("PHONE")))
                // Phone sign-in brings no name: the app asks for one. The number is not stored.
                .andExpect(jsonPath("$.user.displayName").doesNotExist())
                .andExpect(jsonPath("$.user.phoneNumber").doesNotExist()))
                .at("/user/id").asText();

        signInWithPhone(PROVIDERS.firebasePhoneToken(uid, "+919812345678"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(false))
                .andExpect(jsonPath("$.user.id").value(first));
    }

    @Test
    void signingInAgainFindsTheSameAccount() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        String first = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "a@gmail.com", true, "A")))
                .at("/user/id").asText();

        signInWithGoogle(PROVIDERS.googleIdToken(subject, "a@gmail.com", true, "A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(false))
                .andExpect(jsonPath("$.user.id").value(first));
    }

    @Test
    void aVerifiedEmailJoinsTheAccountThatAlreadyHasIt() throws Exception {
        String email = "shared-" + UUID.randomUUID() + "@gmail.com";
        String first = body(signInWithGoogle(PROVIDERS.googleIdToken("g-" + UUID.randomUUID(), email, true, "A")))
                .at("/user/id").asText();

        signInWithGoogle(PROVIDERS.googleIdToken("g-" + UUID.randomUUID(), email.toUpperCase(), true, "A"))
                .andExpect(jsonPath("$.isNewUser").value(false))
                .andExpect(jsonPath("$.user.id").value(first));
    }

    @Test
    void anUnverifiedEmailNeverJoinsAccounts() throws Exception {
        String email = "maybe-" + UUID.randomUUID() + "@example.com";
        String google = body(signInWithGoogle(PROVIDERS.googleIdToken("g-" + UUID.randomUUID(), email, true, "A")))
                .at("/user/id").asText();
        PROVIDERS.addFacebookToken("fb-" + email, new FacebookUser(FACEBOOK_APP_ID, "fb-id-" + email, "A", email));

        JsonNode facebook = body(postJson("/v1/auth/facebook", "{\"accessToken\":\"fb-" + email + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(true))
                .andExpect(jsonPath("$.user.identities", contains("FACEBOOK"))));
        assertThat(facebook.at("/user/id").asText()).isNotEqualTo(google);
    }

    @Test
    void rejectedProviderTokensAre401() throws Exception {
        signInWithGoogle(PROVIDERS.googleIdToken("g-1", "a@gmail.com", true, "A",
                        claims -> claims.audience("another-app")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        postJson("/v1/auth/facebook", "{\"accessToken\":\"made-up\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        signInWithPhone(PROVIDERS.firebasePhoneToken("uid-1", "+919812345678",
                        claims -> claims.audience("another-project")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void anUnreachableProviderIs503() throws Exception {
        PROVIDERS.setFacebookDown(true);
        postJson("/v1/auth/facebook", "{\"accessToken\":\"anything\"}")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PROVIDER_UNAVAILABLE"));
    }

    @Test
    void aMissingTokenIs400() throws Exception {
        postJson("/v1/auth/google", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postJson("/v1/auth/phone", "{\"idToken\":\"\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postJson("/v1/auth/refresh", "{\"refreshToken\":\" \"}").andExpect(status().isBadRequest());
    }

    @Test
    void refreshGivesANewPairAndEachRefreshTokenWorksOnce() throws Exception {
        JsonNode session = newGoogleSession();
        String first = session.at("/tokens/refreshToken").asText();

        JsonNode next = body(refresh(first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.refreshToken", not(first))));
        mvc.perform(get("/v1/me").header("Authorization", "Bearer " + next.at("/accessToken").asText()))
                .andExpect(status().isOk());

        // Someone replays the used token: the whole session ends, including the newest token.
        refresh(first).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        refresh(next.at("/refreshToken").asText()).andExpect(status().isUnauthorized());
    }

    @Test
    void anUnknownRefreshTokenIs401() throws Exception {
        refresh("not-a-real-token").andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsOnlyThatDevicesSession() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        JsonNode phone = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "b@gmail.com", true, "B")));
        JsonNode tablet = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "b@gmail.com", true, "B")));

        mvc.perform(post("/v1/auth/logout")
                        .header("Authorization", "Bearer " + phone.at("/tokens/accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + phone.at("/tokens/refreshToken").asText() + "\"}"))
                .andExpect(status().isNoContent());

        refresh(phone.at("/tokens/refreshToken").asText()).andExpect(status().isUnauthorized());
        refresh(tablet.at("/tokens/refreshToken").asText()).andExpect(status().isOk());
    }

    @Test
    void logoutCannotEndSomeoneElsesSession() throws Exception {
        JsonNode mine = newGoogleSession();
        JsonNode theirs = newGoogleSession();

        mvc.perform(post("/v1/auth/logout")
                        .header("Authorization", "Bearer " + mine.at("/tokens/accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + theirs.at("/tokens/refreshToken").asText() + "\"}"))
                .andExpect(status().isNoContent());

        refresh(theirs.at("/tokens/refreshToken").asText()).andExpect(status().isOk());
    }

    @Test
    void logoutAllEndsEverySession() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        JsonNode phone = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "c@gmail.com", true, "C")));
        JsonNode tablet = body(signInWithGoogle(PROVIDERS.googleIdToken(subject, "c@gmail.com", true, "C")));

        mvc.perform(post("/v1/auth/logout-all")
                        .header("Authorization", "Bearer " + phone.at("/tokens/accessToken").asText()))
                .andExpect(status().isNoContent());

        refresh(phone.at("/tokens/refreshToken").asText()).andExpect(status().isUnauthorized());
        refresh(tablet.at("/tokens/refreshToken").asText()).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutNeedsAnAccessToken() throws Exception {
        postJson("/v1/auth/logout", "{\"refreshToken\":\"x\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void aSignedInUserCanUseTheOtherCalls() throws Exception {
        JsonNode session = newGoogleSession();

        mvc.perform(get("/v1/friends").header("Authorization", "Bearer " + session.at("/tokens/accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));
    }
}
