package com.catchu.meeting;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

interface MeetingRepository extends Repository<Meeting, UUID> {

    @Query("""
            select m from Meeting m join m.participants p
            where p.userId = :userId and m.startsAt >= :now
            order by m.startsAt, m.id
            """)
    List<Meeting> findUpcoming(@Param("userId") UUID userId, @Param("now") Instant now);

    @Query("""
            select m from Meeting m join m.participants p
            where p.userId = :userId and m.startsAt < :now
            order by m.startsAt desc, m.id
            """)
    List<Meeting> findPast(@Param("userId") UUID userId, @Param("now") Instant now);

    /** Native, because it must not load anything. The database removes the participants of these meetings. */
    @Modifying
    @Query(value = "delete from meetings where organizer_id = :userId", nativeQuery = true)
    int deleteOrganizedBy(@Param("userId") UUID userId);

    @Modifying
    @Query(value = "delete from meeting_participants where user_id = :userId", nativeQuery = true)
    int removeParticipant(@Param("userId") UUID userId);
}
