package com.catchu.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.catchu.AbstractIntegrationTest;
import com.catchu.auth.SessionService;
import com.catchu.shared.UnauthorizedException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * {@link UserService#deleteAccount} called on the service itself. {@code DeleteAccountApiTest} checks
 * {@code DELETE /v1/me} through HTTP, where the code graph cannot follow the calls.
 */
class UserServiceTest extends AbstractIntegrationTest {

    @Autowired private UserService users;
    @Autowired private SessionService sessions;
    @Autowired private JdbcTemplate jdbc;

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into users (id) values (?)", id);
        return id;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void deletingTheAccountRemovesEverythingThatBelongsToIt() {
        UUID me = newUser();
        UUID friend = newUser();
        jdbc.update("insert into auth_identities (id, user_id, provider, subject) values (?, ?, 'GOOGLE', ?)",
                UUID.randomUUID(), me, "g-" + me);
        sessions.start(me);
        jdbc.update("insert into connections (user_id, friend_id) values (?, ?), (?, ?)", me, friend, friend, me);
        UUID meeting = UUID.randomUUID();
        jdbc.update("insert into meetings (id, organizer_id, title, place_name, starts_at, status) "
                + "values (?, ?, 'Coffee', 'Cafe', now() + interval '1 day', 'PROPOSED')", meeting, me);

        users.deleteAccount(me);

        assertThat(count("select count(*) from users where id = ?", me)).isZero();
        assertThat(count("select count(*) from auth_identities where user_id = ?", me)).isZero();
        assertThat(count("select count(*) from refresh_tokens where user_id = ?", me)).isZero();
        assertThat(count("select count(*) from connections where user_id = ? or friend_id = ?", me, me)).isZero();
        // Removed by the meeting module, which listens for AccountDeleted.
        assertThat(count("select count(*) from meetings where id = ?", meeting)).isZero();
        assertThat(count("select count(*) from users where id = ?", friend)).isOne();
    }

    @Test
    void anAccountThatIsGoneCannotBeDeleted() {
        assertThatThrownBy(() -> users.deleteAccount(UUID.randomUUID())).isInstanceOf(UnauthorizedException.class);
    }
}
