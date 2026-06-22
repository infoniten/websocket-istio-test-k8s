package com.pivotService.metadata;

import com.pivotService.metadata.dto.BusinessField;

public record FieldMetadata(
        String declaredInClass,
        BusinessField field,
        FieldKind kind
) {
    public String name() { return field.effectiveName(); }

    public String jsonName() { return field.effectiveJsonName(); }

    public String rawType() { return field.type(); }
}
