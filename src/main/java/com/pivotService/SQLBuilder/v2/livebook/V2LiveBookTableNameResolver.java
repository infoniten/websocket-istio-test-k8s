package com.pivotService.SQLBuilder.v2.livebook;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class V2LiveBookTableNameResolver {

    @Value("${app.clickhouse.database:default}")
    private String database;

    @Value("${app.v2.livebook-table-lowercase:true}")
    private boolean lowercaseTableName;

    public String resolve(JsonNode config, String liveBookName) {
        if (config.hasNonNull("tableName")) {
            return config.get("tableName").asText();
        }

        String table = liveBookName;

        if (lowercaseTableName) {
            table = table.toLowerCase(Locale.ROOT);
        }

        if (database == null || database.isBlank()) {
            return table;
        }

        return database + "." + table;
    }
}
