package com.truelabelai.truelabel_ai.exception;

public class InvalidExtractionException extends RuntimeException {
    public InvalidExtractionException(String message) {
        super(message);
    }

    public InvalidExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
