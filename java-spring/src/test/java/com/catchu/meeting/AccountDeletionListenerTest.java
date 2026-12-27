package com.catchu.meeting;

import static org.assertj.core.api.Assertions.assertThat;

import com.catchu.AbstractIntegrationTest;
import com.catchu.user.AccountDeleted;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link AccountDeletionListener} called directly. In the app it runs inside the transaction of
 * {@code UserService.deleteAccount}, which reaches it only through the {@link AccountDeleted} event,
 * so the code graph cannot link it to that test.
 */
// The listener runs inside the transaction that deletes the account. Here each test provides one,
// which is rolled back afterwards.
@Transactional
class AccountDeletionListenerTest extends AbstractIntegrationTest {

    @Autowired private AccountDeletionListener listener;
    @Autowired private JdbcTemplate jdbc;

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into users (id) values (?)", id);
        return id;
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private void insertMeeting(UUID meetingId, UUID organizer, UUID guest) {
        jdbc.update("insert into meetings (id, organizer_id, title, place_name, starts_at, status) "
                + "values (?, ?, 'Coffee', 'Cafe', now() + interval '1 day', 'PROPOSED')", meetingId, organizer);
        jdbc.update("insert into meeting_participants (meeting_id, user_id, rsvp) "
                + "values (?, ?, 'ACCEPTED'), (?, ?, 'PENDING')", meetingId, organizer, meetingId, guest);
    }

    @Test
    void meetingsTheUserOrganisedGoAndOthersLoseOnlyTheirPlace() {
        UUID me = newUser();
        UUID friend = newUser();
        UUID mine = UUID.randomUUID();
        UUID theirs = UUID.randomUUID();
        insertMeeting(mine, me, friend);
        insertMeeting(theirs, friend, me);

        listener.onAccountDeleted(new AccountDeleted(me));

        assertThat(count("select count(*) from meetings where id = ?", mine)).isZero();
        assertThat(count("select count(*) from meeting_participants where meeting_id = ?", mine)).isZero();
        assertThat(count("select count(*) from meetings where id = ?", theirs)).isOne();
        assertThat(count("select count(*) from meeting_participants where meeting_id = ?", theirs)).isOne();
        assertThat(count("select count(*) from meeting_participants where user_id = ?", me)).isZero();
    }
}
