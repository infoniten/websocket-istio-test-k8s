package com.pivotService.livebook;

public record ParsedFilterCondition(
        String fieldPath,
        String operator,
        String rawValue
) {
}
