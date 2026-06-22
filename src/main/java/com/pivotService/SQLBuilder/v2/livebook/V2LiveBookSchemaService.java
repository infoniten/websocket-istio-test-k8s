package com.pivotService.SQLBuilder.v2.livebook;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.SQLBuilder.v2.resolver.V2DataDictionaryPathResolver;
import com.pivotService.livebook.dto.LiveBookDto;
import com.pivotService.livebook.service.LiveBookService;
import com.pivotService.metadata.BusinessMetadataService;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class V2LiveBookSchemaService {

    private final LiveBookService liveBookService;
    private final BusinessMetadataService businessMetadataService;
    private final V2LiveBookTableNameResolver tableNameResolver;
    private final V2ClickHouseTableMetadataService tableMetadataService;

    public V2LiveBookSchemaService(
            LiveBookService liveBookService,
            BusinessMetadataService businessMetadataService,
            V2LiveBookTableNameResolver tableNameResolver,
            V2ClickHouseTableMetadataService tableMetadataService
    ) {
        this.liveBookService = liveBookService;
        this.businessMetadataService = businessMetadataService;
        this.tableNameResolver = tableNameResolver;
        this.tableMetadataService = tableMetadataService;
    }

    public V2LiveBookSchema resolveSchema(JsonNode config) {
        LiveBookDto liveBook = resolveLiveBook(config);
        String tableName = tableNameResolver.resolve(config, liveBook.liveBookName());

        Set<String> requestedFieldKeys = collectRequestedFieldKeys(config);

        return buildSchema(liveBook, tableName, requestedFieldKeys);
    }

    private LiveBookDto resolveLiveBook(JsonNode config) {
        List<LiveBookDto> liveBooks = liveBookService.findAll();

        if (config.hasNonNull("liveBookId")) {
            long liveBookId = config.get("liveBookId").asLong();

            return liveBooks.stream()
                    .filter(liveBook -> liveBook.liveBookId() != null)
                    .filter(liveBook -> liveBook.liveBookId() == liveBookId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "LiveBook with id=" + liveBookId + " was not found"
                    ));
        }

        if (config.hasNonNull("liveBookName")) {
            String liveBookName = config.get("liveBookName").asText();

            return liveBooks.stream()
                    .filter(liveBook -> liveBookName.equals(liveBook.liveBookName()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "LiveBook with name='" + liveBookName + "' was not found"
                    ));
        }

        throw new IllegalArgumentException(
                "v2/config requires liveBookId or liveBookName in data"
        );
    }

    private V2LiveBookSchema buildSchema(
            LiveBookDto liveBook,
            String tableName,
            Set<String> requestedFieldKeys
    ) {
        V2DataDictionaryPathResolver resolver =
                new V2DataDictionaryPathResolver(businessMetadataService.roots());

        Map<String, V2ResolvedLiveBookField> fieldsByPath = new LinkedHashMap<>();

        for (String fieldPath : liveBook.fields()) {
            String normalizedFieldPath = normalizeFieldKey(fieldPath);
            boolean requested = requestedFieldKeys.contains(normalizedFieldPath);

            try {
                V2ResolvedLiveBookField resolved = resolver.resolveScalar(fieldPath);
                fieldsByPath.put(fieldPath, resolved);
            } catch (Exception e) {
                if (requested) {
                    throw new IllegalArgumentException(
                            "Cannot resolve requested LiveBook field '" + fieldPath +
                                    "' for liveBook '" + liveBook.liveBookName() + "'",
                            e
                    );
                }

                System.out.println(
                        "Skip unresolved non-requested LiveBook field '" +
                                fieldPath +
                                "' for liveBook '" +
                                liveBook.liveBookName() +
                                "': " +
                                e.getMessage()
                );
            }
        }

        Map<String, V2ClickHouseColumnInfo> physicalColumns =
                tableMetadataService.columns(tableName);

        return new V2LiveBookSchema(
                liveBook.liveBookId(),
                liveBook.liveBookName(),
                tableName,
                fieldsByPath,
                physicalColumns
        );
    }

    private Set<String> collectRequestedFieldKeys(JsonNode config) {
        Set<String> result = new LinkedHashSet<>();

        addFieldKeys(config.path("columns"), result);
        addFieldKeys(config.path("rowGroupColumns"), result);
        addFieldKeys(config.path("pivotColumns"), result);
        addFieldKeys(config.path("valueColumns"), result);
        addFieldKeys(config.path("groupKeys"), result);

        JsonNode sortModel = config.path("sortModel");

        if (sortModel != null && sortModel.isArray()) {
            for (JsonNode sortItem : sortModel) {
                String colId = sortItem.path("colId").asText(null);

                if (colId != null && !colId.isBlank()) {
                    result.add(normalizeFieldKey(colId));
                }
            }
        }

        JsonNode filterModel = config.path("filterModel");

        if (filterModel != null && filterModel.isObject()) {
            filterModel.fieldNames().forEachRemaining(fieldKey ->
                    result.add(normalizeFieldKey(fieldKey))
            );
        }

        return result;
    }

    private void addFieldKeys(JsonNode arrayNode, Set<String> result) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return;
        }

        for (JsonNode node : arrayNode) {
            String fieldKey = node.path("fieldKey").asText(null);

            if (fieldKey != null && !fieldKey.isBlank()) {
                result.add(normalizeFieldKey(fieldKey));
            }
        }
    }

    private String normalizeFieldKey(String fieldKey) {
        return fieldKey == null
                ? null
                : fieldKey.trim().toLowerCase(Locale.ROOT);
    }
}
