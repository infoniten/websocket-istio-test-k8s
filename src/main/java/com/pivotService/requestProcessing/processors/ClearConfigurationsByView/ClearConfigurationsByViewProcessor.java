package com.pivotService.requestProcessing.processors.ClearConfigurationsByView;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import org.springframework.stereotype.Service;

@Service
public class ClearConfigurationsByViewProcessor implements RequestProcessor {
    private final SessionStorage sessionStorage;

    public ClearConfigurationsByViewProcessor(SessionStorage sessionStorage) {
        this.sessionStorage = sessionStorage;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers) {
        Integer viewId = request.get("data").get("viewId").intValue();
        clearConfigurationByView(headers.sessionId(), viewId);
    }

    private void clearConfigurationByView(String sessionId, Integer viewId) {
        sessionStorage.clearConfigurationByView(sessionId, viewId);
    }
}
