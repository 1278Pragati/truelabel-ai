package com.truelabelai.truelabel_ai.exception;

import lombok.Getter;

@Getter
public class InsufficientLabelDataException extends RuntimeException {

    private final String errorCode = "INSUFFICIENT_LABEL_DATA";

    public InsufficientLabelDataException(String message) {
        super(message);
    }

    public InsufficientLabelDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
