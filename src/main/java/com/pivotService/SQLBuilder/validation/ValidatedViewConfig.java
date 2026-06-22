package com.pivotService.SQLBuilder.validation;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

public final class ValidatedViewConfig {
    private final JsonNode config;
    private final String tableName;
    private final Map<String, SqlFieldRef> fieldsByRequestKey;

    public ValidatedViewConfig(
            JsonNode config,
            String tableName,
            Map<String, SqlFieldRef> fieldsByRequestKey
    ) {
        this.config = config;
        this.tableName = tableName;
        this.fieldsByRequestKey = Map.copyOf(fieldsByRequestKey);
    }

    public JsonNode config() { return config; }

    public String tableName() { return tableName; }

    public SqlFieldRef field(String fieldKey) {
        SqlFieldRef field = fieldsByRequestKey.get(fieldKey);

        if (field == null) {
            throw new IllegalArgumentException("Field was not validated: " + fieldKey);
        }

        return field;
    }

    public Map<String, SqlFieldRef> fieldsByRequestKey() { return fieldsByRequestKey; }
}
