package com.pivotService.metadata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BusinessClassNode(
        String name,
        String sourceValue,
        List<BusinessField> fields,
        List<BusinessRelation> relations,
        List<BusinessClassNode> children,
        @JsonProperty("abstract") Boolean abstractClass
) {
    public BusinessClassNode {
        fields = fields == null ? List.of() : List.copyOf(fields);
        relations = relations == null ? List.of() : List.copyOf(relations);
        children = children == null ? List.of() : List.copyOf(children);
    }
}
