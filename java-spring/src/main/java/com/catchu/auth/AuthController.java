package com.catchu.auth;

import com.catchu.shared.BadRequestException;
import com.catchu.shared.UnauthorizedException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
class AuthController {

    record RefreshTokenRequest(String refreshToken) {

        @Override
        public String toString() {
            return "RefreshTokenRequest[]";
        }
    }

    private final SessionService sessions;

    AuthController(SessionService sessions) {
        this.sessions = sessions;
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Exchange a refresh token for a new token pair. Each refresh token works once.")
    TokenPair refresh(@RequestBody RefreshTokenRequest body) {
        return sessions.refresh(required(body))
                .orElseThrow(() -> new UnauthorizedException("This session has ended. Sign in again."));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Sign out of this session")
    void logout(@CurrentUser UUID userId, @RequestBody RefreshTokenRequest body) {
        sessions.end(userId, required(body));
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Sign out of every device")
    void logoutAll(@CurrentUser UUID userId) {
        sessions.endAll(userId);
    }

    private static String required(RefreshTokenRequest body) {
        if (body == null || body.refreshToken() == null || body.refreshToken().isBlank()) {
            throw new BadRequestException("refreshToken is required");
        }
        return body.refreshToken().strip();
    }
}
