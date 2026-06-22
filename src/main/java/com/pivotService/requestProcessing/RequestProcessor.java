package com.pivotService.requestProcessing;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.requestProcessing.model.RequestHeader;

public interface RequestProcessor {
    void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers);
}
