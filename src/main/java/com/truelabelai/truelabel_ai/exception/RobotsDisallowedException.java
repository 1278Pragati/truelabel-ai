package com.truelabelai.truelabel_ai.exception;

import lombok.Getter;

@Getter
public class RobotsDisallowedException extends RuntimeException {

    private final String errorCode = "ROBOTS_DISALLOWED";

    public RobotsDisallowedException(String message) {
        super(message);
    }

    public RobotsDisallowedException(String message, Throwable cause) {
        super(message, cause);
    }
}
