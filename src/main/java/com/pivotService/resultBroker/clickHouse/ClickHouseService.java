package com.pivotService.resultBroker.clickHouse;

import com.pivotService.resultBroker.response.model.QueryData;
import com.pivotService.resultBroker.service.ResultSetExtractor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ClickHouseService {
    private final JdbcTemplate jdbcTemplate;
    private final ResultSetExtractor resultSetExtractor;

    public ClickHouseService(JdbcTemplate jdbcTemplate, ResultSetExtractor resultSetExtractor) {
        this.jdbcTemplate = jdbcTemplate;
        this.resultSetExtractor = resultSetExtractor;
    }

    /**
     * Выполняет SQL, читает ResultSet целиком в QueryData, закрывает ресурсы.
     */
    public QueryData executeAndExtract(String sqlQuery) {
        return jdbcTemplate.query(sqlQuery, (org.springframework.jdbc.core.ResultSetExtractor<QueryData>) rs -> resultSetExtractor.extract(rs));
    }
}
