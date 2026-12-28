package com.catchu;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * PATCH /v1/me: the name step and the end of onboarding. Each test signs up a new account, so the
 * shared demo users stay as other tests expect them.
 */
class UpdateMeApiTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    /** A new account, as after a first sign-in. Without a name when {@code name} is null, as after phone sign-in. */
    private String newAccount(String name) throws Exception {
        String subject = "g-" + UUID.randomUUID();
        String body = mvc.perform(post("/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"" + PROVIDERS.googleIdToken(subject, subject + "@gmail.com", true, name)
                                + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).at("/tokens/accessToken").asText();
    }

    private ResultActions updateMe(String accessToken, Map<String, ?> changes) throws Exception {
        return mvc.perform(patch("/v1/me")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(changes)));
    }

    @Test
    void theNameStepSavesTheNameAndOnboardingGoesOn() throws Exception {
        String token = newAccount(null);

        updateMe(token, Map.of("displayName", "  Priya  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Priya"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Test
    void finishingOnboardingNeedsNoCity() throws Exception {
        String token = newAccount("Ravi");

        updateMe(token, Map.of("onboardingCompleted", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Ravi"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true))
                .andExpect(jsonPath("$.city").doesNotExist());
        // Saved on the server, so the next sign-in on any device goes straight to the app.
        mvc.perform(get("/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
    }

    @Test
    void theNameAndTheEndOfOnboardingCanGoInOneCall() throws Exception {
        updateMe(newAccount(null), Map.of("displayName", "Meera", "onboardingCompleted", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Meera"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true));
    }

    @Test
    void onboardingCannotFinishWithoutAName() throws Exception {
        String token = newAccount(null);

        updateMe(token, Map.of("onboardingCompleted", true))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Test
    void finishedOnboardingCannotBeUndone() throws Exception {
        String token = newAccount("Karthik");
        updateMe(token, Map.of("onboardingCompleted", true)).andExpect(status().isOk());

        updateMe(token, Map.of("onboardingCompleted", false))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "Abcdefghijklmnopqrstuvwxyz", "Two\nlines"})
    void aNameMustBeOneTo25CharactersOnOneLine(String name) throws Exception {
        updateMe(newAccount("Before"), Map.of("displayName", name))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void twentyFiveCharactersAreFineAndEmojiCountOnce() throws Exception {
        String token = newAccount(null);

        updateMe(token, Map.of("displayName", "Abcdefghijklmnopqrstuvwxy"))
                .andExpect(status().isOk());
        // 24 letters and one emoji, which Java counts as two chars.
        updateMe(token, Map.of("displayName", "Abcdefghijklmnopqrstuvwx\uD83D\uDE00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Abcdefghijklmnopqrstuvwx\uD83D\uDE00"));
    }

    @Test
    void fieldsThatAreLeftOutStayAsTheyAre() throws Exception {
        updateMe(newAccount("Fatima"), Map.of())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Fatima"))
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @Test
    void updatingNeedsAToken() throws Exception {
        mvc.perform(patch("/v1/me").contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"X\"}"))
                .andExpect(status().isUnauthorized());
    }
}
