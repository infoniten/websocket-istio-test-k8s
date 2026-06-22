package com.pivotService.requestProcessing.processors.ClearAllConfigurations;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import org.springframework.stereotype.Service;

@Service
public class ClearAllConfigurationsProcessor implements RequestProcessor {
    private final SessionStorage sessionStorage;

    public ClearAllConfigurationsProcessor(SessionStorage sessionStorage) {
        this.sessionStorage = sessionStorage;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers) {
        clearAllConfigurations(headers.sessionId());
    }

    private void clearAllConfigurations(String sessionId) {
        sessionStorage.clearAllConfigurationsBySessionId(sessionId);
    }
}
