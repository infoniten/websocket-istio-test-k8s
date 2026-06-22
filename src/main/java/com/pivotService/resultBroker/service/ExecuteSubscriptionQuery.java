package com.pivotService.resultBroker.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.controller.sender.MessageSender;
import com.pivotService.resultBroker.clickHouse.ClickHouseService;
import com.pivotService.resultBroker.response.model.GroupedResponse;
import com.pivotService.resultBroker.response.model.GroupedResponseItem;
import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ExecuteSubscriptionQuery {

    private final SessionStorage sessionStorage;
    private final ObjectMapper objectMapper;
    private final MessageSender responseSender;
    private final ClickHouseService clickHouseService;
    private final ResponseFactory responseFactory;

    public ExecuteSubscriptionQuery(SessionStorage sessionStorage,
                                     ObjectMapper objectMapper,
                                     MessageSender responseSender,
                                     ClickHouseService clickHouseService,
                                     ResponseFactory responseFactory) {
        this.sessionStorage = sessionStorage;
        this.objectMapper = objectMapper;
        this.responseSender = responseSender;
        this.clickHouseService = clickHouseService;
        this.responseFactory = responseFactory;
    }

    @Scheduled(fixedRateString = "${app.clickhouse-scheduled-rate-millis}")
    private void executeSubscriptionQuery() {
        for (Map<Integer, Map<String, SessionRequest>> sessions : sessionStorage.getClientSubscription().values()) {
            for (Map<String, SessionRequest> viewGroups : sessions.values()) {
                List<GroupedResponseItem> items = new ArrayList<>();
                String clientId = "";

                for (SessionRequest req : viewGroups.values()) {
                    if (clientId.isEmpty()) {
                        clientId = req.clientId();
                    }

                    try {
                        QueryData queryData = clickHouseService.executeAndExtract(req.sql());
                        QueryResponse qr = responseFactory.buildResponse(queryData, req);
                        items.add(GroupedResponseItem.builder()
                                .requestId(req.requestId())
                                .rows(qr.getRows())
                                .totalCount(qr.getTotalCount())
                                .columnDefs(qr.getColumnDefs())
                                .build());
                    } catch (Exception e) {
                        log.error("Error executing SQL for group {}: {}", req.requestId(), e.getMessage());
                        items.add(GroupedResponseItem.builder()
                                .requestId(req.requestId())
                                .rows(List.of())
                                .totalCount(0)
                                .build());
                    }
                }

                // Отправляем сгруппированный ответ клиенту
                GroupedResponse groupedResponse = GroupedResponse.builder()
                        .type("ReceiveData")
                        .success(true)
                        .data(items)
                        .build();
                try {
                    String json = objectMapper.writeValueAsString(groupedResponse);
                    responseSender.sendToSession(clientId, json);
                } catch (JsonProcessingException e) {
                    log.error("Error serializing grouped response for client {}", clientId, e);
                }
            }
        }
    }
}
