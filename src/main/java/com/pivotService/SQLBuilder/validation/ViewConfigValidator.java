package com.pivotService.SQLBuilder.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.pivotService.metadata.BusinessMetadataRegistry;
import com.pivotService.metadata.BusinessMetadataService;
import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;
import com.pivotService.validation.FieldValueValidator;
import com.pivotService.validation.ValidationErrors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class ViewConfigValidator {
    private static final Set<String> AGG_FUNCS =
            Set.of("sum", "avg", "min", "max", "count", "unique_count");

    private static final Set<String> SORT_DIRECTIONS =
            Set.of("asc", "desc");

    private final BusinessMetadataService metadataService;
    private final FieldValueValidator fieldValueValidator;

    @Value("${app.liveBook-name:livebook.FxSpotForwardTrade}")
    private String defaultTableName;

    public ViewConfigValidator(
            BusinessMetadataService metadataService,
            FieldValueValidator fieldValueValidator
    ) {
        this.metadataService = metadataService;
        this.fieldValueValidator = fieldValueValidator;
    }

    public ValidatedViewConfig validate(JsonNode config) {
        ValidationErrors errors = new ValidationErrors();

        if (config == null || !config.isObject()) {
            errors.reject("$", "INVALID_CONFIG", "Config must be JSON object");
            errors.throwIfAny();
        }

        String tableName = resolveTableName(config);

        BusinessMetadataRegistry registry = metadataService.registry();

        Map<String, SqlFieldRef> fields = new LinkedHashMap<>();

        validatePaging(config, errors);

        validateFieldArray(config, "columns", registry, fields, errors);
        validateFieldArray(config, "rowGroupColumns", registry, fields, errors);
        validateFieldArray(config, "pivotColumns", registry, fields, errors);

        validateValueColumns(config, registry, fields, errors);
        validateSortModel(config, registry, fields, errors);
        validateGroupKeys(config, registry, fields, errors);
        validateFilterModel(config.path("filterModel"), registry, fields, errors);

        resolveField(registry, "id", "$.columns[id:auto]", fields, errors);

        System.out.println("Errors count: " + errors.list().size());
        errors.list().forEach(error -> System.out.println(error.message()));

        errors.throwIfAny();

        return new ValidatedViewConfig(
                config,
                tableName,
                fields
        );
    }

    private String resolveTableName(JsonNode config) {
        if (config.hasNonNull("liveBookName")) {
            return config.get("liveBookName").asText();
        }

        return defaultTableName;
    }

    private void validatePaging(JsonNode config, ValidationErrors errors) {
        int startRow = config.path("startRow").asInt(0);
        int endRow = config.path("endRow").asInt(100);

        if (startRow < 0) {
            errors.reject("$.startRow", "INVALID_START_ROW", "startRow must be greater than or equal to 0");
        }

        if (endRow < startRow) {
            errors.reject("$.endRow", "INVALID_END_ROW", "endRow must be greater than or equal to startRow");
        }
    }

    private void validateFieldArray(
            JsonNode config,
            String arrayName,
            BusinessMetadataRegistry registry,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        JsonNode array = config.path(arrayName);

        if (array.isMissingNode() || array.isNull()) {
            return;
        }

        if (!array.isArray()) {
            errors.reject("$." + arrayName, "INVALID_ARRAY", arrayName + " must be array");
            return;
        }

        for (int i = 0; i < array.size(); i++) {
            JsonNode item = array.get(i);
            String fieldKey = item.path("fieldKey").asText(null);

            SqlFieldRef field = resolveField(
                    registry,
                    fieldKey,
                    "$." + arrayName + "[" + i + "].fieldKey",
                    fields,
                    errors
            );

            validateGroupByIfPresent(
                    item,
                    field,
                    "$." + arrayName + "[" + i + "]",
                    errors
            );
        }
    }

    private void validateValueColumns(
            JsonNode config,
            BusinessMetadataRegistry registry,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        JsonNode valueColumns = config.path("valueColumns");

        if (valueColumns.isMissingNode() || valueColumns.isNull()) {
            return;
        }

        if (!valueColumns.isArray()) {
            errors.reject("$.valueColumns", "INVALID_ARRAY", "valueColumns must be array");
            return;
        }

        for (int i = 0; i < valueColumns.size(); i++) {
            JsonNode item = valueColumns.get(i);
            String fieldKey = item.path("fieldKey").asText(null);
            String aggFunc = item.path("aggFunc").asText(null);

            SqlFieldRef field = resolveField(
                    registry,
                    fieldKey,
                    "$.valueColumns[" + i + "].fieldKey",
                    fields,
                    errors
            );

            validateAggFunc(
                    field,
                    aggFunc,
                    "$.valueColumns[" + i + "].aggFunc",
                    errors
            );
        }
    }

    private void validateSortModel(
            JsonNode config,
            BusinessMetadataRegistry registry,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        JsonNode sortModel = config.path("sortModel");

        if (sortModel.isMissingNode() || sortModel.isNull()) {
            return;
        }

        if (!sortModel.isArray()) {
            errors.reject("$.sortModel", "INVALID_ARRAY", "sortModel must be array");
            return;
        }

        for (int i = 0; i < sortModel.size(); i++) {
            JsonNode item = sortModel.get(i);

            String colId = item.path("colId").asText(null);
            String sort = item.path("sort").asText("asc").toLowerCase(Locale.ROOT);

            resolveField(
                    registry,
                    colId,
                    "$.sortModel[" + i + "].colId",
                    fields,
                    errors
            );

            if (!SORT_DIRECTIONS.contains(sort)) {
                errors.reject(
                        "$.sortModel[" + i + "].sort",
                        "INVALID_SORT_DIRECTION",
                        "sort must be one of " + SORT_DIRECTIONS
                );
            }
        }
    }

    private void validateGroupKeys(
            JsonNode config,
            BusinessMetadataRegistry registry,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        JsonNode groupKeys = config.path("groupKeys");

        if (groupKeys.isMissingNode() || groupKeys.isNull()) {
            return;
        }

        if (!groupKeys.isArray()) {
            errors.reject("$.groupKeys", "INVALID_ARRAY", "groupKeys must be array");
            return;
        }

        for (int i = 0; i < groupKeys.size(); i++) {
            JsonNode item = groupKeys.get(i);

            String fieldKey = item.path("fieldKey").asText(null);
            SqlFieldRef field = resolveField(
                    registry,
                    fieldKey,
                    "$.groupKeys[" + i + "].fieldKey",
                    fields,
                    errors
            );

            if (item.has("value") && field != null) {
                fieldValueValidator.validateLiteral(
                        field.metadata(),
                        item.get("value").asText(),
                        "$.groupKeys[" + i + "].value",
                        errors
                );
            }
        }
    }

    private void validateFilterModel(
            JsonNode filterModel,
            BusinessMetadataRegistry registry,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        if (filterModel == null || filterModel.isMissingNode() || filterModel.isNull()) {
            return;
        }

        if (!filterModel.isObject()) {
            errors.reject("$.filterModel", "INVALID_OBJECT", "filterModel must be object");
            return;
        }

        Iterator<Map.Entry<String, JsonNode>> iterator = filterModel.fields();

        while (iterator.hasNext()) {
            Map.Entry<String, JsonNode> entry = iterator.next();

            String fieldKey = entry.getKey();
            SqlFieldRef field = resolveField(
                    registry,
                    fieldKey,
                    "$.filterModel." + fieldKey,
                    fields,
                    errors
            );

            if (field != null) {
                validateAgGridFilter(
                        field,
                        entry.getValue(),
                        "$.filterModel." + fieldKey,
                        errors
                );
            }
        }
    }

    private void validateAgGridFilter(
            SqlFieldRef field,
            JsonNode filterDef,
            String path,
            ValidationErrors errors
    ) {
        if (filterDef == null || filterDef.isMissingNode() || filterDef.isNull()) {
            return;
        }

        String filterType = filterDef.path("filterType").asText(null);

        validateFilterTypeMatchesField(field, filterType, path + ".filterType", errors);

        if (filterDef.has("operator")) {
            validateAgGridFilter(field, filterDef.path("condition1"), path + ".condition1", errors);
            validateAgGridFilter(field, filterDef.path("condition2"), path + ".condition2", errors);
            return;
        }

        if ("set".equalsIgnoreCase(filterType)) {
            validateSetFilter(field, filterDef, path, errors);
            return;
        }

        validateSingleCondition(field, filterDef, filterType, path, errors);
    }

    private void validateSingleCondition(
            SqlFieldRef field,
            JsonNode condition,
            String filterType,
            String path,
            ValidationErrors errors
    ) {
        String type = condition.path("type").asText("");

        switch (type) {
            case "equals", "notEqual", "lessThan", "lessThanOrEqual",
                 "greaterThan", "greaterThanOrEqual" -> {
                String value = extractFilterValue(condition, filterType, false);

                if (value == null) {
                    errors.reject(path, "FILTER_VALUE_REQUIRED", "Filter value is required");
                } else {
                    fieldValueValidator.validateLiteral(field.metadata(), value, path, errors);
                }
            }

            case "inRange" -> {
                String from = extractFilterValue(condition, filterType, false);
                String to = extractFilterValue(condition, filterType, true);

                fieldValueValidator.validateLiteral(field.metadata(), from, path + ".from", errors);
                fieldValueValidator.validateLiteral(field.metadata(), to, path + ".to", errors);
            }

            case "contains", "notContains", "startsWith", "endsWith" -> {
                if (!field.kind().isTextLike()) {
                    errors.reject(
                            path + ".type",
                            "INVALID_FILTER_OPERATION",
                            "Text operation '" + type + "' is not allowed for field type " + field.kind()
                    );
                }

                String value = condition.path("filter").asText(null);
                fieldValueValidator.validateLiteral(field.metadata(), value, path + ".filter", errors);
            }

            case "blank", "notBlank", "empty", "notEmpty" -> {
                // Значение не требуется.
            }

            default -> errors.reject(
                    path + ".type",
                    "UNKNOWN_FILTER_OPERATION",
                    "Unknown filter operation: " + type
            );
        }
    }

    private void validateSetFilter(
            SqlFieldRef field,
            JsonNode filterDef,
            String path,
            ValidationErrors errors
    ) {
        JsonNode values = filterDef.path("values");

        if (!values.isArray()) {
            errors.reject(path + ".values", "INVALID_VALUES", "set filter values must be array");
            return;
        }

        for (int i = 0; i < values.size(); i++) {
            if (!values.get(i).isNull()) {
                fieldValueValidator.validateLiteral(
                        field.metadata(),
                        values.get(i).asText(),
                        path + ".values[" + i + "]",
                        errors
                );
            }
        }
    }

    private void validateFilterTypeMatchesField(
            SqlFieldRef field,
            String filterType,
            String path,
            ValidationErrors errors
    ) {
        if (filterType == null || filterType.isBlank()) {
            return;
        }

        String normalized = filterType.toLowerCase(Locale.ROOT);

        switch (normalized) {
            case "number" -> {
                if (!field.kind().isNumeric()) {
                    errors.reject(path, "FILTER_TYPE_MISMATCH", "number filter is not allowed for " + field.kind());
                }
            }
            case "date" -> {
                if (!field.kind().isDateLike()) {
                    errors.reject(path, "FILTER_TYPE_MISMATCH", "date filter is not allowed for " + field.kind());
                }
            }
            case "text" -> {
                if (!field.kind().isTextLike()) {
                    errors.reject(path, "FILTER_TYPE_MISMATCH", "text filter is not allowed for " + field.kind());
                }
            }
            case "set" -> {
                // set допустим почти для всех типов, значения проверяются отдельно.
            }
            default -> errors.reject(path, "UNKNOWN_FILTER_TYPE", "Unknown filterType: " + filterType);
        }
    }

    private void validateGroupByIfPresent(
            JsonNode item,
            SqlFieldRef field,
            String path,
            ValidationErrors errors
    ) {
        if (field == null || !item.hasNonNull("groupBy")) {
            return;
        }

        String groupBy = item.get("groupBy").asText().toLowerCase(Locale.ROOT);

        if (!Set.of("year", "month", "day").contains(groupBy)) {
            errors.reject(
                path + ".groupBy",
                "INVALID_GROUP_BY",
                "groupBy must be one of year, month, day"
            );
            return;
        }

        if (!field.kind().isDateLike()) {
            errors.reject(
                path + ".groupBy",
                "GROUP_BY_REQUIRES_DATE",
                "date groupBy requires DATE/DATETIME field, but got " + field.kind()
            );
        }
    }

    private void validateAggFunc(
            SqlFieldRef field,
            String aggFunc,
            String path,
            ValidationErrors errors
    ) {
        if (aggFunc == null || aggFunc.isBlank()) {
            errors.reject(path, "AGG_FUNC_REQUIRED", "aggFunc is required");
            return;
        }

        String normalized = aggFunc.toLowerCase(Locale.ROOT);

        if (!AGG_FUNCS.contains(normalized)) {
            errors.reject(path, "INVALID_AGG_FUNC", "aggFunc must be one of " + AGG_FUNCS);
            return;
        }

        if (field == null) {
            return;
        }

        if (Set.of("sum", "avg").contains(normalized) && !field.kind().isNumeric()) {
            errors.reject(
                path,
                "AGG_FUNC_REQUIRES_NUMERIC",
                "Aggregation '" + normalized + "' requires numeric field, but got " + field.kind()
            );
        }
    }

    private SqlFieldRef resolveField(
            BusinessMetadataRegistry registry,
            String fieldKey,
            String path,
            Map<String, SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        if (fieldKey == null || fieldKey.isBlank()) {
            errors.reject(path, "FIELD_KEY_EMPTY", "fieldKey must not be empty");
            return null;
        }

        SqlFieldRef existing = fields.get(fieldKey);

        if (existing != null) {
            return existing;
        }

        FieldMetadata field;

        try {
            field = registry.findGlobalField(fieldKey).orElse(null);
        } catch (IllegalArgumentException e) {
            errors.reject(
                path,
                "AMBIGUOUS_FIELD",
                e.getMessage()
            );
            return null;
        }

        if (field == null) {
            errors.reject(
                path,
                "UNKNOWN_FIELD",
                "Unknown fieldKey '" + fieldKey + "' in global business metadata"
            );
            return null;
        }

        SqlFieldRef ref = new SqlFieldRef(
                fieldKey,
                field.jsonName(),
                field.kind(),
                field
        );

        fields.put(fieldKey, ref);

        return ref;
    }

    private String extractFilterValue(JsonNode condition, String filterType, boolean secondValue) {
        if ("date".equalsIgnoreCase(filterType)) {
            if (secondValue) {
                if (condition.hasNonNull("dateTo")) {
                    return condition.get("dateTo").asText();
                }

                if (condition.hasNonNull("filterTo")) {
                    return condition.get("filterTo").asText();
                }

                return null;
            }

            if (condition.hasNonNull("dateFrom")) {
                return condition.get("dateFrom").asText();
            }
        }

        String fieldName = secondValue ? "filterTo" : "filter";

        if (!condition.hasNonNull(fieldName)) {
            return null;
        }

        return condition.get(fieldName).asText();
    }
}
