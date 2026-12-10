package com.locator.common.error;

import org.springframework.http.HttpStatus;

/**
 * Base runtime exception for Locator domain and integration errors.
 */
public class LocatorException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;

    public LocatorException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public LocatorException(HttpStatus status, String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public static LocatorException notFound(String errorCode, String message) {
        return new LocatorException(HttpStatus.NOT_FOUND, errorCode, message);
    }

    public static LocatorException conflict(String errorCode, String message) {
        return new LocatorException(HttpStatus.CONFLICT, errorCode, message);
    }

    public static LocatorException badRequest(String errorCode, String message) {
        return new LocatorException(HttpStatus.BAD_REQUEST, errorCode, message);
    }

    public static LocatorException unauthorized(String errorCode, String message) {
        return new LocatorException(HttpStatus.UNAUTHORIZED, errorCode, message);
    }

    public static LocatorException forbidden(String errorCode, String message) {
        return new LocatorException(HttpStatus.FORBIDDEN, errorCode, message);
    }

    public static LocatorException badGateway(String errorCode, String message, Throwable cause) {
        return new LocatorException(HttpStatus.BAD_GATEWAY, errorCode, message, cause);
    }
}
