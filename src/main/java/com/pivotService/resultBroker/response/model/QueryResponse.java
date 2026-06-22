package com.pivotService.resultBroker.response.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QueryResponse {
    private String type;
    private boolean success;
    private String error;
    private List<Map<String, Object>> rows;
    private int totalCount;
    private String requestId;
    private List<PivotColumnDefs> columnDefs;
}
