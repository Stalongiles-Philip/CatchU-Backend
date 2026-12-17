package com.catchu.meeting;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MeetingResponse(
        UUID id,
        UUID organizerId,
        String title,
        String placeName,
        Instant startsAt,
        MeetingStatus status,
        List<ParticipantResponse> participants) {

    public record ParticipantResponse(UUID userId, String displayName, Rsvp rsvp) {}
}
