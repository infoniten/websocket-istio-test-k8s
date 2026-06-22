package com.pivotService.resultBroker.response.responseFactory;

import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class QueryResponseFactoryDispatcher {

    private final List<QueryResponseFactory> factories;

    @Autowired
    public QueryResponseFactoryDispatcher(List<QueryResponseFactory> factories) {
        this.factories = factories;
        factories.forEach(f -> log.error("  {}", f.getClass().getSimpleName()));
    }

    /**
     * Выбирает подходящую фабрику по конфигу подписчика
     * и создаёт QueryResponse из уже прочитанных данных.
     */
    public QueryResponse createQueryResponse(QueryData data, SessionRequest sessionRequest) {
        for (QueryResponseFactory factory : factories) {
            if (factory.supports(sessionRequest)) {
                log.debug("Using factory {} for request {}",
                        factory.getClass().getSimpleName(), sessionRequest.requestId());
                return factory.create(data, sessionRequest);
            }
        }

        throw new IllegalStateException(
                "No QueryResponseFactory found for request: " + sessionRequest.requestId());
    }
}
