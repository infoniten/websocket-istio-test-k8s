package com.pivotService.SQLBuilder.v2;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.SqlQueryBuilder;
import com.pivotService.SQLBuilder.v2.validation.V2ValidatedViewConfig;
import com.pivotService.SQLBuilder.v2.validation.V2ViewConfigValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service("V2SqlQueryBuilder")
public class V2SqlQueryBuilder implements SqlQueryBuilder {

    private final V2ViewConfigValidator validator;
    private final V2StreamViewConfigToSqlConverter converter;

    public V2SqlQueryBuilder(
            V2ViewConfigValidator validator,
            V2StreamViewConfigToSqlConverter converter
    ) {
        this.validator = validator;
        this.converter = converter;
    }

    @Override
    public String buildQuery(JsonNode requestOrConfig) {
        V2ValidatedViewConfig validated = validator.validate(requestOrConfig);

        String sql = converter.convert(validated);
        System.out.println("SQL Query : " + sql);

        log.info("Generated v2 SQL: {}", sql);

        return sql;
    }
}
