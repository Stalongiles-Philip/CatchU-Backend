package com.catchu.meeting;

import com.catchu.auth.CurrentUser;
import com.catchu.shared.ItemList;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeetingController {

    private final MeetingService meetings;

    MeetingController(MeetingService meetings) {
        this.meetings = meetings;
    }

    @GetMapping("/v1/meetings")
    ItemList<MeetingResponse> list(
            @CurrentUser UUID userId, @RequestParam(defaultValue = "upcoming") String filter) {
        return new ItemList<>(meetings.list(userId, MeetingFilter.parse(filter)));
    }
}
