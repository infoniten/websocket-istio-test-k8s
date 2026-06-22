package com.pivotService.validation;

public record ValidationError(String path, String code, String message) {
}
