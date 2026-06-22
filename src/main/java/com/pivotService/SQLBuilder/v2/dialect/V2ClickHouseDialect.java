package com.pivotService.SQLBuilder.v2.dialect;

import com.pivotService.metadata.FieldKind;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class V2ClickHouseDialect {

    private static final Pattern SAFE_TABLE_PART =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    private static final Pattern SAFE_COLUMN_OR_ALIAS =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_.\\\\ ]*");

    public String quoteTable(String tableName) {
        if (tableName == null || tableName.isBlank()) {
            throw new IllegalArgumentException("Table name cannot be empty");
        }

        return Arrays.stream(tableName.split("\\."))
                .map(this::quoteTablePart)
                .collect(Collectors.joining("."));
    }

    public String quoteColumn(String columnName) { return quoteMetaIdentifier(columnName); }

    public String quoteIdentifier(String alias) { return quoteMetaIdentifier(alias); }

    public String literal(String rawValue, FieldKind kind) {
        if (rawValue == null) {
            return "NULL";
        }

        String value = unquote(rawValue.trim());

        if ("null".equalsIgnoreCase(value)) {
            return "NULL";
        }

        return switch (kind) {
            case INTEGER, LONG, BIG_DECIMAL -> value;
            case BOOLEAN -> booleanLiteral(value);
            case LOCAL_DATE -> "toDate('" + stringLiteral(value) + "')";
            case INSTANT -> "parseDateTimeBestEffort('" + stringLiteral(value) + "')";
            case UUID -> "toUUID('" + stringLiteral(value) + "')";
            case STRING -> stringLiteral(value);
        };
    }

    public String stringLiteral(String value) {
        if (value == null) {
            return "NULL";
        }

        String escaped = value
                .replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\"", "\\\"");

        return "'" + escaped + "'";
    }

    public String aggregationExpression(String aggFunc, String columnExpression) {
        String normalized = aggFunc.toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "unique_count" -> "uniqExact(" + columnExpression + ")";
            case "count" -> "count(" + columnExpression + ")";
            case "sum", "avg", "min", "max" -> normalized + "(" + columnExpression + ")";
            default -> throw new IllegalArgumentException("Unsupported aggregation: " + aggFunc);
        };
    }

    public String dateGroupExpression(
            String columnExpression,
            String groupBy,
            FieldKind kind
    ) {
        if (!kind.isDateLike()) {
            throw new IllegalArgumentException("date grouping requires date-like field");
        }

        return switch (groupBy.toLowerCase(Locale.ROOT)) {
            case "year" -> "toYear(" + columnExpression + ")";
            case "month" -> "toStartOfMonth(" + columnExpression + ")";
            case "day" -> "toDate(" + columnExpression + ")";
            default -> throw new IllegalArgumentException("Unsupported date groupBy: " + groupBy);
        };
    }

    public String dateGroupLiteral(String rawValue, String groupBy) {
        String value = unquote(rawValue.trim());

        return switch (groupBy.toLowerCase(Locale.ROOT)) {
            case "year" -> value;
            case "month", "day" -> "toDate('" + stringLiteral(value) + "')";
            default -> throw new IllegalArgumentException("Unsupported date groupBy: " + groupBy);
        };
    }

    private String quoteTablePart(String part) {
        if (!SAFE_TABLE_PART.matcher(part).matches()) {
            throw new IllegalArgumentException("Unsafe table identifier: " + part);
        }

        return "`" + part + "`";
    }

    private String quoteMetaIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Identifier cannot be empty");
        }

        if (!SAFE_COLUMN_OR_ALIAS.matcher(identifier).matches()) {
            throw new IllegalArgumentException("Unsafe SQL identifier: " + identifier);
        }

        return "`" + identifier.replace("`", "\\`") + "`";
    }

    private String booleanLiteral(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "true", "1" -> "true";
            case "false", "0" -> "false";
            default -> throw new IllegalArgumentException("Invalid boolean literal: " + value);
        };
    }

    private String unquote(String value) {
        if (value.length() >= 2) {
            boolean singleQuoted = value.startsWith("'") && value.endsWith("'");
            boolean doubleQuoted = value.startsWith("\"") && value.endsWith("\"");

            if (singleQuoted || doubleQuoted) {
                return value.substring(1, value.length() - 1);
            }
        }

        return value;
    }
}
