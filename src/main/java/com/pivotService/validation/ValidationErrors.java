package com.pivotService.validation;

import java.util.ArrayList;
import java.util.List;

public class ValidationErrors {

    private final List<ValidationError> errors = new ArrayList<>();

    public void reject(String path, String code, String message) {
        errors.add(new ValidationError(path, code, message));
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    public List<ValidationError> list() {
        return List.copyOf(errors);
    }

    public void throwIfAny() {
        if (!errors.isEmpty()) {
            throw new RequestValidationException(errors);
        }
    }
}
