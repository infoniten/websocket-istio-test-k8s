package com.pivotService.DataDictionaryPathResolver.metadata.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DataDictionaryTreeEntity(
        String name,
        String sourceValue,
        List<DataDictionaryTreeEntityFields> fields,
        List<DataDictionaryTreeEntityRelations> relations,
        List<DataDictionaryTreeEntity> children,
        @JsonAlias("abstract")
        Boolean isAbstract
) {
    public DataDictionaryTreeEntity {
        fields = fields == null ? List.of() : fields;
        children = children == null ? List.of() : children;
        relations = relations == null ? List.of() : relations;
    }
}
