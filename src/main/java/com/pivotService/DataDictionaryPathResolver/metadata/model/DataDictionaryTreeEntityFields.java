package com.pivotService.DataDictionaryPathResolver.metadata.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DataDictionaryTreeEntityFields(
        String name,
        String jsonName,
        String type
) {
}
