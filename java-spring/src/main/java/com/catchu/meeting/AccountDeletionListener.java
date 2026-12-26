package com.catchu.meeting;

import com.catchu.user.AccountDeleted;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Removes a deleted user from meetings. Meetings they organised are deleted with their participant
 * list, because a meeting cannot exist without its organiser. In meetings they only joined,
 * just their own place is removed.
 */
@Component
class AccountDeletionListener {

    private final MeetingRepository meetings;

    AccountDeletionListener(MeetingRepository meetings) {
        this.meetings = meetings;
    }

    @EventListener
    void onAccountDeleted(AccountDeleted event) {
        meetings.deleteOrganizedBy(event.userId());
        meetings.removeParticipant(event.userId());
    }
}
