package com.pivotService.resultBroker.response.responseFactory;

import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.response.model.QueryResponse;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(100)
public class SimpleQueryResponseFactory extends AbstractQueryResponseFactory {

    @Override
    public boolean supports(SessionRequest sessionRequest) { return true; }

    @Override
    public QueryResponse create(QueryData data, SessionRequest sessionRequest) {
        return QueryResponse.builder()
                .rows(data.rows())
                .success(true)
                .totalCount(extractTotalCount(data, data.rows().size()))
                .build();
    }
}
