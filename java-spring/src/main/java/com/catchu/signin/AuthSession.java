package com.catchu.signin;

import com.catchu.auth.TokenPair;
import com.catchu.user.UserResponse;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The answer to a successful sign-in. Matches AuthSession in the contract. */
record AuthSession(TokenPair tokens, UserResponse user, @JsonProperty("isNewUser") boolean isNewUser) {}
