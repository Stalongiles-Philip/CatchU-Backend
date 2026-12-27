package com.catchu;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The same checks as python-fastapi/tests/test_api.py. */
class ApiTest extends AbstractIntegrationTest {

    @Autowired private MockMvc mvc;

    private ResultActions getAs(String token, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    private ResultActions getAsAsha(String path) throws Exception {
        return getAs("dev-asha", path);
    }

    @Test
    void healthNeedsNoToken() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    // Splash: each of the three answers sends the app to a different screen.

    @Test
    void meForAnOnboardedUser() throws Exception {
        getAsAsha("/v1/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("00000000-0000-4000-8000-000000000001"))
                .andExpect(jsonPath("$.displayName").value("Asha"))
                .andExpect(jsonPath("$.city.id").value("1"))
                .andExpect(jsonPath("$.city.name").value("Bengaluru"))
                .andExpect(jsonPath("$.city.region").value("Karnataka"))
                .andExpect(jsonPath("$.city.countryCode").value("IN"))
                .andExpect(jsonPath("$.onboardingCompleted").value(true))
                .andExpect(jsonPath("$.identities", empty()));
    }

    @Test
    void meForANewUser() throws Exception {
        getAs("dev-new", "/v1/me")
                .andExpect(status().isOk())
                // Left out, not null: the contract never sends explicit nulls.
                .andExpect(jsonPath("$.displayName").doesNotExist())
                .andExpect(jsonPath("$.city").doesNotExist())
                .andExpect(jsonPath("$.onboardingCompleted").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v1/me", "/v1/cities", "/v1/friends", "/v1/meetings"})
    void everyV1CallNeedsAKnownToken(String path) throws Exception {
        for (ResultActions response : new ResultActions[] {mvc.perform(get(path)), getAs("nonsense", path)}) {
            response.andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title").value("Unauthorized"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                    .andExpect(jsonPath("$.instance").value(path));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v1/me", "/v1/friends", "/v1/meetings"})
    void tokenOfADeletedAccountIsRejected(String path) throws Exception {
        getAs("dev-deleted", path).andExpect(status().isUnauthorized());
    }

    // Onboarding

    @Test
    void citySearchMatchesTheStartOfTheNameInAnyCase() throws Exception {
        getAsAsha("/v1/cities?query=KO")
                .andExpect(jsonPath("$.items[*].name", contains("Kochi", "Kolkata")));
    }

    @Test
    void citySearchWithoutAQueryListsCitiesByName() throws Exception {
        getAsAsha("/v1/cities")
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.items[0].name").value("Bengaluru"))
                .andExpect(jsonPath("$.items[9].name").value("Pune"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"zzz", "%", "_"})
    void citySearchWithoutAMatchIsEmpty(String query) throws Exception {
        mvc.perform(get("/v1/cities").param("query", query).header("Authorization", "Bearer dev-asha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));
    }

    // Friends tab

    @ParameterizedTest
    @ValueSource(strings = {"/v1/friends", "/v1/friends?scope=city"})
    void friendsDefaultToTheSameCity(String path) throws Exception {
        getAsAsha(path).andExpect(jsonPath("$.items[*].displayName", contains("Meera", "Ravi")));
    }

    @Test
    void allFriendsLeavesOutPeopleIDoNotKnow() throws Exception {
        getAsAsha("/v1/friends?scope=all")
                .andExpect(jsonPath("$.items[*].displayName", contains("Karthik", "Meera", "Ravi")));
    }

    @Test
    void newUserHasNoFriendsYet() throws Exception {
        getAs("dev-new", "/v1/friends?scope=city")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));
    }

    // Meetings tab

    @Test
    void upcomingMeetingsComeSoonestFirst() throws Exception {
        getAsAsha("/v1/meetings")
                .andExpect(jsonPath("$.items[*].title", contains("Filter coffee catch-up", "Weekend badminton")))
                .andExpect(jsonPath("$.items[0].startsAt", endsWith("13:00:00Z"))) // 18:30 in India
                .andExpect(jsonPath("$.items[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.items[0].participants[*].displayName", contains("Asha", "Meera", "Ravi")))
                .andExpect(jsonPath("$.items[0].participants[*].rsvp", contains("ACCEPTED", "PENDING", "ACCEPTED")));
    }

    @Test
    void pastMeetings() throws Exception {
        getAsAsha("/v1/meetings?filter=past")
                .andExpect(jsonPath("$.items[*].title", contains("Beach walk")));
    }

    // Errors

    @ParameterizedTest
    @ValueSource(strings = {"/v1/friends?scope=planet", "/v1/meetings?filter=someday"})
    void unknownOptionIsA400Problem(String path) throws Exception {
        getAsAsha(path)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void unknownPathIsA404Problem() throws Exception {
        getAsAsha("/v1/nope")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.instance").value("/v1/nope"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
