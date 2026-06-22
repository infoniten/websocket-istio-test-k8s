package com.pivotService.metadata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BusinessRelation(
        String name,
        String type,
        String targetClass,
        Boolean required,
        String sourceFieldName,
        String alias
) {
}
