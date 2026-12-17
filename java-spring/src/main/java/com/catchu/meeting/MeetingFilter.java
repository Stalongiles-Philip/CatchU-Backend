package com.catchu.meeting;

import com.catchu.shared.BadRequestException;

enum MeetingFilter {
    UPCOMING,
    PAST;

    static MeetingFilter parse(String value) {
        return switch (value) {
            case "upcoming" -> UPCOMING;
            case "past" -> PAST;
            default -> throw new BadRequestException("filter must be one of: upcoming, past");
        };
    }
}
