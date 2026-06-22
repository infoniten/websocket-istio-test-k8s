package com.pivotService.requestProcessing.processors.GetCurrentConfig.model;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
public class CurrentConfig {
    private final String type = "CurrentConfig";
    private JsonNode config;

    public CurrentConfig(JsonNode config) {
        this.config = config;
    }
}
