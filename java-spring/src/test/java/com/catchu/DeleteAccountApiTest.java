package com.catchu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** DELETE /v1/me: the account and its data go, and nothing else is touched. */
class DeleteAccountApiTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;

    private JsonNode signInWithGoogle(String subject) throws Exception {
        String idToken = PROVIDERS.googleIdToken(subject, subject + "@gmail.com", true, "Dev");
        String body = mvc.perform(post("/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"" + idToken + "\"}"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body);
    }

    private JsonNode newUser() throws Exception {
        return signInWithGoogle("g-" + UUID.randomUUID());
    }

    private static String bearer(JsonNode session) {
        return "Bearer " + session.at("/tokens/accessToken").asText();
    }

    private static UUID id(JsonNode session) {
        return UUID.fromString(session.at("/user/id").asText());
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void deletingTheAccountEndsEverySessionAndTheTokenStopsWorking() throws Exception {
        JsonNode session = newUser();

        mvc.perform(delete("/v1/me").header("Authorization", bearer(session))).andExpect(status().isNoContent());

        mvc.perform(get("/v1/me").header("Authorization", bearer(session)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + session.at("/tokens/refreshToken").asText() + "\"}"))
                .andExpect(status().isUnauthorized());
        assertEquals(0, count("select count(*) from users where id = ?", id(session)));
        assertEquals(0, count("select count(*) from auth_identities where user_id = ?", id(session)));
        assertEquals(0, count("select count(*) from refresh_tokens where user_id = ?", id(session)));
    }

    @Test
    void deletingTwiceIs401() throws Exception {
        JsonNode session = newUser();
        mvc.perform(delete("/v1/me").header("Authorization", bearer(session))).andExpect(status().isNoContent());

        mvc.perform(delete("/v1/me").header("Authorization", bearer(session))).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingNeedsASignedInUser() throws Exception {
        mvc.perform(delete("/v1/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void signingInAgainAfterDeletionStartsFromScratch() throws Exception {
        String subject = "g-" + UUID.randomUUID();
        JsonNode first = signInWithGoogle(subject);
        mvc.perform(delete("/v1/me").header("Authorization", bearer(first))).andExpect(status().isNoContent());

        mvc.perform(post("/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\""
                                + PROVIDERS.googleIdToken(subject, subject + "@gmail.com", true, "Dev") + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isNewUser").value(true))
                .andExpect(jsonPath("$.user.onboardingCompleted").value(false));
    }

    @Test
    void friendConnectionsAreRemovedOnBothSides() throws Exception {
        JsonNode me = newUser();
        JsonNode friend = newUser();
        jdbc.update("insert into connections (user_id, friend_id) values (?, ?), (?, ?)",
                id(me), id(friend), id(friend), id(me));

        mvc.perform(delete("/v1/me").header("Authorization", bearer(me))).andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from connections where user_id = ? or friend_id = ?", id(me), id(me)));
        mvc.perform(get("/v1/me").header("Authorization", bearer(friend))).andExpect(status().isOk());
    }

    @Test
    void meetingsTheUserOrganisedAreDeletedAndOthersLoseOnlyTheirPlace() throws Exception {
        JsonNode me = newUser();
        JsonNode friend = newUser();
        UUID mine = UUID.randomUUID();
        UUID theirs = UUID.randomUUID();
        insertMeeting(mine, id(me), id(friend));
        insertMeeting(theirs, id(friend), id(me));

        mvc.perform(delete("/v1/me").header("Authorization", bearer(me))).andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from meetings where id = ?", mine));
        assertEquals(0, count("select count(*) from meeting_participants where meeting_id = ?", mine));
        assertEquals(1, count("select count(*) from meetings where id = ?", theirs));
        assertEquals(1, count("select count(*) from meeting_participants where meeting_id = ?", theirs));
        assertEquals(0, count("select count(*) from meeting_participants where user_id = ?", id(me)));
    }

    private void insertMeeting(UUID meetingId, UUID organizer, UUID guest) {
        jdbc.update("insert into meetings (id, organizer_id, title, place_name, starts_at, status) "
                + "values (?, ?, 'Coffee', 'Cafe', now() + interval '1 day', 'PROPOSED')", meetingId, organizer);
        jdbc.update("insert into meeting_participants (meeting_id, user_id, rsvp) values (?, ?, 'ACCEPTED')",
                meetingId, organizer);
        jdbc.update("insert into meeting_participants (meeting_id, user_id, rsvp) values (?, ?, 'PENDING')",
                meetingId, guest);
    }
}
