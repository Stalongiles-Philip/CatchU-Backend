package com.catchu.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.catchu.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The session rules, called on {@link SessionService} itself. {@code SignInApiTest} checks the same
 * rules through HTTP, where the code graph cannot follow the calls.
 */
class SessionServiceTest extends AbstractIntegrationTest {

    @Autowired private SessionService sessions;
    @Autowired private AccessTokens accessTokens;
    @Autowired private JdbcTemplate jdbc;

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into users (id) values (?)", id);
        return id;
    }

    @Test
    void startIssuesAPairForTheUser() {
        UUID user = newUser();

        TokenPair pair = sessions.start(user);

        assertThat(accessTokens.verify(pair.accessToken())).contains(user);
        assertThat(pair.expiresInSeconds()).isEqualTo(900);
        assertThat(pair.refreshToken()).isNotBlank();
    }

    @Test
    void refreshUsesUpTheTokenAndGivesTheNextPair() {
        UUID user = newUser();
        String first = sessions.start(user).refreshToken();

        TokenPair next = sessions.refresh(first).orElseThrow();

        assertThat(next.refreshToken()).isNotEqualTo(first);
        assertThat(accessTokens.verify(next.accessToken())).contains(user);
    }

    @Test
    void aReplayedTokenEndsTheWholeSession() {
        UUID user = newUser();
        String first = sessions.start(user).refreshToken();
        String next = sessions.refresh(first).orElseThrow().refreshToken();

        assertThat(sessions.refresh(first)).isEmpty();
        // The newest token goes with the rest of its family.
        assertThat(sessions.refresh(next)).isEmpty();
    }

    @Test
    void endSignsOutOnlyThatDevice() {
        UUID user = newUser();
        String phone = sessions.start(user).refreshToken();
        String tablet = sessions.start(user).refreshToken();

        sessions.end(user, phone);

        assertThat(sessions.refresh(phone)).isEmpty();
        assertThat(sessions.refresh(tablet)).isPresent();
    }

    @Test
    void endIgnoresSomeoneElsesToken() {
        String theirs = sessions.start(newUser()).refreshToken();

        sessions.end(newUser(), theirs);

        assertThat(sessions.refresh(theirs)).isPresent();
    }

    @Test
    void endAllSignsOutEveryDevice() {
        UUID user = newUser();
        String phone = sessions.start(user).refreshToken();
        String tablet = sessions.start(user).refreshToken();

        sessions.endAll(user);

        assertThat(sessions.refresh(phone)).isEmpty();
        assertThat(sessions.refresh(tablet)).isEmpty();
    }

    @Test
    void anUnknownTokenIsRefused() {
        assertThat(sessions.refresh("not-a-real-token")).isEmpty();
    }
}
