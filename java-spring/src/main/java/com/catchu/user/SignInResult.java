package com.catchu.user;

import java.util.UUID;

/** @param isNewUser true when this sign-in created the account */
public record SignInResult(UUID userId, UserResponse user, boolean isNewUser) {}
