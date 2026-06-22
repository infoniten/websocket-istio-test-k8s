package com.pivotService.SQLBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.validation.ValidatedViewConfig;
import com.pivotService.SQLBuilder.validation.ViewConfigValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service("V1SqlQueryBuilder")
public class V1SqlQueryBuilder implements SqlQueryBuilder {

    private final ViewConfigValidator viewConfigValidator;
    private final StreamViewConfigToSqlConverter converter;

    public V1SqlQueryBuilder(
            ViewConfigValidator viewConfigValidator,
            StreamViewConfigToSqlConverter converter
    ) {
        this.viewConfigValidator = viewConfigValidator;
        this.converter = converter;
    }

    @Override
    public String buildQuery(JsonNode config) {
        ValidatedViewConfig validatedConfig = viewConfigValidator.validate(config);

        String sql = converter.convert(validatedConfig);

        log.info("Generated SQL: {}", sql);

        return sql;
    }
}
