package com.pivotService.metadata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import jakarta.annotation.PostConstruct;

@Service
public class MetaModelClient {

    private final RestTemplate restTemplate;
    private final BusinessMetadataService businessMetadataService;
    private final ObjectMapper objectMapper;

    @Value("${app.metaDataTreeURL}")
    private String metaDataTreeURL;

    public MetaModelClient(RestTemplate restTemplate,
                           BusinessMetadataService businessMetadataService,
                           ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.businessMetadataService = businessMetadataService;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void init() {
        JsonNode metaDataTree = restTemplate.getForObject(metaDataTreeURL, JsonNode.class);
        businessMetadataService.refresh(metaDataTree);
    }
}
