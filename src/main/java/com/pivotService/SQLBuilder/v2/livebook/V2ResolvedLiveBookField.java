package com.pivotService.SQLBuilder.v2.livebook;

import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;

import java.util.List;

public record V2ResolvedLiveBookField(
        String fieldPath,
        String columnName,
        String alias,
        String rawType,
        FieldKind kind,
        FieldMetadata fieldMetadata,
        List<String> jsonPath,
        boolean nested
) {
}
