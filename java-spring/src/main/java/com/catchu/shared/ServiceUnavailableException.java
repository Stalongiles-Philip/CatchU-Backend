package com.catchu.shared;

/** The server cannot do this right now, through no fault of the caller. Leaves as a 503. */
public class ServiceUnavailableException extends RuntimeException {

    private final String code;

    /** @param code the problem's machine-readable {@code code}, for example SIGN_IN_NOT_CONFIGURED */
    public ServiceUnavailableException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
