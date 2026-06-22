package com.pivotService.SQLBuilder;

import com.fasterxml.jackson.databind.JsonNode;

public interface SqlQueryBuilder {
    String buildQuery(JsonNode subscribeConfig);
}
