package com.pivotService.SQLBuilder.validation;

import com.pivotService.metadata.FieldKind;
import com.pivotService.metadata.FieldMetadata;

public record SqlFieldRef(
        String requestKey,
        String columnName,
        FieldKind kind,
        FieldMetadata metadata
) {
}
