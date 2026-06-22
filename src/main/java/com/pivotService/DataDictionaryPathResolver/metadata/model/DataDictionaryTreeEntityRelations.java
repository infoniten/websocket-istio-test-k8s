package com.pivotService.DataDictionaryPathResolver.metadata.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DataDictionaryTreeEntityRelations(
        String name,
        String type,
        String targetClass,
        Boolean required,
        String sourceFieldName,
        String idFieldName,
        String jsonIdFieldName,
        String roleFieldName,
        String jsonRoleFieldName,
        String roleValue,
        String alias,
        List<DataDictionaryTreeEntityRelationsMappings> mappings
) {
}
