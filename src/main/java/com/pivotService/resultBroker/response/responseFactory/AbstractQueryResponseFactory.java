package com.pivotService.resultBroker.response.responseFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;

import java.util.*;

public abstract class AbstractQueryResponseFactory implements QueryResponseFactory {

    protected static final String TOTAL_COUNT_COLUMN = "totalCount";
    protected static final String ARRAY_INDEX_COLUMN = "__arrayIndex";
    protected static final String ENTITY_ID_COLUMN = "Entity.id";

    protected List<String> extractFieldKeys(JsonNode arrayNode) {
        List<String> keys = new ArrayList<>();
        if (arrayNode != null && arrayNode.isArray()) {
            for (JsonNode node : arrayNode) {
                keys.add(node.get("fieldKey").asText());
            }
        }
        return keys;
    }

    protected Object buildGroupId(List<String> groupFieldKeys, Map<String, Object> row, JsonNode groupKeys) {
        StringBuilder builder = new StringBuilder("group");

        Set<String> setGroupKeys = (groupKeys != null && groupKeys.isArray())
                ? extractFieldKeySet((ArrayNode) groupKeys)
                : Collections.emptySet();

        if (groupKeys != null && groupKeys.isArray() && groupKeys.size() > 0) {
            for (JsonNode element : groupKeys) {
                String fieldKey = element.get("fieldKey").asText();
                String value = element.get("value").asText();
                builder.append("-").append(fieldKey).append("-").append(value);
            }
        }

        for (String groupFieldKey : groupFieldKeys) {
            if (!setGroupKeys.contains(groupFieldKey) && row.containsKey(groupFieldKey)) {
                Object rawValue = row.get(groupFieldKey);
                String rowValue = (rawValue != null) ? rawValue.toString() : "";
                builder.append("-").append(groupFieldKey).append("-").append(rowValue);
                break;
            }
        }

        return builder.toString();
    }

    protected int extractTotalCount(QueryData data, int fallback) {
        if (data == null || data.rows() == null || data.rows().isEmpty()) {
            return fallback;
        }

        Object raw = data.rows().get(0).get(TOTAL_COUNT_COLUMN);

        if (raw == null) {
            return fallback;
        }

        if (raw instanceof Number number) {
            return number.intValue();
        }

        try {
            return Integer.parseInt(raw.toString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    protected List<Map<String, Object>> normalizeRows(QueryData data) {
        List<Map<String, Object>> result = new ArrayList<>();

        if (data == null || data.rows() == null) {
            return result;
        }

        for (Map<String, Object> row : data.rows()) {
            Map<String, Object> normalized = new LinkedHashMap<>(row);

            Object arrayIndex = normalized.remove(ARRAY_INDEX_COLUMN);

            normalized.remove(TOTAL_COUNT_COLUMN);

            if (arrayIndex != null) {
                synthesizeEntityId(normalized, arrayIndex);
            }

            result.add(normalized);
        }

        return result;
    }

    private void synthesizeEntityId(Map<String, Object> row, Object arrayIndex) {
        String entityIdKey = findKeyIgnoreCase(row, ENTITY_ID_COLUMN);

        if (entityIdKey == null) {
            entityIdKey = findKeyIgnoreCase(row, "id");
        }

        if (entityIdKey == null) {
            return;
        }

        Object entityId = row.get(entityIdKey);

        if (entityId == null) {
            return;
        }

        row.put(entityIdKey, entityId + "_" + normalizeArrayIndex(arrayIndex));
    }

    private String normalizeArrayIndex(Object arrayIndex) {
        if (arrayIndex instanceof Number number) {
            return String.valueOf(number.longValue());
        }

        return arrayIndex.toString();
    }

    private String findKeyIgnoreCase(Map<String, Object> row, String expected) {
        for (String key : row.keySet()) {
            if (expected.equalsIgnoreCase(key)) {
                return key;
            }
        }

        return null;
    }

    protected Set<String> extractFieldKeySet(ArrayNode arrayNode) {
        Set<String> result = new HashSet<>();
        for (JsonNode node : arrayNode) {
            JsonNode field = node.get("fieldKey");
            if (field != null) {
                result.add(field.asText());
            }
        }

        return result;
    }
}
