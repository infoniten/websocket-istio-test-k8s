package com.pivotService.requestProcessing.processors.GetCurrentConfig;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.controller.sender.MessageSender;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.requestProcessing.processors.GetCurrentConfig.model.CurrentConfig;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import org.springframework.stereotype.Service;

@Service
public class GetCurrentConfigProcessor implements RequestProcessor {
    private final ObjectMapper objectMapper;
    private final MessageSender responseSender;
    private final SessionStorage sessionStorage;

    public GetCurrentConfigProcessor(ObjectMapper objectMapper, MessageSender responseSender, SessionStorage sessionStorage) {
        this.objectMapper = objectMapper;
        this.responseSender = responseSender;
        this.sessionStorage = sessionStorage;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers) {
        String requestId = request.get("data").get("requestId").asText();
        getCurrentConfig(requestId, headers.sessionId());
    }

    /**
     * Метод обработки входящего запроса на получение текущей конфигурации по сессии
     */
    private void getCurrentConfig(String requestId, String sessionId) {
        JsonNode config = findCurrentConfig(requestId, sessionId);

        try {
            if (config == null) {
                String errorResponseJson = objectMapper.writeValueAsString(String.format("Config for requestId %s not found", requestId));
                responseSender.sendToSession(sessionId, errorResponseJson);
            } else {
                String responseJson = objectMapper.writeValueAsString(new CurrentConfig(config));
                responseSender.sendToSession(sessionId, responseJson);
            }
        } catch (JsonProcessingException e) {
            // отправляем ошибку сериализации
            responseSender.sendToSession(sessionId, "Error on response serialization");
        }
    }

    private JsonNode findCurrentConfig(String requestId, String sessionId) {
        return sessionStorage.findCurrentConfig(requestId, sessionId);
    }
}
