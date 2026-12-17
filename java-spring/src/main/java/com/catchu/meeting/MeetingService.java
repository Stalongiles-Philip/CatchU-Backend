package com.catchu.meeting;

import com.catchu.meeting.Meeting.Participant;
import com.catchu.meeting.MeetingResponse.ParticipantResponse;
import com.catchu.user.UserService;
import com.catchu.user.UserSummary;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class MeetingService {

    private final MeetingRepository meetings;
    private final UserService users;

    MeetingService(MeetingRepository meetings, UserService users) {
        this.meetings = meetings;
        this.users = users;
    }

    @Transactional(readOnly = true)
    List<MeetingResponse> list(UUID userId, MeetingFilter filter) {
        users.getMe(userId); // 401 if the account is gone
        Instant now = Instant.now();
        List<Meeting> mine =
                switch (filter) {
                    case UPCOMING -> meetings.findUpcoming(userId, now);
                    case PAST -> meetings.findPast(userId, now);
                };

        // One lookup for everybody in every meeting, already sorted by name.
        Set<UUID> peopleIds =
                mine.stream()
                        .flatMap(meeting -> meeting.getParticipants().stream())
                        .map(Participant::userId)
                        .collect(Collectors.toSet());
        List<UserSummary> people = users.findSummaries(peopleIds);
        return mine.stream().map(meeting -> toResponse(meeting, people)).toList();
    }

    private static MeetingResponse toResponse(Meeting meeting, List<UserSummary> people) {
        Map<UUID, Rsvp> rsvps =
                meeting.getParticipants().stream()
                        .collect(Collectors.toMap(Participant::userId, Participant::rsvp));
        List<ParticipantResponse> participants =
                people.stream()
                        .filter(person -> rsvps.containsKey(person.id()))
                        .map(person ->
                                new ParticipantResponse(
                                        person.id(), person.displayName(), rsvps.get(person.id())))
                        .toList();
        return new MeetingResponse(
                meeting.getId(),
                meeting.getOrganizerId(),
                meeting.getTitle(),
                meeting.getPlaceName(),
                meeting.getStartsAt(),
                meeting.getStatus(),
                participants);
    }
}
