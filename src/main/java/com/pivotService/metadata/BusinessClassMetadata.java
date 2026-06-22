package com.pivotService.metadata;

import com.pivotService.metadata.dto.BusinessRelation;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class BusinessClassMetadata {

    private final String name;
    private final String sourceValue;
    private final Map<String, FieldMetadata> fieldsByJsonName;
    private final Map<String, FieldMetadata> fieldsByName;
    private final Map<String, BusinessRelation> relationsByAlias;
    private final List<String> ancestors;

    public BusinessClassMetadata(
            String name,
            String sourceValue,
            Map<String, FieldMetadata> fieldsByJsonName,
            Map<String, FieldMetadata> fieldsByName,
            Map<String, BusinessRelation> relationsByAlias,
            List<String> ancestors
    ) {
        this.name = name;
        this.sourceValue = sourceValue;
        this.fieldsByJsonName = Map.copyOf(fieldsByJsonName);
        this.fieldsByName = Map.copyOf(fieldsByName);
        this.relationsByAlias = Map.copyOf(relationsByAlias);
        this.ancestors = List.copyOf(ancestors);
    }

    public String name() { return name; }

    public String sourceValue() { return sourceValue; }

    public Optional<FieldMetadata> findFieldByJsonName(String jsonName) {
        return Optional.ofNullable(fieldsByJsonName.get(jsonName));
    }

    public Optional<FieldMetadata> findFieldByName(String name) {
        return Optional.ofNullable(fieldsByName.get(name));
    }

    public Optional<BusinessRelation> findRelationByAlias(String alias) {
        return Optional.ofNullable(relationsByAlias.get(alias));
    }

    public Collection<FieldMetadata> fields() { return fieldsByJsonName.values(); }

    public List<String> ancestors() { return ancestors; }
}
