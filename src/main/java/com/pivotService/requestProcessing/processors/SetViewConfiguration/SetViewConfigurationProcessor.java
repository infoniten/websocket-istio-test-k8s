package com.pivotService.requestProcessing.processors.SetViewConfiguration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pivotService.controller.sender.MessageSender;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.requestProcessing.processors.RequestImmediateData.RequestImmediateDataProcessor;
import com.pivotService.requestProcessing.processors.SetViewConfiguration.model.ConfigurationUpdatedEvent;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import com.pivotService.validation.RequestValidationException;
import com.pivotService.validation.ValidationError;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service("SetViewConfiguration")
public class SetViewConfigurationProcessor implements RequestProcessor {
    private final SessionStorage sessionStorage;
    private final MessageSender responseSender;
    private final RequestImmediateDataProcessor requestImmediateDataProcessor;

    public SetViewConfigurationProcessor(SessionStorage sessionStorage,
                                          MessageSender responseSender,
                                          RequestImmediateDataProcessor requestImmediateDataProcessor) {
        this.sessionStorage = sessionStorage;
        this.responseSender = responseSender;
        this.requestImmediateDataProcessor = requestImmediateDataProcessor;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader requestHeader) {
        addSubscription(sqlQueryBuilder, request.get("data"), requestHeader);
    }

    private void addSubscription(SqlQueryBuilder sqlQueryBuilder, JsonNode rawData, RequestHeader requestHeader) {
        // Создаем изменяемую копию исходного узла
        ObjectNode data = rawData.deepCopy();

        // Меняем только нужные поля
        data.put("LiveBookId", 344);
        data.put("LiveBookName", "Livebook344");

        ConfigurationUpdatedEvent event;
        try {
            // 1. Глубокая копия для нормализации
            JsonNode subscribeConfig = data.deepCopy();

            // 2. pivotMode-логика (как раньше)
            if (data.get("pivotMode").asBoolean()) {
                ((ArrayNode) subscribeConfig.get("rowGroupColumns"))
                        .addAll((ArrayNode) subscribeConfig.get("pivotColumns"));
            }

            // 3. Конвертация в SQL (работает с snake_case)
            String sql = sqlQueryBuilder.buildQuery(subscribeConfig);

            // 5. Подписка с расширенным SessionRequest
            String requestId = subscribeConfig.get("requestId").asText();
            Integer viewId = extractFirstNumber(requestId);

            sessionStorage.addSessionRequest(
                    requestHeader.sessionId(),
                    viewId,
                    new SessionRequest(requestHeader.sessionId(), requestId, subscribeConfig, sql));

            // Если дошли до этого места, то значит запрос верный
            event = new ConfigurationUpdatedEvent(
                    true,
                    subscribeConfig,
                    Instant.now().toString(),
                    null
            );

            responseSender.sendToSession(requestHeader.sessionId(), event);
            immediateData(sqlQueryBuilder, data, requestHeader);
        } catch (RequestValidationException e) {
            StringBuilder errorMessage = new StringBuilder();
            for (ValidationError error : e.getErrors()) {
                errorMessage.append(error.toString()).append("\n");
            }

            event = new ConfigurationUpdatedEvent(
                    false,
                    null,
                    Instant.now().toString(),
                    errorMessage.toString()
            );

            responseSender.sendToSession(requestHeader.sessionId(), event);
        }
    }

    private void immediateData(SqlQueryBuilder sqlQueryBuilder, JsonNode data, RequestHeader headers) {
        requestImmediateDataProcessor.process(sqlQueryBuilder, data, headers);
    }

    public static Integer extractFirstNumber(String input) {
        if (input == null || input.isEmpty()) {
            return null;
        }

        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\d+");
        java.util.regex.Matcher matcher = pattern.matcher(input);

        if (matcher.find()) {
            return Integer.parseInt(matcher.group());
        }

        return null;
    }
}
