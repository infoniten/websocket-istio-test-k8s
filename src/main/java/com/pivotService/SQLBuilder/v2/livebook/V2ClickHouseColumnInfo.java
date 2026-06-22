package com.pivotService.SQLBuilder.v2.livebook;

public record V2ClickHouseColumnInfo(
        String database,
        String table,
        String name,
        String type
) {
    public boolean array() {
        if (type == null) {
            return false;
        }

        String normalized = type.trim().replace(" ", "");

        return normalized.startsWith("Array(")
                || normalized.startsWith("Nullable(Array(");
    }
}
