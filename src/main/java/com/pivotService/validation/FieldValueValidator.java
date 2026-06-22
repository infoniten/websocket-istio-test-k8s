package com.pivotService.validation;

import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;
import com.pivotService.metadata.dto.EnumRestrictionValue;
import com.pivotService.metadata.dto.FieldRestriction;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class FieldValueValidator {

    public void validateLiteral(
            FieldMetadata field,
            String rawValue,
            String path,
            ValidationErrors errors
    ) {
        if (rawValue == null) {
            return;
        }

        String value = unquote(rawValue.trim());

        if ("null".equalsIgnoreCase(value)) {
            return;
        }

        validateType(field, value, path, errors);

        if (!errors.hasErrors()) {
            validateRestrictions(field, value, path, errors);
        }
    }

    private void validateType(
            FieldMetadata field,
            String value,
            String path,
            ValidationErrors errors
    ) {
        try {
            FieldKind kind = field.kind();

            switch (kind) {
                case STRING -> {
                    // Любая строка допустима, ограничения проверяются отдельно.
                }
                case INTEGER -> Integer.parseInt(value);
                case LONG -> Long.parseLong(value);
                case BIG_DECIMAL -> new BigDecimal(value);
                case BOOLEAN -> {
                    String normalized = value.toLowerCase(Locale.ROOT);

                    if (!Set.of("true", "false", "1", "0").contains(normalized)) {
                        throw new IllegalArgumentException("Expected boolean value");
                    }
                }
                case LOCAL_DATE -> LocalDate.parse(value);
                case INSTANT -> parseInstantLike(value);
                case UUID -> UUID.fromString(value);
            }
        } catch (Exception e) {
            errors.reject(
                path,
                "INVALID_VALUE_TYPE",
                "Value '" + value + "' does not match field '" +
                    field.jsonName() + "' type '" + field.kind().javaType() + "'"
            );
        }
    }

    private void validateRestrictions(
            FieldMetadata field,
            String value,
            String path,
            ValidationErrors errors
    ) {
        for (FieldRestriction restriction : field.field().restrictions()) {
            if (restriction.type() == null) {
                continue;
            }

            String type = restriction.type().toUpperCase(Locale.ROOT);

            switch (type) {
                case "ENUM" -> validateEnumRestriction(field, value, restriction, path, errors);
                case "MAX_LENGTH" -> validateMaxLengthRestriction(field, value, restriction, path, errors);
                default -> {
                    // Неизвестные restrictions можно логировать, но не обязательно падать.
                }
            }
        }
    }

    private void validateEnumRestriction(
            FieldMetadata field,
            String value,
            FieldRestriction restriction,
            String path,
            ValidationErrors errors
    ) {
        Set<String> allowed = restriction.values()
                .stream()
                .map(EnumRestrictionValue::value)
                .collect(Collectors.toSet());

        if (!allowed.contains(value)) {
            errors.reject(
                path,
                "ENUM_VIOLATION",
                "Field '" + field.jsonName() + "' allows only values " + allowed +
                    ", but got '" + value + "'"
            );
        }
    }

    private void validateMaxLengthRestriction(
            FieldMetadata field,
            String value,
            FieldRestriction restriction,
            String path,
            ValidationErrors errors
    ) {
        Integer max = restriction.value();

        if (max != null && value.length() > max) {
            errors.reject(
                path,
                "MAX_LENGTH_VIOLATION",
                "Field '" + field.jsonName() + "' max length is " + max +
                    ", but got length " + value.length()
            );
        }
    }

    private void parseInstantLike(String value) {
        try {
            Instant.parse(value);
            return;
        } catch (DateTimeParseException ignored) {
            // Пробуем LocalDateTime ниже.
        }

        LocalDateTime.parse(value).atZone(ZoneOffset.UTC).toInstant();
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
