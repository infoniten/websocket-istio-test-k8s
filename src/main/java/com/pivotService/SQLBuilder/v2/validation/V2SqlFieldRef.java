package com.pivotService.SQLBuilder.v2.validation;

import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;

public record V2SqlFieldRef(
        String requestKey,
        String columnName,
        String alias,
        FieldKind kind,
        FieldMetadata metadata,
        String physicalType,
        boolean array,
        String arrayGroup
) {
}
