package com.pivotService.metadata;

import com.pivotService.metadata.dto.BusinessRelation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class BusinessPathResolver {

    private final BusinessMetadataService metadataService;

    public BusinessPathResolver(BusinessMetadataService metadataService) {
        this.metadataService = metadataService;
    }

    public ResolvedFieldPath resolveByJsonPath(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalArgumentException("Field path is empty");
        }

        String[] parts = rawPath.split("\\.");

        if (parts.length < 2) {
            throw new IllegalArgumentException(
                    "Field path must have format Class.field or Class.relation.field: " + rawPath
            );
        }

        BusinessMetadataRegistry registry = metadataService.registry();

        BusinessClassMetadata startClass = registry.findClass(parts[0])
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown class '" + parts[0] + "' in path '" + rawPath + "'"
                ));

        BusinessClassMetadata currentClass = startClass;
        List<BusinessRelation> relations = new ArrayList<>();

        for (int i = 1; i < parts.length; i++) {
            String segment = parts[i];
            boolean last = i == parts.length - 1;
            String className = currentClass.sourceValue();
            if (last) {
                FieldMetadata field = currentClass.findFieldByJsonName(segment)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Unknown json field '" + segment + "' in class '" +
                                className + "' for path '" + rawPath + "'"
                        ));

                return new ResolvedFieldPath(
                        rawPath,
                        startClass,
                        currentClass,
                        field,
                        List.copyOf(relations)
                );
            }

            BusinessRelation relation = currentClass.findRelationByAlias(segment)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Unknown relation alias '" + segment + "' in class '" +
                            className + "' for path '" + rawPath + "'"
                    ));

            if (relation.targetClass() == null || relation.targetClass().isBlank()) {
                throw new IllegalArgumentException(
                        "relation alias '" + segment + "' has empty targetClass in path '" + rawPath + "'"
                );
            }

            currentClass = registry.findClass(relation.targetClass())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Unknown targetClass '" + relation.targetClass() +
                            "' for relation alias '" + segment + "' in path '" + rawPath + "'"
                    ));

            relations.add(relation);
        }

        throw new IllegalArgumentException("Invalid field path: " + rawPath);
    }

    public FieldMetadata resolveFieldKey(String rootClass, String fieldKey) {
        BusinessClassMetadata root = metadataService.registry().requireClass(rootClass);
        return root.findFieldByName(fieldKey)
                .or(() -> root.findFieldByJsonName(fieldKey))
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown fieldKey '" + fieldKey + "' in class '" + rootClass + "'"
                ));
    }
}
