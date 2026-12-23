package com.truelabelai.truelabel_ai.exception;

import lombok.Getter;

@Getter
public class UrlNotAllowedException extends RuntimeException {

    private final String errorCode = "URL_NOT_ALLOWED";

    public UrlNotAllowedException(String message) {
        super(message);
    }

    public UrlNotAllowedException(String message, Throwable cause) {
        super(message, cause);
    }
}
