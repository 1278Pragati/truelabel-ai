package com.truelabelai.truelabel_ai.exception;

public class ExtractionParseException extends RuntimeException {

    public ExtractionParseException(String message) {
        super(message);
    }

    public ExtractionParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
