package com.pivotService.metadata;

import com.pivotService.metadata.dto.BusinessRelation;

import java.util.List;

public record ResolvedFieldPath(
        String originalPath,
        BusinessClassMetadata startClass,
        BusinessClassMetadata targetClass,
        FieldMetadata field,
        List<BusinessRelation> relations
) {
}
