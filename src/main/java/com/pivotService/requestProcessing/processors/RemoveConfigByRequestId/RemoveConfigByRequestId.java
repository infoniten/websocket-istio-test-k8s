package com.pivotService.requestProcessing.processors.RemoveConfigByRequestId;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import org.springframework.stereotype.Service;

@Service
public class RemoveConfigByRequestId implements RequestProcessor {
    private final SessionStorage sessionStorage;

    public RemoveConfigByRequestId(SessionStorage sessionStorage) {
        this.sessionStorage = sessionStorage;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers) {
        //TODO: Возможно здесь ошибка, на одной вьюхе может несколько запросов,
        // этот метод скорее всего удаляет конкретный конфиг на вьюхе, тогда поле должно быть названо по другому
        // например requestId а не "viewId", нужно уточнить этот момент
        // также нужно ID вьюхи с которой мы удаляем конфигурацию
        Integer viewId = request.get("data").get("viewId").intValue();
        String requestId = request.get("data").get("requestId").asText();
        removeConfigByRequestId(headers.sessionId(), viewId, requestId);
    }

    public void removeConfigByRequestId(String sessionId, Integer viewId, String requestId) {
        sessionStorage.removeRequestById(sessionId, viewId, requestId);
    }
}
