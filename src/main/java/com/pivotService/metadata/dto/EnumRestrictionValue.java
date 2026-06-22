package com.pivotService.metadata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EnumRestrictionValue(
        String value,
        String displayName
) {
}
