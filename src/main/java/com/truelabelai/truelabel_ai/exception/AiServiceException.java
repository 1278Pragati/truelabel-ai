package com.truelabelai.truelabel_ai.exception;

import lombok.Getter;

@Getter
public class AiServiceException extends RuntimeException {

    private final boolean retryable;
    private final boolean rateLimited;
    private final int retryAfterSeconds;

    public AiServiceException(String message) {
        this(message, false, false, 0);
    }

    public AiServiceException(String message, boolean retryable) {
        this(message, retryable, false, 0);
    }

    public AiServiceException(String message, boolean retryable, boolean rateLimited) {
        this(message, retryable, rateLimited, 60);
    }

    public AiServiceException(String message, boolean retryable, boolean rateLimited, int retryAfterSeconds) {
        super(message);
        this.retryable = retryable;
        this.rateLimited = rateLimited;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public AiServiceException(String message, Throwable cause) {
        this(message, cause, false, false, 0);
    }

    public AiServiceException(String message, Throwable cause, boolean retryable) {
        this(message, cause, retryable, false, 0);
    }

    public AiServiceException(String message, Throwable cause, boolean retryable, boolean rateLimited) {
        this(message, cause, retryable, rateLimited, 60);
    }

    public AiServiceException(String message, Throwable cause, boolean retryable, boolean rateLimited, int retryAfterSeconds) {
        super(message, cause);
        this.retryable = retryable;
        this.rateLimited = rateLimited;
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
