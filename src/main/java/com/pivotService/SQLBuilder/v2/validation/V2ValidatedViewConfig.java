package com.pivotService.SQLBuilder.v2.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.v2.livebook.V2LiveBookSchema;

import java.util.Map;

public final class V2ValidatedViewConfig {

    private final JsonNode config;
    private final V2LiveBookSchema schema;
    private final Map<String, V2SqlFieldRef> fieldsByRequestKey;

    public V2ValidatedViewConfig(
            JsonNode config,
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fieldsByRequestKey
    ) {
        this.config = config;
        this.schema = schema;
        this.fieldsByRequestKey = Map.copyOf(fieldsByRequestKey);
    }

    public JsonNode config() { return config; }

    public V2LiveBookSchema schema() { return schema; }

    public String tableName() { return schema.tableName(); }

    public V2SqlFieldRef field(String fieldKey) {
        V2SqlFieldRef field = fieldsByRequestKey.get(fieldKey);

        if (field == null) {
            throw new IllegalArgumentException("Field was not validated: " + fieldKey);
        }

        return field;
    }

    public Map<String, V2SqlFieldRef> fieldsByRequestKey() { return fieldsByRequestKey; }
}
