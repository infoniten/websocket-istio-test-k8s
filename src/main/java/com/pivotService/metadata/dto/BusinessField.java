package com.pivotService.metadata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BusinessField(
        String name,
        String type,
        String jsonName,
        List<FieldRestriction> restrictions
) {
    public BusinessField {
        restrictions = restrictions == null ? List.of() : List.copyOf(restrictions);
    }

    public String effectiveName() {
        return name != null && !name.isBlank() ? name : jsonName;
    }

    public String effectiveJsonName() {
        return jsonName != null && !jsonName.isBlank() ? jsonName : name;
    }
}
