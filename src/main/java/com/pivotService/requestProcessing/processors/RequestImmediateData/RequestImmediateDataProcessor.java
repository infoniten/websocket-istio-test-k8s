package com.pivotService.requestProcessing.processors.RequestImmediateData;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.controller.sender.MessageSender;
import com.pivotService.requestProcessing.RequestProcessor;
import com.pivotService.requestProcessing.model.RequestHeader;
import com.pivotService.resultBroker.clickHouse.ClickHouseService;
import com.pivotService.resultBroker.response.model.GroupedResponse;
import com.pivotService.resultBroker.response.model.GroupedResponseItem;
import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.resultBroker.service.ResponseFactory;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
public class RequestImmediateDataProcessor implements RequestProcessor {
    private final ClickHouseService clickHouseService;
    private final ResponseFactory responseFactory;
    private final ObjectMapper objectMapper;
    private final MessageSender responseSender;

    public RequestImmediateDataProcessor(ClickHouseService clickHouseService,
                                         ResponseFactory responseFactory,
                                         ObjectMapper objectMapper,
                                         MessageSender responseSender) {
        this.clickHouseService = clickHouseService;
        this.responseFactory = responseFactory;
        this.objectMapper = objectMapper;
        this.responseSender = responseSender;
    }

    @Override
    public void process(SqlQueryBuilder sqlQueryBuilder, JsonNode request, RequestHeader headers) {
        log.info("@uses RequestImmediateDataProcessor");
        immediateData(sqlQueryBuilder, request, headers.sessionId());
    }

    /**
     * Метод обработки немедленного однократного запроса данных, запрос не добавляется в подписки
     */
    public void immediateData(SqlQueryBuilder sqlQueryBuilder, JsonNode data, String sessionId) {
        // 1. Глубокая копия для нормализации
        JsonNode subscribeConfig = data.deepCopy();

        String sql = sqlQueryBuilder.buildQuery(subscribeConfig);
        System.out.println("SQL : " + sql);
        String requestId = data.get("requestId").asText();
        SessionRequest sessionRequest = new SessionRequest(sessionId, requestId, data, sql);
        List<GroupedResponseItem> items = new ArrayList<>();
        try {
            QueryData queryData = clickHouseService.executeAndExtract(sql);
            QueryResponse qr = responseFactory.buildResponse(queryData, sessionRequest);
            items.add(GroupedResponseItem.builder()
                    .requestId(sessionRequest.requestId())
                    .rows(qr.getRows())
                    .totalCount(qr.getTotalCount())
                    .columnDefs(qr.getColumnDefs())
                    .build());
        } catch (Exception e) {
            log.error("Error executing SQL for group {}: {}", requestId, e.getMessage());
            items.add(GroupedResponseItem.builder()
                    .requestId(requestId)
                    .rows(Collections.emptyList())
                    .totalCount(0)
                    .build());
        }

        // Отправляем сгруппированный ответ клиенту
        GroupedResponse groupedResponse = GroupedResponse.builder()
                .type("ReceiveData")
                .success(true)
                .data(items)
                .build();
        try {
            String json = objectMapper.writeValueAsString(groupedResponse);
            responseSender.sendToSession(sessionId, json);
        } catch (JsonProcessingException e) {
            log.error("Error serializing grouped response for client {}", sessionId, e);
        }
    }
}
