package com.pivotService.DataDictionaryPathResolver.metadata;

import java.util.Map;

public final class ClickHouseTypeMapper {

    private static final Map<String, String> TYPES = Map.of(
            "LONG", "Int64",
            "INTEGER", "Int32",
            "INT", "Int32",
            "STRING", "String",
            "BOOLEAN", "Bool",
            "DOUBLE", "Float64",
            "FLOAT", "Float32",
            "DECIMAL", "Decimal(18, 6)",
            "DATE", "Date",
            "DATETIME", "DateTime"
    );

    private ClickHouseTypeMapper() {
    }

    public static String toClickHouseType(String type) {
        return TYPES.getOrDefault(type, "String");
    }
}
