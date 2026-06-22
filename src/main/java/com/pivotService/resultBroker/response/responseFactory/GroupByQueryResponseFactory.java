package com.pivotService.resultBroker.response.responseFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Order(2)
public class GroupByQueryResponseFactory extends AbstractQueryResponseFactory {

    @Override
    public boolean supports(SessionRequest sessionRequest) {
        JsonNode config = sessionRequest.config();
        JsonNode rowGroupColumns = config.get("rowGroupColumns");
        return rowGroupColumns != null && !rowGroupColumns.isEmpty();
    }

    @Override
    public QueryResponse create(QueryData data, SessionRequest sessionRequest) {
        JsonNode config = sessionRequest.config();
        JsonNode groupKeys = config.get("groupKeys");
        int groupKeysSize = (groupKeys != null) ? groupKeys.size() : 0;
        List<String> groupFieldKeys = extractFieldKeys(config.get("rowGroupColumns"));

        List<Map<String, Object>> sourceRows = normalizeRows(data);

        List<Map<String, Object>> modifiedRows = new ArrayList<>();

        for (Map<String, Object> row : sourceRows) {
            Map<String, Object> modifiedRow = new LinkedHashMap<>(row);

            if (groupKeysSize < groupFieldKeys.size() || groupKeysSize == 0) {
                modifiedRow.put("groupId", buildGroupId(groupFieldKeys, row, groupKeys));
            }

            if (groupKeys != null) {
                for (JsonNode key : groupKeys) {
                    modifiedRow.put(key.get("fieldKey").asText(), key.get("value").asText());
                }
            }

            modifiedRows.add(modifiedRow);
        }

        return QueryResponse.builder()
                .rows(modifiedRows)
                .success(true)
                .totalCount(extractTotalCount(data, modifiedRows.size()))
                .build();
    }
}
