package com.catchu.meeting;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.BatchSize;

/** A meeting and the people in it. Participants are only ever reached through their meeting. */
@Entity
@Table(name = "meetings")
class Meeting {

    @Id private UUID id;
    private UUID organizerId;
    private String title;
    private String placeName;
    private Instant startsAt;

    @Enumerated(EnumType.STRING)
    private MeetingStatus status;

    @ElementCollection
    @CollectionTable(name = "meeting_participants", joinColumns = @JoinColumn(name = "meeting_id"))
    @BatchSize(size = 50) // loads the participants of up to 50 meetings in one query
    private Set<Participant> participants = new HashSet<>();

    protected Meeting() {} // for JPA

    UUID getId() {
        return id;
    }

    UUID getOrganizerId() {
        return organizerId;
    }

    String getTitle() {
        return title;
    }

    String getPlaceName() {
        return placeName;
    }

    Instant getStartsAt() {
        return startsAt;
    }

    MeetingStatus getStatus() {
        return status;
    }

    Set<Participant> getParticipants() {
        return participants;
    }

    @Embeddable
    record Participant(UUID userId, @Enumerated(EnumType.STRING) Rsvp rsvp) {}
}
