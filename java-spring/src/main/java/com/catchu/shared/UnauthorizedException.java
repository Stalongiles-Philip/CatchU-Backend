package com.catchu.shared;

public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException() {
        super("Missing, expired or unknown bearer token");
    }

    public UnauthorizedException(String message) {
        super(message);
    }
}
