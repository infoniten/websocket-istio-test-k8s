package com.pivotService.livebook.exception;

public class LiveBookAlreadyExistsException extends RuntimeException {

    public LiveBookAlreadyExistsException(String message) {
        super(message);
    }
}
