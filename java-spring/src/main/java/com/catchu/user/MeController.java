package com.catchu.user;

import com.catchu.auth.CurrentUser;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    private final UserService users;

    MeController(UserService users) {
        this.users = users;
    }

    @GetMapping("/v1/me")
    UserResponse me(@CurrentUser UUID userId) {
        return users.getMe(userId);
    }
}
