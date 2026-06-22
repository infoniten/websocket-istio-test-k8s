package com.pivotService.resultBroker.response.responseFactory;

import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import org.springframework.stereotype.Component;

@Component
public interface QueryResponseFactory {

    boolean supports(SessionRequest sessionRequest);

    /**
     * Создаёт QueryResponse из уже прочитанных данных и конфигурации клиента.
     */
    QueryResponse create(QueryData data, SessionRequest sessionRequest);
}
