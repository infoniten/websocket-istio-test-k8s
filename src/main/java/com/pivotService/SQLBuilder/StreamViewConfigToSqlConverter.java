package com.pivotService.SQLBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pivotService.SQLBuilder.SqlDialect;
import com.pivotService.SQLBuilder.validation.SqlFieldRef;
import com.pivotService.SQLBuilder.validation.ValidatedViewConfig;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class StreamViewConfigToSqlConverter {

    private final SqlDialect dialect;

    public StreamViewConfigToSqlConverter(SqlDialect dialect) { this.dialect = dialect; }

    public String convert(ValidatedViewConfig validated) {
        JsonNode config = validated.config();

        ArrayNode columns = getArrayNode(config, "columns");
        ArrayNode rowGroupColumns = getArrayNode(config, "rowGroupColumns");
        ArrayNode pivotColumns = getArrayNode(config, "pivotColumns");
        ArrayNode valueColumns = getArrayNode(config, "valueColumns");
        ArrayNode sortModel = getArrayNode(config, "sortModel");
        ArrayNode groupKeys = getArrayNode(config, "groupKeys");

        JsonNode filterModel = config.path("filterModel");

        int startRow = config.path("startRow").asInt(0);
        int endRow = config.path("endRow").asInt(100);

        columns = ensureIdColumn(columns);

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
                hasGrouping
        ));

        sql.append(" FROM ");
        sql.append(dialect.quoteIdentifier(validated.tableName()));

        FilterResult filterResult = buildFilters(
                validated,
                filterModel,
                groupKeys,
                rowGroupColumns,
                aggregationByField
        );

        if (!filterResult.whereClause.isEmpty()) {
            sql.append(" WHERE ").append(filterResult.whereClause);
        }

        if (!firstRowGroupColumns.isEmpty()) {
            String groupByClause = buildGroupByClause(validated, firstRowGroupColumns, hasGrouping);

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
                valueColumns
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

    // ===================== SELECT =====================

    private String buildSelectClause(
            ValidatedViewConfig validated,
            ArrayNode columns,
            ArrayNode firstRowGroupColumns,
            ArrayNode valueColumns,
            boolean hasGrouping
    ) {
        List<String> selectParts = new ArrayList<>();

        if (!firstRowGroupColumns.isEmpty()) {
            for (JsonNode groupColumn : firstRowGroupColumns) {
                selectParts.add(groupExpression(validated, groupColumn, true));
            }

            addAggregations(validated, selectParts, valueColumns);
            return String.join(", ", selectParts);
        }

        if (hasGrouping) {
            addColumnsToSelect(validated, selectParts, columns);
            return selectParts.isEmpty() ? "*" : String.join(", ", selectParts);
        }

        addColumnsToSelect(validated, selectParts, columns);

        return selectParts.isEmpty() ? "*" : String.join(", ", selectParts);
    }

    private void addColumnsToSelect(
            ValidatedViewConfig validated,
            List<String> selectParts,
            ArrayNode columns
    ) {
        if (columns == null || columns.isEmpty()) {
            selectParts.add("*");
            return;
        }

        for (JsonNode col : columns) {
            String fieldKey = getFieldKey(col);

            if (fieldKey == null) {
                continue;
            }

            SqlFieldRef field = validated.field(fieldKey);

            selectParts.add(
                columnExpression(field) +
                    " AS " +
                    dialect.quoteIdentifier(field.requestKey())
            );
        }
    }

    private void addAggregations(
            ValidatedViewConfig validated,
            List<String> selectParts,
            ArrayNode valueColumns
    ) {
        if (valueColumns == null || valueColumns.isEmpty()) {
            return;
        }

        for (JsonNode valueColumn : valueColumns) {
            String aggFunc = getAggFunc(valueColumn);
            String fieldKey = getFieldKey(valueColumn);

            if (fieldKey == null || aggFunc == null) {
                continue;
            }

            SqlFieldRef field = validated.field(fieldKey);

            String expression = dialect.aggregationExpression(
                    aggFunc,
                    columnExpression(field)
            );

            selectParts.add(expression + " AS " + dialect.quoteIdentifier(field.requestKey()));
        }
    }

    // ===================== GROUP BY =====================

    private String buildGroupByClause(
            ValidatedViewConfig validated,
            ArrayNode rowGroupColumns,
            boolean hasGrouping
    ) {
        if (!hasGrouping) {
            return "";
        }

        List<String> groupByParts = new ArrayList<>();

        for (JsonNode node : rowGroupColumns) {
            groupByParts.add(groupExpression(validated, node, false));
        }

        return String.join(", ", groupByParts);
    }

    private String groupExpression(
            ValidatedViewConfig validated,
            JsonNode node,
            boolean addAlias
    ) {
        String fieldKey = node.path("fieldKey").asText(null);

        if (fieldKey == null) {
            throw new IllegalArgumentException("group fieldKey is required");
        }

        SqlFieldRef field = validated.field(fieldKey);

        String expression = columnExpression(field);
        String groupBy = node.path("groupBy").asText(null);

        if (groupBy != null && !groupBy.isBlank()) {
            expression = dialect.dateGroupExpression(
                    expression,
                    groupBy,
                    field.kind()
            );
        }

        if (addAlias) {
            return expression + " AS " + dialect.quoteIdentifier(field.requestKey());
        }

        return expression;
    }

    // ===================== WHERE / HAVING =====================

    private FilterResult buildFilters(
            ValidatedViewConfig validated,
            JsonNode filterModel,
            ArrayNode groupKeys,
            ArrayNode rowGroupColumns,
            Map<String, String> aggregationByField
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

                SqlFieldRef field = validated.field(fieldKey);

                boolean isAggregated = aggregationByField.containsKey(fieldKey);

                String expression;

                if (isAggregated) {
                    expression = dialect.aggregationExpression(
                            aggregationByField.get(fieldKey),
                            columnExpression(field)
                    );
                } else {
                    expression = columnExpression(field);
                }

                String filterSql = buildFilterCondition(field, expression, filterDef);

                if (filterSql != null && !filterSql.isEmpty()) {
                    if (isAggregated) {
                        havingConditions.add(filterSql);
                    } else {
                        whereConditions.add(filterSql);
                    }
                }
            }
        }

        if (groupKeys != null && !groupKeys.isEmpty()) {
            Map<String, String> groupByByField = extractGroupByField(rowGroupColumns);

            for (JsonNode node : groupKeys) {
                if (!node.has("fieldKey") || !node.has("value")) {
                    continue;
                }

                String fieldKey = node.get("fieldKey").asText();
                String value = node.get("value").asText();

                SqlFieldRef field = validated.field(fieldKey);

                String expression = columnExpression(field);
                String literal;

                String groupBy = node.path("groupBy").asText(null);

                if (groupBy == null || groupBy.isBlank()) {
                    groupBy = groupByByField.get(fieldKey);
                }

                if (groupBy != null && !groupBy.isBlank()) {
                    expression = dialect.dateGroupExpression(
                            expression,
                            groupBy,
                            field.kind()
                    );

                    literal = dialect.dateGroupLiteral(value, groupBy);
                } else {
                    literal = dialect.literal(value, field.kind());
                }

                whereConditions.add(expression + " = " + literal);
            }
        }

        result.whereClause = String.join(" AND ", whereConditions);
        result.havingClause = String.join(" AND ", havingConditions);

        return result;
    }

    private String buildFilterCondition(
            SqlFieldRef field,
            String expression,
            JsonNode filterDef
    ) {
        if (filterDef == null || filterDef.isMissingNode()) {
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

            if (cond1 != null) {
                parts.add(cond1);
            }

            if (cond2 != null) {
                parts.add(cond2);
            }

            if (parts.isEmpty()) {
                return null;
            }

            if (parts.size() == 1) {
                return parts.get(0);
            }

            String sqlOperator = "OR".equalsIgnoreCase(operator) ? " OR " : " AND ";

            return "(" + String.join(sqlOperator, parts) + ")";
        }

        if ("set".equalsIgnoreCase(filterType)) {
            return buildSetFilter(field, expression, filterDef);
        }

        return buildSingleFilterCondition(field, expression, filterDef, filterType);
    }

    private String buildSingleFilterCondition(
            SqlFieldRef field,
            String expression,
            JsonNode condition,
            String filterType
    ) {
        if (condition == null || condition.isMissingNode()) {
            return null;
        }

        String type = condition.path("type").asText("");

        return switch (type) {
            case "equals" ->
                expression + " = " + literal(field, extractFilterValue(condition, filterType, false));
            case "notEqual" ->
                expression + " != " + literal(field, extractFilterValue(condition, filterType, false));
            case "contains" ->
                expression + " LIKE " + dialect.stringLiteral("%" + condition.path("filter").asText() + "%");
            case "notContains" ->
                expression + " NOT LIKE " + dialect.stringLiteral("%" + condition.path("filter").asText() + "%");
            case "startsWith" ->
                expression + " LIKE " + dialect.stringLiteral(condition.path("filter").asText() + "%");
            case "endsWith" ->
                expression + " LIKE " + dialect.stringLiteral("%" + condition.path("filter").asText());
            case "lessThan" ->
                expression + " < " + literal(field, extractFilterValue(condition, filterType, false));
            case "lessThanOrEqual" ->
                expression + " <= " + literal(field, extractFilterValue(condition, filterType, false));
            case "greaterThan" ->
                expression + " > " + literal(field, extractFilterValue(condition, filterType, false));
            case "greaterThanOrEqual" ->
                expression + " >= " + literal(field, extractFilterValue(condition, filterType, false));
            case "inRange" -> {
                String from = extractFilterValue(condition, filterType, false);
                String to = extractFilterValue(condition, filterType, true);
                yield expression + " BETWEEN " + literal(field, from) + " AND " + literal(field, to);
            }
            case "blank", "empty" ->
                "(" + expression + " IS NULL)";
            case "notBlank", "notEmpty" ->
                "(" + expression + " IS NOT NULL)";
            default -> {
                if (condition.has("filter")) {
                    yield expression + " = " + literal(field, extractFilterValue(condition, filterType, false));
                }
                yield null;
            }
        };
    }

    private String buildSetFilter(
            SqlFieldRef field,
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
            if (value.isNull()) {
                hasNull = true;
            } else {
                joiner.add(dialect.literal(value.asText(), field.kind()));
            }
        }

        if (hasNull && joiner.length() > 0) {
            return "(" + expression + " IN (" + joiner + ") OR " + expression + " IS NULL)";
        }

        if (hasNull) {
            return expression + " IS NULL";
        }

        return expression + " IN (" + joiner + ")";
    }

    // ===================== ORDER BY =====================

    private String buildOrderByClause(
            ValidatedViewConfig validated,
            ArrayNode sortModel,
            Set<String> actualGroupByFields,
            ArrayNode valueColumns
    ) {
        if (sortModel == null || sortModel.isEmpty()) {
            return "";
        }

        Set<String> valueFields = valueColumns != null
                ? valueColumns.findValuesAsText("fieldKey").stream().collect(Collectors.toSet())
                : Set.of();

        List<String> orderParts = new ArrayList<>();

        for (JsonNode sortItem : sortModel) {
            String colId = sortItem.path("colId").asText(null);
            String sort = sortItem.path("sort").asText("asc");

            if (colId == null || colId.isBlank()) {
                continue;
            }

            if (!isAllowedOrderBy(colId, actualGroupByFields, valueFields)) {
                continue;
            }

            SqlFieldRef field = validated.field(colId);

            String expression;

            if (actualGroupByFields.contains(colId) || valueFields.contains(colId)) {
                expression = dialect.quoteIdentifier(field.requestKey());
            } else {
                expression = columnExpression(field);
            }

            orderParts.add(expression + " " + ("desc".equalsIgnoreCase(sort) ? "DESC" : "ASC"));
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

    // ===================== Helpers =====================

    //TODO: тут поменял field.columnName() на field.requestKey() чтобы соответствовать таблице в БД
    private String columnExpression(SqlFieldRef field) { return dialect.quoteIdentifier(field.requestKey()); }
    private String literal(SqlFieldRef field, String value) { return dialect.literal(value, field.kind()); }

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

    private Map<String, String> extractAggregationByField(ArrayNode valueColumns) {
        Map<String, String> result = new HashMap<>();

        if (valueColumns == null) {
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

    private Map<String, String> extractGroupByField(ArrayNode rowGroupColumns) {
        Map<String, String> result = new HashMap<>();

        if (rowGroupColumns == null) {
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

    private ArrayNode ensureIdColumn(ArrayNode columns) {
        ArrayNode result = columns;

        if (result == null) {
            result = JsonNodeFactory.instance.arrayNode();
        }

        boolean hasId = false;

        for (JsonNode col : result) {
            if ("id".equals(col.path("fieldKey").asText(null))) {
                hasId = true;
                break;
            }
        }

        if (!hasId) {
            var idCol = JsonNodeFactory.instance.objectNode();
            idCol.put("fieldKey", "id");
            result.add(idCol);
        }

        return result;
    }

    private ArrayNode cleanGroupColumns(ArrayNode rowGroupColumns, ArrayNode groupKeys) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();

        if (rowGroupColumns == null) {
            return result;
        }

        Set<String> rowGroupFieldKeys = extractFieldKeySet(rowGroupColumns);
        Set<String> groupKeySet = extractFieldKeySet(groupKeys);

        rowGroupFieldKeys.removeAll(groupKeySet);

        for (JsonNode column : rowGroupColumns) {
            String fieldKey = column.path("fieldKey").asText(null);

            if (fieldKey != null && rowGroupFieldKeys.contains(fieldKey)) {
                result.add(column);
            }
        }

        return result;
    }

    private ArrayNode firstGroupLevel(ArrayNode cleanGroupColumns, ArrayNode pivotColumns) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();

        if (cleanGroupColumns != null && !cleanGroupColumns.isEmpty()) {
            result.add(cleanGroupColumns.get(0));
        }

        if (pivotColumns != null && !pivotColumns.isEmpty()) {
            result.addAll(pivotColumns);
        }

        return result;
    }

    private Set<String> extractFieldKeySet(ArrayNode arrayNode) {
        Set<String> result = new HashSet<>();

        if (arrayNode == null) {
            return result;
        }

        for (JsonNode node : arrayNode) {
            JsonNode field = node.get("fieldKey");

            if (field != null) {
                result.add(field.asText());
            }
        }

        return result;
    }

    private String getFieldKey(JsonNode column) {
        return column != null ? column.path("fieldKey").asText(null) : null;
    }

    private String getAggFunc(JsonNode column) {
        if (column == null) {
            return null;
        }

        String aggFunc = column.path("aggFunc").asText(null);

        if (aggFunc == null) {
            return null;
        }

        return switch (aggFunc.toLowerCase(Locale.ROOT)) {
            case "sum", "avg", "min", "max", "count", "unique_count" -> aggFunc.toLowerCase(Locale.ROOT);
            default -> null;
        };
    }

    private ArrayNode getArrayNode(JsonNode parent, String fieldName) {
        JsonNode node = parent.path(fieldName);
        return node.isArray() ? (ArrayNode) node : null;
    }

    private static class FilterResult {
        String whereClause = "";
        String havingClause = "";
    }
}
