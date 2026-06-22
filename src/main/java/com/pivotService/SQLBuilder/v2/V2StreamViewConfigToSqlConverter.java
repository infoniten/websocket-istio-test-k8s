package com.pivotService.SQLBuilder.v2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pivotService.SQLBuilder.v2.dialect.V2ClickHouseDialect;
import com.pivotService.SQLBuilder.v2.validation.V2SqlFieldRef;
import com.pivotService.SQLBuilder.v2.validation.V2ValidatedViewConfig;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class V2StreamViewConfigToSqlConverter {

    //TODO: Добавить тест с кодов фронт присылает поля в таком виде: ExportForConfig.Trade.notionalCurrency.code
    // мы в классе V2ViewConfigValidator.java при поиске полей ищем в маке через fieldKey.toLowerCase
    // в самой маке из класса V2LiveBookSchema название ключей тоже в LowerCase

    private static final String TOTAL_COUNT_ALIAS = "totalCount";
    private static final String ARRAY_INDEX_ALIAS = "__arrayIndex";

    private final V2ClickHouseDialect dialect;

    public V2StreamViewConfigToSqlConverter(V2ClickHouseDialect dialect) { this.dialect = dialect; }

    public String convert(V2ValidatedViewConfig validated) {
        if (validated == null) {
            throw new IllegalArgumentException("Validated config cannot be null");
        }

        JsonNode config = validated.config();

        if (config == null || !config.isObject()) {
            throw new IllegalArgumentException("Config must be JSON object");
        }

        SqlContext sqlContext = buildSqlContext(validated, config);

        ArrayNode columns = getArrayNode(config, "columns");
        ArrayNode rowGroupColumns = getArrayNode(config, "rowGroupColumns");
        ArrayNode pivotColumns = getArrayNode(config, "pivotColumns");
        ArrayNode valueColumns = getArrayNode(config, "valueColumns");
        ArrayNode sortModel = getArrayNode(config, "sortModel");
        ArrayNode groupKeys = getArrayNode(config, "groupKeys");

        JsonNode filterModel = config.path("filterModel");

        int startRow = config.path("startRow").asInt(0);
        int endRow = config.path("endRow").asInt(100);

        columns = ensureIdColumn(validated, columns);

        Map<String, String> aggregationByField = extractAggregationByField(valueColumns);

        boolean hasGrouping = rowGroupColumns != null && !rowGroupColumns.isEmpty();

        ArrayNode cleanGroupColumns = cleanGroupColumns(rowGroupColumns, groupKeys);
        ArrayNode firstRowGroupColumns = firstGroupLevel(cleanGroupColumns, pivotColumns);

        Set<String> actualGroupByFields = extractFieldKeySet(firstRowGroupColumns);

        StringBuilder sql = new StringBuilder();

        sql.append("SELECT ");
        sql.append(buildSelectClause(
                validated,
                columns,
                firstRowGroupColumns,
                valueColumns,
                hasGrouping,
                sqlContext
        ));

        sql.append(" FROM ");
        sql.append(dialect.quoteTable(validated.tableName()));
        sql.append(" FINAL ");

        if (sqlContext.arrayJoin()) {
            sql.append(buildArrayJoinClause(sqlContext));
        }

        FilterResult filterResult = buildFilters(
                validated,
                filterModel,
                groupKeys,
                rowGroupColumns,
                aggregationByField,
                sqlContext
        );

        if (!filterResult.whereClause.isEmpty()) {
            sql.append(" WHERE ").append(filterResult.whereClause);
        }

        if (!firstRowGroupColumns.isEmpty()) {
            String groupByClause = buildGroupByClause(
                    validated,
                    firstRowGroupColumns,
                    hasGrouping,
                    sqlContext
            );

            if (!groupByClause.isEmpty()) {
                sql.append(" GROUP BY ").append(groupByClause);
            }
        }

        if (!filterResult.havingClause.isEmpty()) {
            sql.append(" HAVING ").append(filterResult.havingClause);
        }

        String orderByClause = buildOrderByClause(
                validated,
                sortModel,
                actualGroupByFields,
                valueColumns,
                sqlContext
        );

        if (!orderByClause.isEmpty()) {
            sql.append(" ORDER BY ").append(orderByClause);
        }

        int limit = endRow - startRow;

        if (limit > 0) {
            sql.append(" LIMIT ").append(limit);
        }

        if (startRow > 0) {
            sql.append(" OFFSET ").append(startRow);
        }

        return sql.toString();
    }

    // =====================================================
    // SELECT
    // =====================================================

    private String buildSelectClause(
            V2ValidatedViewConfig validated,
            ArrayNode columns,
            ArrayNode firstRowGroupColumns,
            ArrayNode valueColumns,
            boolean hasGrouping,
            SqlContext context
    ) {
        List<String> selectParts = new ArrayList<>();
        Set<String> addedAliases = new LinkedHashSet<>();

        selectParts.add(
                "count(*) OVER () AS " + dialect.quoteIdentifier(TOTAL_COUNT_ALIAS)
        );

        boolean sqlHasGroupBy = firstRowGroupColumns != null && !firstRowGroupColumns.isEmpty();

        if (context.arrayJoin() && !sqlHasGroupBy) {
            selectParts.add(
                    dialect.quoteIdentifier(ARRAY_INDEX_ALIAS)
                            + " AS " +
                            dialect.quoteIdentifier(ARRAY_INDEX_ALIAS)
            );
        }

        if (sqlHasGroupBy) {
            // Добавляем колонки группировки
            for (JsonNode groupColumn : firstRowGroupColumns) {
                String fieldKey = getFieldKey(groupColumn);
                if (fieldKey != null) {
                    addedAliases.add(fieldKey);
                }
                selectParts.add(groupExpression(validated, groupColumn, true, context));
            }

            // Добавляем агрегации
            addAggregations(validated, selectParts, valueColumns, context, addedAliases);

            // Добавляем обычные колонки, которые ещё не были добавлены через группировку/агрегацию
            addColumnsToSelect(validated, selectParts, columns, context, addedAliases);

            return selectParts.isEmpty() ? "*" : String.join(", ", selectParts);
        }

        // Без группировки — просто добавляем все запрошенные колонки
        addColumnsToSelect(validated, selectParts, columns, context, addedAliases);

        return selectParts.isEmpty() ? "*" : String.join(", ", selectParts);
    }

    private void addColumnsToSelect(
            V2ValidatedViewConfig validated,
            List<String> selectParts,
            ArrayNode columns,
            SqlContext context,
            Set<String> addedAliases
    ) {
        if (columns == null || columns.isEmpty()) {
            if (addedAliases.isEmpty()) {
                selectParts.add("*");
            }
            return;
        }

        for (JsonNode columnNode : columns) {
            String fieldKey = getFieldKey(columnNode);

            if (fieldKey == null || fieldKey.isBlank()) {
                continue;
            }

            // Дедупликация по requestKey (он же используется как SQL alias)
            V2SqlFieldRef field = validated.field(fieldKey);
            String key = field.requestKey();

            if (!addedAliases.add(key)) {
                continue;
            }

            selectParts.add(
                    fieldExpression(field, context) +
                            " AS " +
                            aliasExpression(field)
            );
        }
    }

    private void addAggregations(
            V2ValidatedViewConfig validated,
            List<String> selectParts,
            ArrayNode valueColumns,
            SqlContext context,
            Set<String> addedAliases
    ) {
        if (valueColumns == null || valueColumns.isEmpty()) {
            return;
        }

        for (JsonNode valueColumn : valueColumns) {
            String fieldKey = getFieldKey(valueColumn);
            String aggFunc = getAggFunc(valueColumn);

            if (fieldKey == null || aggFunc == null) {
                continue;
            }

            V2SqlFieldRef field = validated.field(fieldKey);
            String key = field.requestKey();

            if (!addedAliases.add(key)) {
                continue;
            }

            String expression = dialect.aggregationExpression(
                    aggFunc,
                    fieldExpression(field, context)
            );

            selectParts.add(expression + " AS " + aliasExpression(field));
        }
    }

    // =====================================================
    // WHERE / HAVING
    // =====================================================

    private FilterResult buildFilters(
            V2ValidatedViewConfig validated,
            JsonNode filterModel,
            ArrayNode groupKeys,
            ArrayNode rowGroupColumns,
            Map<String, String> aggregationByField,
            SqlContext context
    ) {
        FilterResult result = new FilterResult();

        List<String> whereConditions = new ArrayList<>();
        List<String> havingConditions = new ArrayList<>();

        if (filterModel != null && !filterModel.isMissingNode() && filterModel.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = filterModel.fields();

            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();

                String fieldKey = entry.getKey();
                JsonNode filterDef = entry.getValue();

                V2SqlFieldRef field = validated.field(fieldKey);

                boolean isAggregated = aggregationByField.containsKey(fieldKey);

                String expression;

                if (isAggregated) {
                    expression = dialect.aggregationExpression(
                            aggregationByField.get(fieldKey),
                            fieldExpression(field, context)
                    );
                } else {
                    expression = fieldExpression(field, context);
                }

                String filterSql = buildFilterCondition(
                        field,
                        expression,
                        filterDef
                );

                if (filterSql == null || filterSql.isBlank()) {
                    continue;
                }

                if (isAggregated) {
                    havingConditions.add(filterSql);
                } else {
                    whereConditions.add(filterSql);
                }
            }
        }

        addGroupKeyConditions(
                validated,
                groupKeys,
                rowGroupColumns,
                whereConditions,
                context
        );

        result.whereClause = String.join(" AND ", whereConditions);
        result.havingClause = String.join(" AND ", havingConditions);

        return result;
    }

    private void addGroupKeyConditions(
            V2ValidatedViewConfig validated,
            ArrayNode groupKeys,
            ArrayNode rowGroupColumns,
            List<String> whereConditions,
            SqlContext context
    ) {
        if (groupKeys == null || groupKeys.isEmpty()) {
            return;
        }

        Map<String, String> groupByByField = extractGroupByByField(rowGroupColumns);

        for (JsonNode node : groupKeys) {
            if (!node.hasNonNull("fieldKey") || !node.has("value")) {
                continue;
            }

            String fieldKey = node.get("fieldKey").asText();
            JsonNode valueNode = node.get("value");

            V2SqlFieldRef field = validated.field(fieldKey);

            String expression = fieldExpression(field, context);

            String groupBy = node.path("groupBy").asText(null);

            if (groupBy == null || groupBy.isBlank()) {
                groupBy = groupByByField.get(fieldKey);
            }

            String literal;

            if (groupBy != null && !groupBy.isBlank()) {
                expression = dialect.dateGroupExpression(
                        expression,
                        groupBy,
                        field.kind()
                );

                literal = dialect.dateGroupLiteral(
                        valueNode.asText(),
                        groupBy
                );
            } else {
                literal = dialect.literal(
                        valueNode.isNull() ? null : valueNode.asText(),
                        field.kind()
                );
            }

            whereConditions.add(expression + " = " + literal);
        }
    }

    private String buildFilterCondition(
            V2SqlFieldRef field,
            String expression,
            JsonNode filterDef
    ) {
        if (filterDef == null || filterDef.isMissingNode() || filterDef.isNull()) {
            return null;
        }

        String filterType = filterDef.path("filterType").asText("");

        if (filterDef.has("operator")) {
            String operator = filterDef.path("operator").asText("AND");

            String cond1 = buildSingleFilterCondition(
                    field,
                    expression,
                    filterDef.get("condition1"),
                    filterType
            );

            String cond2 = buildSingleFilterCondition(
                    field,
                    expression,
                    filterDef.get("condition2"),
                    filterType
            );

            List<String> parts = new ArrayList<>();

            if (cond1 != null && !cond1.isBlank()) {
                parts.add(cond1);
            }

            if (cond2 != null && !cond2.isBlank()) {
                parts.add(cond2);
            }

            if (parts.isEmpty()) {
                return null;
            }

            if (parts.size() == 1) {
                return parts.get(0);
            }

            String sqlOperator = "OR".equalsIgnoreCase(operator)
                    ? " OR "
                    : " AND ";

            return "(" + String.join(sqlOperator, parts) + ")";
        }

        if ("set".equalsIgnoreCase(filterType)) {
            return buildSetFilter(field, expression, filterDef);
        }

        return buildSingleFilterCondition(
                field,
                expression,
                filterDef,
                filterType
        );
    }

    private String buildSingleFilterCondition(
            V2SqlFieldRef field,
            String expression,
            JsonNode condition,
            String filterType
    ) {
        if (condition == null || condition.isMissingNode() || condition.isNull()) {
            return null;
        }

        String type = condition.path("type").asText("");

        return switch (type) {
            case "equals" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " = " + literal(field, value);
            }

            case "notEqual" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " != " + literal(field, value);
            }

            case "contains" -> expression +
                    " LIKE " +
                    dialect.stringLiteral("%" + condition.path("filter").asText("") + "%");

            case "notContains" -> expression +
                    " NOT LIKE " +
                    dialect.stringLiteral("%" + condition.path("filter").asText("") + "%");

            case "startsWith" -> expression +
                    " LIKE " +
                    dialect.stringLiteral(condition.path("filter").asText("") + "%");

            case "endsWith" -> expression +
                    " LIKE " +
                    dialect.stringLiteral("%" + condition.path("filter").asText(""));

            case "lessThan" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " < " + literal(field, value);
            }

            case "lessThanOrEqual" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " <= " + literal(field, value);
            }

            case "greaterThan" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " > " + literal(field, value);
            }

            case "greaterThanOrEqual" -> {
                String value = extractFilterValue(condition, filterType, false);
                yield value == null
                    ? null
                    : expression + " >= " + literal(field, value);
            }

            case "inRange" -> {
                String from = extractFilterValue(condition, filterType, false);
                String to = extractFilterValue(condition, filterType, true);

                if (from == null || to == null) {
                    yield null;
                }

                yield expression +
                        " BETWEEN " +
                        literal(field, from) +
                        " AND " +
                        literal(field, to);
            }

            case "blank", "empty" -> "(" + expression + " IS NULL)";

            case "notBlank", "notEmpty" -> "(" + expression + " IS NOT NULL)";

            default -> {
                if (condition.has("filter")) {
                    String value = extractFilterValue(condition, filterType, false);

                    yield value == null
                        ? null
                        : expression + " = " + literal(field, value);
                }

                yield null;
            }
        };
    }

    private String buildSetFilter(
            V2SqlFieldRef field,
            String expression,
            JsonNode filterDef
    ) {
        JsonNode values = filterDef.path("values");

        if (!values.isArray() || values.isEmpty()) {
            return expression + " IN (NULL)";
        }

        StringJoiner joiner = new StringJoiner(", ");
        boolean hasNull = false;

        for (JsonNode value : values) {
            if (value == null || value.isNull()) {
                hasNull = true;
            } else {
                joiner.add(dialect.literal(value.asText(), field.kind()));
            }
        }

        if (hasNull && joiner.length() > 0) {
            return "(" +
                    expression +
                    " IN (" +
                    joiner +
                    ") OR " +
                    expression +
                    " IS NULL)";
        }

        if (hasNull) {
            return expression + " IS NULL";
        }

        return expression + " IN (" + joiner + ")";
    }

    // =====================================================
    // GROUP BY
    // =====================================================

    private String buildGroupByClause(
            V2ValidatedViewConfig validated,
            ArrayNode rowGroupColumns,
            boolean hasGrouping,
            SqlContext context
    ) {
        if (!hasGrouping) {
            return "";
        }

        if (rowGroupColumns == null || rowGroupColumns.isEmpty()) {
            return "";
        }

        List<String> groupByParts = new ArrayList<>();

        for (JsonNode node : rowGroupColumns) {
            groupByParts.add(groupExpression(validated, node, false, context));
        }

        return String.join(", ", groupByParts);
    }

    private String groupExpression(
            V2ValidatedViewConfig validated,
            JsonNode node,
            boolean addAlias,
            SqlContext context
    ) {
        String fieldKey = node.path("fieldKey").asText(null);

        if (fieldKey == null || fieldKey.isBlank()) {
            throw new IllegalArgumentException("group fieldKey is required");
        }

        V2SqlFieldRef field = validated.field(fieldKey);

        String expression = fieldExpression(field, context);

        String groupBy = node.path("groupBy").asText(null);

        if (groupBy != null && !groupBy.isBlank()) {
            expression = dialect.dateGroupExpression(
                    expression,
                    groupBy,
                    field.kind()
            );
        }

        if (addAlias) {
            return expression + " AS " + aliasExpression(field);
        }

        return expression;
    }

    // =====================================================
    // ORDER BY
    // =====================================================

    private String buildOrderByClause(
            V2ValidatedViewConfig validated,
            ArrayNode sortModel,
            Set<String> actualGroupByFields,
            ArrayNode valueColumns,
            SqlContext context
    ) {
        if (sortModel == null || sortModel.isEmpty()) {
            return "";
        }

        Set<String> valueFields = valueColumns != null
                ? valueColumns.findValuesAsText("fieldKey")
                    .stream()
                    .collect(Collectors.toCollection(LinkedHashSet::new))
                : Set.of();

        List<String> orderParts = new ArrayList<>();

        for (JsonNode sortItem : sortModel) {
            String colId = sortItem.path("colId").asText(null);

            if (colId == null || colId.isBlank()) {
                continue;
            }

            if (!isAllowedOrderBy(colId, actualGroupByFields, valueFields)) {
                continue;
            }

            V2SqlFieldRef field = validated.field(colId);

            String sort = sortItem.path("sort").asText("asc");

            String expression;

            if (actualGroupByFields.contains(colId) || valueFields.contains(colId)) {
                expression = aliasExpression(field);
            } else {
                expression = fieldExpression(field, context);
            }

            orderParts.add(
                    expression +
                            ("desc".equalsIgnoreCase(sort) ? " DESC" : " ASC")
            );
        }

        return String.join(", ", orderParts);
    }

    private boolean isAllowedOrderBy(
            String colId,
            Set<String> groupByFields,
            Set<String> valueFields
    ) {
        if (groupByFields.isEmpty() && valueFields.isEmpty()) {
            return true;
        }

        return groupByFields.contains(colId) || valueFields.contains(colId);
    }

    // =====================================================
    // Expressions
    // =====================================================

    private String columnExpression(V2SqlFieldRef field) { return dialect.quoteColumn(field.columnName()); }

    private String aliasExpression(V2SqlFieldRef field) { return dialect.quoteIdentifier(field.requestKey()); }

    private String literal(V2SqlFieldRef field, String value) { return dialect.literal(value, field.kind()); }

    private String fieldExpression(
            V2SqlFieldRef field,
            SqlContext context
    ) {
        if (context.arrayJoin() && field.array()) {
            String alias = context.arrayAlias(field);

            if (alias == null || alias.isBlank()) {
                throw new IllegalStateException(
                        "Array alias was not generated for field: " + field.requestKey()
                );
            }

            return dialect.quoteIdentifier(alias);
        }

        return dialect.quoteColumn(field.columnName());
    }

    // =====================================================
    // Array preparation
    // =====================================================

    private ArrayNode ensureIdColumn(
            V2ValidatedViewConfig validated,
            ArrayNode columns
    ) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();

        boolean hasPhysicalIdColumn = false;

        if (columns != null) {
            for (JsonNode column : columns) {
                result.add(column.deepCopy());

                String fieldKey = getFieldKey(column);

                if (fieldKey == null || fieldKey.isBlank()) {
                    continue;
                }

                V2SqlFieldRef field = validated.field(fieldKey);

                if ("id".equals(field.columnName())) {
                    hasPhysicalIdColumn = true;
                }
            }
        }

        if (!hasPhysicalIdColumn) {
            var idColumn = JsonNodeFactory.instance.objectNode();
            idColumn.put("fieldKey", "id");
            result.add(idColumn);
        }

        return result;
    }

    private ArrayNode cleanGroupColumns(
            ArrayNode rowGroupColumns,
            ArrayNode groupKeys
    ) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();

        if (rowGroupColumns == null || rowGroupColumns.isEmpty()) {
            return result;
        }

        Set<String> rowGroupFieldKeys = extractFieldKeySet(rowGroupColumns);
        Set<String> groupKeySet = extractFieldKeySet(groupKeys);

        rowGroupFieldKeys.removeAll(groupKeySet);

        for (JsonNode column : rowGroupColumns) {
            String fieldKey = getFieldKey(column);

            if (fieldKey != null && rowGroupFieldKeys.contains(fieldKey)) {
                result.add(column.deepCopy());
            }
        }

        return result;
    }

    private ArrayNode firstGroupLevel(
            ArrayNode cleanGroupColumns,
            ArrayNode pivotColumns
    ) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();

        // Включаем все оставшиеся rowGroupColumns (после очистки от groupKeys)
        if (cleanGroupColumns != null && !cleanGroupColumns.isEmpty()) {
            for (JsonNode groupColumn : cleanGroupColumns) {
                result.add(groupColumn.deepCopy());
            }
        }

        if (pivotColumns != null && !pivotColumns.isEmpty()) {
            for (JsonNode pivotColumn : pivotColumns) {
                result.add(pivotColumn.deepCopy());
            }
        }

        return result;
    }

    // =====================================================
    // Extractors
    // =====================================================

    private Map<String, String> extractAggregationByField(ArrayNode valueColumns) {
        Map<String, String> result = new LinkedHashMap<>();

        if (valueColumns == null || valueColumns.isEmpty()) {
            return result;
        }

        for (JsonNode valueColumn : valueColumns) {
            String fieldKey = getFieldKey(valueColumn);
            String aggFunc = getAggFunc(valueColumn);

            if (fieldKey != null && aggFunc != null) {
                result.put(fieldKey, aggFunc);
            }
        }

        return result;
    }

    private Map<String, String> extractGroupByByField(ArrayNode rowGroupColumns) {
        Map<String, String> result = new LinkedHashMap<>();

        if (rowGroupColumns == null || rowGroupColumns.isEmpty()) {
            return result;
        }

        for (JsonNode node : rowGroupColumns) {
            String fieldKey = node.path("fieldKey").asText(null);
            String groupBy = node.path("groupBy").asText(null);

            if (fieldKey != null && groupBy != null && !groupBy.isBlank()) {
                result.put(fieldKey, groupBy);
            }
        }

        return result;
    }

    private Set<String> extractFieldKeySet(ArrayNode arrayNode) {
        Set<String> result = new LinkedHashSet<>();

        if (arrayNode == null || arrayNode.isEmpty()) {
            return result;
        }

        for (JsonNode node : arrayNode) {
            String fieldKey = getFieldKey(node);

            if (fieldKey != null && !fieldKey.isBlank()) {
                result.add(fieldKey);
            }
        }

        return result;
    }

    private String extractFilterValue(
            JsonNode condition,
            String filterType,
            boolean secondValue
    ) {
        if (condition == null || condition.isMissingNode() || condition.isNull()) {
            return null;
        }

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

    private String getFieldKey(JsonNode column) {
        if (column == null || column.isMissingNode() || column.isNull()) {
            return null;
        }

        return column.path("fieldKey").asText(null);
    }

    private String getAggFunc(JsonNode column) {
        if (column == null || column.isMissingNode() || column.isNull()) {
            return null;
        }

        String aggFunc = column.path("aggFunc").asText(null);

        if (aggFunc == null || aggFunc.isBlank()) {
            return null;
        }

        return switch (aggFunc.toLowerCase(Locale.ROOT)) {
            case "sum", "avg", "min", "max", "count", "unique_count" -> aggFunc.toLowerCase(Locale.ROOT);
            default -> null;
        };
    }

    private ArrayNode getArrayNode(JsonNode parent, String fieldName) {
        if (parent == null || parent.isMissingNode() || parent.isNull()) {
            return null;
        }

        JsonNode node = parent.path(fieldName);

        return node.isArray() ? (ArrayNode) node : null;
    }

    // =====================================================
    // Array JOIN support
    // =====================================================

    private SqlContext buildSqlContext(
            V2ValidatedViewConfig validated,
            JsonNode config
    ) {
        Set<String> requestedFieldKeys = collectAllFieldKeys(config);

        Map<String, V2SqlFieldRef> arrayFieldsByColumn = new LinkedHashMap<>();

        for (String fieldKey : requestedFieldKeys) {
            if (fieldKey == null || fieldKey.isBlank()) {
                continue;
            }

            V2SqlFieldRef field = validated.field(fieldKey);

            if (field.array()) {
                arrayFieldsByColumn.putIfAbsent(field.columnName(), field);
            }
        }

        if (arrayFieldsByColumn.isEmpty()) {
            return SqlContext.flat();
        }

        Set<String> arrayGroups = arrayFieldsByColumn.values()
                .stream()
                .map(V2SqlFieldRef::arrayGroup)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (arrayGroups.size() > 1) {
            throw new IllegalArgumentException(
                    "Query contains array fields from different array groups: " + arrayGroups +
                            ". This is not supported by simple ARRAY JOIN mode."
            );
        }

        String arrayGroup = arrayGroups.iterator().next();

        Map<String, String> aliases = new LinkedHashMap<>();

        for (V2SqlFieldRef field : arrayFieldsByColumn.values()) {
            aliases.put(
                    field.columnName(),
                    internalArrayAlias(field.columnName(), aliases)
            );
        }

        String primaryArrayColumn = arrayFieldsByColumn.values()
                .iterator()
                .next()
                .columnName();

        return new SqlContext(
                true,
                arrayGroup,
                primaryArrayColumn,
                aliases
        );
    }

    private String buildArrayJoinClause(SqlContext context) {
        if (!context.arrayJoin()) {
            return "";
        }

        StringJoiner joiner = new StringJoiner(", ");

        joiner.add(
                "arrayEnumerate(" +
                        dialect.quoteColumn(context.primaryArrayColumn()) +
                        ") AS " +
                        dialect.quoteIdentifier(ARRAY_INDEX_ALIAS)
        );

        for (Map.Entry<String, String> entry : context.arrayAliasByColumn().entrySet()) {
            String columnName = entry.getKey();
            String alias = entry.getValue();

            joiner.add(
                    dialect.quoteColumn(columnName) +
                            " AS " +
                            dialect.quoteIdentifier(alias)
            );
        }

        return " ARRAY JOIN " + joiner;
    }

    private Set<String> collectAllFieldKeys(JsonNode config) {
        Set<String> result = new LinkedHashSet<>();

        addFieldKeys(config.path("columns"), result);
        addFieldKeys(config.path("rowGroupColumns"), result);
        addFieldKeys(config.path("pivotColumns"), result);
        addFieldKeys(config.path("valueColumns"), result);
        addFieldKeys(config.path("groupKeys"), result);

        JsonNode sortModel = config.path("sortModel");

        if (sortModel.isArray()) {
            for (JsonNode sortItem : sortModel) {
                String colId = sortItem.path("colId").asText(null);

                if (colId != null && !colId.isBlank()) {
                    result.add(colId);
                }
            }
        }

        JsonNode filterModel = config.path("filterModel");

        if (filterModel != null && filterModel.isObject()) {
            filterModel.fieldNames().forEachRemaining(result::add);
        }

        return result;
    }

    private void addFieldKeys(JsonNode arrayNode, Set<String> result) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return;
        }

        for (JsonNode node : arrayNode) {
            String fieldKey = node.path("fieldKey").asText(null);

            if (fieldKey != null && !fieldKey.isBlank()) {
                result.add(fieldKey);
            }
        }
    }

    private String internalArrayAlias(
            String columnName,
            Map<String, String> existingAliases
    ) {
        String base = "__aj_" + columnName.replaceAll("[^A-Za-z0-9_]", "_");

        String alias = base;
        int index = 2;

        while (existingAliases.containsValue(alias)) {
            alias = base + "_" + index;
            index++;
        }

        return alias;
    }

    // =====================================================
    // Inner types
    // =====================================================

    private static class FilterResult {
        private String whereClause = "";
        private String havingClause = "";
    }

    private record SqlContext(
            boolean arrayJoin,
            String arrayGroup,
            String primaryArrayColumn,
            Map<String, String> arrayAliasByColumn
    ) {
        static SqlContext flat() {
            return new SqlContext(
                    false,
                    null,
                    null,
                    Map.of()
            );
        }

        String arrayAlias(V2SqlFieldRef field) { return arrayAliasByColumn.get(field.columnName()); }
    }
}
