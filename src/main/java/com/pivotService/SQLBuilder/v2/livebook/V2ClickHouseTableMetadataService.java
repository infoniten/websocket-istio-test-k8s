package com.pivotService.SQLBuilder.v2.livebook;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class V2ClickHouseTableMetadataService {

    private final JdbcTemplate jdbcTemplate;

    private final ConcurrentMap<TableName, Map<String, V2ClickHouseColumnInfo>> cache =
            new ConcurrentHashMap<>();

    public V2ClickHouseTableMetadataService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, V2ClickHouseColumnInfo> columns(String fullTableName) {
        TableName tableName = parseTableName(fullTableName);
        return cache.computeIfAbsent(tableName, this::loadColumns);
    }

    public void clearCache() { cache.clear(); }

    private Map<String, V2ClickHouseColumnInfo> loadColumns(TableName tableName) {
        String sql = """
                SELECT
                    name,
                    type
                FROM system.columns
                WHERE database = ?
                    AND table = ?
                ORDER BY position
                """;

        return jdbcTemplate.query(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql);
            ps.setString(1, tableName.database());
            ps.setString(2, tableName.table());
            return ps;
        }, rs -> {
            Map<String, V2ClickHouseColumnInfo> result = new LinkedHashMap<>();

            while (rs.next()) {
                String name = rs.getString("name");
                String type = rs.getString("type");

                result.put(
                        name,
                        new V2ClickHouseColumnInfo(
                                tableName.database(),
                                tableName.table(),
                                name,
                                type
                        )
                );
            }

            return result;
        });
    }

    private TableName parseTableName(String fullTableName) {
        if (fullTableName == null || fullTableName.isBlank()) {
            throw new IllegalArgumentException("Table name cannot be empty");
        }

        String normalized = fullTableName
                .trim()
                .replace("'", "")
                .replace("\"", "")
                .replace("`", "");

        String[] parts = normalized.split("\\.", 2);

        if (parts.length == 2) {
            return new TableName(parts[0], parts[1]);
        }

        String currentDatabase = jdbcTemplate.queryForObject(
                "SELECT currentDatabase()",
                String.class
        );

        return new TableName(currentDatabase, normalized);
    }

    private record TableName(String database, String table) {
    }
}
