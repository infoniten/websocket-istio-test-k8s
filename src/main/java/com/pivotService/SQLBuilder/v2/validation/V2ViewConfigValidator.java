package com.pivotService.SQLBuilder.v2.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pivotService.SQLBuilder.v2.livebook.V2ClickHouseColumnInfo;
import com.pivotService.SQLBuilder.v2.livebook.V2LiveBookSchema;
import com.pivotService.SQLBuilder.v2.livebook.V2LiveBookSchemaService;
import com.pivotService.SQLBuilder.v2.livebook.V2ResolvedLiveBookField;
import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;
import com.pivotService.metadata.dto.BusinessField;
import com.pivotService.validation.FieldValueValidator;
import com.pivotService.validation.ValidationError;
import com.pivotService.validation.ValidationErrors;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class V2ViewConfigValidator {

    private static final Set<String> AGG_FUNCS =
            Set.of("sum", "avg", "min", "max", "count", "unique_count");

    private static final Set<String> SORT_DIRECTIONS =
            Set.of("asc", "desc");

    private final V2LiveBookSchemaService schemaService;
    private final FieldValueValidator fieldValueValidator;

    public V2ViewConfigValidator(
            V2LiveBookSchemaService schemaService,
            FieldValueValidator fieldValueValidator
    ) {
        this.schemaService = schemaService;
        this.fieldValueValidator = fieldValueValidator;
    }

    public V2ValidatedViewConfig validate(JsonNode requestOrConfig) {
        JsonNode config = unwrapData(requestOrConfig);

        ValidationErrors errors = new ValidationErrors();

        if (config == null || !config.isObject()) {
            errors.reject("$", "INVALID_CONFIG", "v2 config data must be JSON object");
            errors.throwIfAny();
        }

        V2LiveBookSchema schema;

        try {
            schema = schemaService.resolveSchema(config);
        } catch (Exception e) {
            errors.reject("$.liveBook", "LIVEBOOK_SCHEMA_ERROR", e.getMessage());
            errors.throwIfAny();
            return null;
        }

        Map<String, V2SqlFieldRef> fields = new LinkedHashMap<>();

        validatePaging(config, errors);

        ensureEntityIdColumnPresent(config, schema);

        validateFieldArray(config, "columns", schema, fields, errors);
        validateFieldArray(config, "rowGroupColumns", schema, fields, errors);
        validateFieldArray(config, "pivotColumns", schema, fields, errors);

        validateValueColumns(config, schema, fields, errors);
        validateSortModel(config, schema, fields, errors);
        validateGroupKeys(config, schema, fields, errors);
        validateFilterModel(config.path("filterModel"), schema, fields, errors);

        addTechnicalIdField(fields, schema);

        System.out.println("Error count: " + errors.list().size());
        for (ValidationError validationError : errors.list()) {
            System.out.println("Validation Errors: " + validationError.message());
        }

        System.out.println("Error size: " + errors.list().size());
        for (ValidationError error : errors.list()) {
            System.out.println("Error Message: " + error.message());
        }

        errors.throwIfAny();

        return new V2ValidatedViewConfig(
                config,
                schema,
                fields
        );
    }

    private JsonNode unwrapData(JsonNode requestOrConfig) {
        if (requestOrConfig != null
                && requestOrConfig.has("data")
                && requestOrConfig.get("data").isObject()) {
            return requestOrConfig.get("data");
        }

        return requestOrConfig;
    }

    private void validatePaging(JsonNode config, ValidationErrors errors) {
        int startRow = config.path("startRow").asInt(0);
        int endRow = config.path("endRow").asInt(1000);

        if (startRow < 0) {
            errors.reject("$.startRow", "INVALID_START_ROW", "startRow must be >= 0");
        }

        if (endRow < startRow) {
            errors.reject("$.endRow", "INVALID_END_ROW", "endRow must be >= startRow");
        }
    }

    private void validateFieldArray(
            JsonNode config,
            String arrayName,
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fields,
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

            V2SqlFieldRef field = resolveField(
                    schema,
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
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fields,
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

            V2SqlFieldRef field = resolveField(
                    schema,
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
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fields,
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
                    schema,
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
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fields,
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

            V2SqlFieldRef field = resolveField(
                    schema,
                    fieldKey,
                    "$.groupKeys[" + i + "].fieldKey",
                    fields,
                    errors
            );

            if (field != null && item.has("value")) {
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
            V2LiveBookSchema schema,
            Map<String, V2SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        if (filterModel == null || filterModel.isMissingNode() || filterModel.isNull()) {
            return;
        }

        if (!filterModel.isObject()) {
            errors.reject("$.filterModel", "INVALID_OBJECT", "filterModel must be object");
            return;
        }

        filterModel.fields().forEachRemaining(entry -> {
            String fieldKey = entry.getKey();

            V2SqlFieldRef field = resolveField(
                    schema,
                    fieldKey,
                    "$.filterModel." + fieldKey,
                    fields,
                    errors
            );

            if (field != null) {
                validateFilterValueIfPossible(
                        field,
                        entry.getValue(),
                        "$.filterModel." + fieldKey,
                        errors
                );
            }
        });
    }

    private void validateFilterValueIfPossible(
            V2SqlFieldRef field,
            JsonNode filterDef,
            String path,
            ValidationErrors errors
    ) {
        if (filterDef == null || filterDef.isMissingNode() || filterDef.isNull()) {
            return;
        }

        if (filterDef.has("operator")) {
            validateFilterValueIfPossible(field, filterDef.path("condition1"), path + ".condition1", errors);
            validateFilterValueIfPossible(field, filterDef.path("condition2"), path + ".condition2", errors);
            return;
        }

        String type = filterDef.path("type").asText("");
        String filterType = filterDef.path("filterType").asText("");

        if ("set".equalsIgnoreCase(filterType)) {
            JsonNode values = filterDef.path("values");

            if (values.isArray()) {
                for (int j = 0; j < values.size(); j++) {
                    if (!values.get(j).isNull()) {
                        fieldValueValidator.validateLiteral(
                                field.metadata(),
                                values.get(j).asText(),
                                path + ".values[" + j + "]",
                                errors
                        );
                    }
                }
            }

            return;
        }

        switch (type) {
            case "equals", "notEqual", "lessThan", "lessThanOrEqual",
                 "greaterThan", "greaterThanOrEqual" -> {
                String value = extractFilterValue(filterDef, filterType, false);

                if (value != null) {
                    fieldValueValidator.validateLiteral(field.metadata(), value, path, errors);
                }
            }

            case "inRange" -> {
                String from = extractFilterValue(filterDef, filterType, false);
                String to = extractFilterValue(filterDef, filterType, true);

                if (from != null) {
                    fieldValueValidator.validateLiteral(field.metadata(), from, path + ".from", errors);
                }

                if (to != null) {
                    fieldValueValidator.validateLiteral(field.metadata(), to, path + ".to", errors);
                }
            }

            case "contains", "notContains", "startsWith", "endsWith" -> {
                if (!field.kind().isTextLike()) {
                    errors.reject(
                            path + ".type",
                            "INVALID_FILTER_OPERATION",
                            "Text filter operation is not allowed for field type " + field.kind()
                    );
                }

                String value = filterDef.path("filter").asText(null);

                if (value != null) {
                    fieldValueValidator.validateLiteral(field.metadata(), value, path + ".filter", errors);
                }
            }

            case "blank", "notBlank", "empty", "notEmpty", "" -> {
                // value not required
            }

            default -> errors.reject(
                    path + ".type",
                    "UNKNOWN_FILTER_OPERATION",
                    "Unknown filter operation: " + type
            );
        }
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

    private V2SqlFieldRef resolveField(
            V2LiveBookSchema schema,
            String fieldKey,
            String path,
            Map<String, V2SqlFieldRef> fields,
            ValidationErrors errors
    ) {
        if (fieldKey == null || fieldKey.isBlank()) {
            errors.reject(path, "FIELD_KEY_EMPTY", "fieldKey must not be empty");
            return null;
        }

        V2SqlFieldRef existing = fields.get(fieldKey);

        if (existing != null) {
            return existing;
        }

        if (isTechnicalIdField(fieldKey)) {
            V2SqlFieldRef idRef = technicalIdRef();
            fields.put(fieldKey, idRef);
            return idRef;
        }

        V2ResolvedLiveBookField liveBookField =
                schema.findField(fieldKey).orElse(null);

        if (liveBookField == null) {
            errors.reject(
                    path,
                    "UNKNOWN_LIVEBOOK_FIELD",
                    "Unknown fieldKey '" + fieldKey + "' for LiveBook '" +
                            schema.liveBookName() + "'. v2/config expects full field path from LiveBook.fields."
            );
            return null;
        }

        V2ClickHouseColumnInfo physicalColumn =
                schema.findPhysicalColumn(liveBookField.columnName()).orElse(null);

        if (physicalColumn == null) {
            errors.reject(
                    path,
                    "UNKNOWN_PHYSICAL_COLUMN",
                    "Column '" + liveBookField.columnName() +
                            "' was not found in ClickHouse table '" +
                            schema.tableName() + "'"
            );
            return null;
        }

        boolean array = physicalColumn.array();

        String arrayGroup = array
                ? resolveArrayGroup(liveBookField)
                : null;

        V2SqlFieldRef ref = new V2SqlFieldRef(
                fieldKey,
                liveBookField.columnName(),
                liveBookField.alias(),
                liveBookField.kind(),
                liveBookField.fieldMetadata(),
                physicalColumn.type(),
                array,
                arrayGroup
        );

        fields.put(fieldKey, ref);

        return ref;
    }

    private boolean isTechnicalIdField(String fieldKey) {
        return "id".equalsIgnoreCase(fieldKey)
                || "entity.id".equalsIgnoreCase(fieldKey);
    }

    private String resolveArrayGroup(V2ResolvedLiveBookField field) {
        String columnName = field.columnName();

        int dotIndex = columnName.indexOf('.');

        if (dotIndex > 0) {
            return columnName.substring(0, dotIndex);
        }

        if (field.jsonPath() != null && !field.jsonPath().isEmpty()) {
            return field.jsonPath().get(0);
        }

        return columnName;
    }

    private void addTechnicalIdField(
            Map<String, V2SqlFieldRef> fields,
            V2LiveBookSchema schema
    ) {
        boolean alreadyHasIdColumn = fields.values().stream()
                .anyMatch(field -> "id".equals(field.columnName()));

        if (alreadyHasIdColumn) {
            return;
        }

        fields.put("id", technicalIdRef());
    }

    private V2SqlFieldRef technicalIdRef() {
        BusinessField idField = new BusinessField(
                "id",
                "LONG",
                "id",
                List.of()
        );

        FieldMetadata metadata = new FieldMetadata(
                "Entity",
                idField,
                FieldKind.LONG
        );

        return new V2SqlFieldRef(
                "Entity.id",
                "id",
                "id",
                FieldKind.LONG,
                metadata,
                "Nullable(Int64)",
                false,
                null
        );
    }

    private void validateGroupByIfPresent(
            JsonNode item,
            V2SqlFieldRef field,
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
                    "Date groupBy requires date-like field, but got " + field.kind()
            );
        }
    }

    private void validateAggFunc(
            V2SqlFieldRef field,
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

    private void ensureEntityIdColumnPresent(JsonNode config, V2LiveBookSchema schema) {
        if (schema.findField("entity.id").isEmpty()) {
            return;
        }

        JsonNode columns = config.path("columns");

        if (columns.isArray()) {
            for (JsonNode col : columns) {
                String fk = col.path("fieldKey").asText(null);
                if ("entity.id".equalsIgnoreCase(fk)) {
                    return;
                }
            }
        }

        if (config.isObject()) {
            ObjectNode obj = (ObjectNode) config;
            ArrayNode colsArray = obj.withArray("columns");
            ObjectNode newCol = colsArray.addObject();
            newCol.put("fieldKey", "Entity.Id");
        }
    }
}
