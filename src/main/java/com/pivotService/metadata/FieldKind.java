package com.pivotService.metadata;

import java.util.Locale;

public enum FieldKind {
    STRING,
    INTEGER,
    LONG,
    BIG_DECIMAL,
    BOOLEAN,
    LOCAL_DATE,
    INSTANT,
    UUID;

    public static FieldKind from(String fieldType) {
        if (fieldType == null) {
            return STRING;
        }

        return switch (fieldType.toLowerCase(Locale.ROOT)) {
            case "string", "varchar", "text" -> STRING;
            case "integer", "int" -> INTEGER;
            case "long", "bigint" -> LONG;
            case "numeric", "decimal", "bigdecimal" -> BIG_DECIMAL;
            case "boolean", "bool" -> BOOLEAN;
            case "date", "localdate" -> LOCAL_DATE;
            case "datetime", "timestamp", "instant", "localdatetime" -> INSTANT;
            case "uuid" -> UUID;
            default -> STRING;
        };
    }

    public String javaType() {
        return switch (this) {
            case STRING -> "String";
            case INTEGER -> "Integer";
            case LONG -> "Long";
            case BIG_DECIMAL -> "BigDecimal";
            case BOOLEAN -> "Boolean";
            case LOCAL_DATE -> "LocalDate";
            case INSTANT -> "Instant";
            case UUID -> "UUID";
        };
    }

    public boolean isNumeric() { return this == INTEGER || this == LONG || this == BIG_DECIMAL; }

    public boolean isDateLike() { return this == LOCAL_DATE || this == INSTANT; }

    public boolean isTextLike() { return this == STRING || this == UUID; }

    public boolean isComparable() { return isNumeric() || isDateLike(); }
}
