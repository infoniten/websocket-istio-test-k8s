package com.pivotService.SQLBuilder.v2.livebook;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public final class V2LiveBookSchema {

    private final Long liveBookId;
    private final String liveBookName;
    private final String tableName;
    private final Map<String, V2ResolvedLiveBookField> fieldsByPath;
    private final Map<String, V2ClickHouseColumnInfo> physicalColumnsByName;

    public V2LiveBookSchema(
            Long liveBookId,
            String liveBookName,
            String tableName,
            Map<String, V2ResolvedLiveBookField> fieldsByPath,
            Map<String, V2ClickHouseColumnInfo> physicalColumnsByName
    ) {
        this.liveBookId = liveBookId;
        this.liveBookName = liveBookName;
        this.tableName = tableName;

        this.fieldsByPath = fieldsByPath.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        e -> e.getKey().toLowerCase(),
                        Map.Entry::getValue
                ));

        this.physicalColumnsByName = Map.copyOf(physicalColumnsByName);
    }

    public Long liveBookId() { return liveBookId; }
    public String liveBookName() { return liveBookName; }
    public String tableName() { return tableName; }

    public Optional<V2ResolvedLiveBookField> findField(String fieldPath) {
        if (fieldPath == null) {
            return Optional.empty();
        }

        String replFieldPath = replaceCashFlowPrefix(fieldPath);

        return Optional.ofNullable(fieldsByPath.get(replFieldPath.toLowerCase()));
    }

    // TODO: Костыль:
    //фронт нам названия с кэшфлоу присылает в таком виде:
    //CashFlow.conversionRate
    //а в лайвбуке они записаны в таком виде:
    //Trade.cashFlow.conversionRate
    private String replaceCashFlowPrefix(String input) {
        if (input == null) {
            return null;
        }
        if (input.startsWith("CashFlow")) {
            return "Trade.cashFlow" + input.substring("CashFlow".length());
        }
        return input;
    }

    public Optional<V2ClickHouseColumnInfo> findPhysicalColumn(String columnName) {
        if (columnName == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(physicalColumnsByName.get(columnName));
    }

    public Map<String, V2ResolvedLiveBookField> fieldsByPath() { return fieldsByPath; }

    public Map<String, V2ClickHouseColumnInfo> physicalColumnsByName() { return physicalColumnsByName; }

    public Optional<V2ResolvedLiveBookField> findIdField() {
        return fieldsByPath.values().stream()
                .filter(field -> "id".equals(field.columnName()))
                .findFirst();
    }
}
