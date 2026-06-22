package com.pivotService.resultBroker.service;

import com.pivotService.resultBroker.response.model.QueryData;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ResultSetExtractor {
    private final String TOTAL_COUNT_FIELD_NAME = "totalCount";

    /**
     * Читает весь ResultSet в память и возвращает QueryData.
     * После вызова ResultSet полностью consumed, но НЕ закрыт.
     */
    public QueryData extract(ResultSet rs) throws SQLException {
        ResultSetMetaData metaData = rs.getMetaData();
        int columnCount = metaData.getColumnCount();

        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }

        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>(columnCount);
            for (int i = 1; i <= columnCount; i++) {
                row.put(columns.get(i - 1), rs.getObject(i));
            }
            rows.add(row);
        }

        return new QueryData(columns, rows);
    }
}
