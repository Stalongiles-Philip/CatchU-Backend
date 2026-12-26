package com.catchu.signin;

import com.catchu.shared.BadRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/auth")
class SignInController {

    record GoogleSignInRequest(String idToken) {

        @Override
        public String toString() {
            return "GoogleSignInRequest[]";
        }
    }

    record FacebookSignInRequest(String accessToken) {

        @Override
        public String toString() {
            return "FacebookSignInRequest[]";
        }
    }

    private final GoogleTokenVerifier google;
    private final FacebookTokenVerifier facebook;
    private final SignInService signIn;

    SignInController(GoogleTokenVerifier google, FacebookTokenVerifier facebook, SignInService signIn) {
        this.google = google;
        this.facebook = facebook;
        this.signIn = signIn;
    }

    @PostMapping("/google")
    @SecurityRequirements
    @Operation(summary = "Sign in with a Google ID token. Creates the account on first sign-in.")
    AuthSession google(@RequestBody GoogleSignInRequest body) {
        return signIn.signIn(google.verify(required(body == null ? null : body.idToken(), "idToken")));
    }

    @PostMapping("/facebook")
    @SecurityRequirements
    @Operation(summary = "Sign in with a Facebook access token. Creates the account on first sign-in.")
    AuthSession facebook(@RequestBody FacebookSignInRequest body) {
        return signIn.signIn(
                facebook.verify(required(body == null ? null : body.accessToken(), "accessToken")));
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(field + " is required");
        }
        return value.strip();
    }
}
