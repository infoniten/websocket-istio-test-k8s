package com.pivotService.metadata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FieldRestriction(
        String type,
        Integer value,
        List<EnumRestrictionValue> values
) {
    public FieldRestriction {
        values = values == null ? List.of() : List.copyOf(values);
    }
}
