package com.pivotService.DataDictionaryPathResolver.metadata.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DataDictionaryTreeEntityRelationsMappings(
        String sourceFieldName,
        String sourceClassName,
        String targetFieldName,
        String targetClassName
) {
}
