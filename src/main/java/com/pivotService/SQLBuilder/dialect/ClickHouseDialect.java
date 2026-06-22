package com.pivotService.SQLBuilder.dialect;

import com.pivotService.SQLBuilder.SqlDialect;
import com.pivotService.metadata.FieldKind;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class ClickHouseDialect implements SqlDialect {

    private static final Pattern IDENTIFIER_PART =
            Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    @Override
    public String quoteIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Identifier cannot be null or empty");
        }

        return Arrays.stream(identifier.split("\\."))
                .map(this::quoteIdentifierPart)
                .collect(Collectors.joining("."));
    }

    @Override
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
            case BOOLEAN -> {
                String normalized = value.toLowerCase(Locale.ROOT);
                yield Set.of("true", "1").contains(normalized) ? "1" : "0";
            }
            case LOCAL_DATE -> "toDate('" + stringLiteral(value) + "')";
            case INSTANT -> "parseDateTime64BestEffort('" + stringLiteral(value) + "')";
            case UUID -> "toUUID('" + stringLiteral(value) + "')";
            case STRING -> stringLiteral(value);
        };
    }

    @Override
    public String stringLiteral(String value) {
        if (value == null) {
            return "NULL";
        }

        String escaped = value
                .replace("\\", "\\\\")
                .replace("'", "\\'");

        return "'" + escaped + "'";
    }

    @Override
    public String aggregationExpression(String aggFunc, String columnExpression) {
        String normalized = aggFunc.toLowerCase(Locale.ROOT);

        return switch (normalized) {
            case "unique_count" -> "uniqExact(" + columnExpression + ")";
            case "count" -> "count(" + columnExpression + ")";
            case "sum", "avg", "min", "max" -> normalized + "(" + columnExpression + ")";
            default -> throw new IllegalArgumentException("Unsupported aggregation: " + aggFunc);
        };
    }

    @Override
    public String dateGroupExpression(String columnExpression, String groupBy, FieldKind kind) {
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

    @Override
    public String dateGroupLiteral(String rawValue, String groupBy) {
        String value = unquote(rawValue.trim());

        return switch (groupBy.toLowerCase(Locale.ROOT)) {
            case "year" -> value;
            case "month", "day" -> "toDate('" + stringLiteral(value) + "')";
            default -> throw new IllegalArgumentException("Unsupported date groupBy: " + groupBy);
        };
    }

    @Override
    public String quoteTablePart(String part) {
        if (!IDENTIFIER_PART.matcher(part).matches()) {
            throw new IllegalArgumentException("Unsafe table identifier: " + part);
        }
        return "`" + part + "`";
    }

    @Override
    public String quoteColumnOrAlias(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Identifier cannot be empty");
        }
        return "`" + identifier + "`";
    }

    private String quoteIdentifierPart(String part) {
        return "`" + part + "`";
    }

    private static String unquote(String value) {
        if (value != null && value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
