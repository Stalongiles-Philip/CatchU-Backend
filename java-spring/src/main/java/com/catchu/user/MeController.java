package com.catchu.user;

import com.catchu.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

    /** Fields that are left out, or null, stay as they are. */
    record UpdateMeRequest(String displayName, Boolean onboardingCompleted) {}

    private final UserService users;

    MeController(UserService users) {
        this.users = users;
    }

    @GetMapping("/v1/me")
    UserResponse me(@CurrentUser UUID userId) {
        return users.getMe(userId);
    }

    @PatchMapping("/v1/me")
    @Operation(summary = "Change the name, or finish onboarding. Fields that are left out stay unchanged.")
    UserResponse updateMe(@CurrentUser UUID userId, @RequestBody UpdateMeRequest body) {
        return users.updateMe(userId, body.displayName(), body.onboardingCompleted());
    }

    @DeleteMapping("/v1/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteMe(@CurrentUser UUID userId) {
        users.deleteAccount(userId);
    }
}
