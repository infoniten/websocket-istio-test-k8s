package com.pivotService.requestProcessing;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class RequestProcessDispatcher {
    private final Map<String, RequestProcessor> processors;
    private final SqlQueryBuilder sqlQueryBuilder;

    public RequestProcessDispatcher(Map<String, RequestProcessor> processors,
                                     @Qualifier("V1SqlQueryBuilder") SqlQueryBuilder sqlQueryBuilder) {
        this.processors = processors;
        this.sqlQueryBuilder = sqlQueryBuilder;
    }

    public void dispatchClientRequest(JsonNode request, SimpMessageHeaderAccessor headerAccessor) {
        //TODO: добавить проверку на наличие поля и что оно не пустое
        String type = request.get("type").asText();

        processors.get(type).process(sqlQueryBuilder, request, new RequestHeader(headerAccessor.getSessionId()));
    }
}
