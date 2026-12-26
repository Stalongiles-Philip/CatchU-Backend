package com.catchu.auth;

/** What the app stores after signing in or refreshing. Matches TokenPair in the contract. */
public record TokenPair(String accessToken, String refreshToken, long expiresInSeconds) {

    @Override
    public String toString() {
        return "TokenPair[expiresInSeconds=" + expiresInSeconds + "]"; // keeps tokens out of logs
    }
}
