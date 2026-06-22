package com.pivotService.metadata;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.metadata.dto.BusinessClassNode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class BusinessMetadataService {

    private final ObjectMapper objectMapper;

    private final AtomicReference<BusinessMetadataRegistry> registryRef =
            new AtomicReference<>(BusinessMetadataRegistry.empty());

    private final AtomicReference<List<BusinessClassNode>> rootsRef =
            new AtomicReference<>(List.of());

    public BusinessMetadataService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void refresh(JsonNode hierarchyJson) {
        try {
            List<BusinessClassNode> roots;

            if (hierarchyJson.isArray()) {
                roots = objectMapper.convertValue(
                        hierarchyJson,
                        new TypeReference<List<BusinessClassNode>>() {}
                );
            } else {
                roots = List.of(objectMapper.treeToValue(hierarchyJson, BusinessClassNode.class));
            }

            rootsRef.set(List.copyOf(roots));
            registryRef.set(BusinessMetadataRegistry.from(roots));
        } catch (Exception e) {
            throw new IllegalArgumentException("Cannot parse business metadata hierarchy", e);
        }
    }

    public BusinessMetadataRegistry registry() {
        BusinessMetadataRegistry registry = registryRef.get();

        if (registry.isEmpty()) {
            throw new IllegalStateException("Business metadata registry is empty");
        }

        return registry;
    }

    public List<BusinessClassNode> roots() {
        List<BusinessClassNode> roots = rootsRef.get();

        if (roots.isEmpty()) {
            throw new IllegalStateException("Business metadata roots are empty");
        }

        return roots;
    }
}
