package com.catchu.shared;

public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException() {
        super("Missing or unknown bearer token");
    }
}
