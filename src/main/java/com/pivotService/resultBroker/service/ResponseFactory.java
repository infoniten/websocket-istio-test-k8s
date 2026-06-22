package com.pivotService.resultBroker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.controller.sender.MessageSender;
import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.resultBroker.response.responseFactory.QueryResponseFactoryDispatcher;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ResponseFactory {
    private final QueryResponseFactoryDispatcher responseFactoryDispatcher;

    public ResponseFactory(QueryResponseFactoryDispatcher responseFactoryDispatcher, MessageSender responseSender, ObjectMapper objectMapper) {
        this.responseFactoryDispatcher = responseFactoryDispatcher;
    }

    public QueryResponse buildResponse(QueryData queryData, SessionRequest sessionRequest) {
        QueryResponse response = responseFactoryDispatcher
                .createQueryResponse(queryData, sessionRequest);
        response.setType("ReceiveData");
        return response;
    }
}
