package com.pivotService.requestProcessing.processors.SetViewConfiguration.model;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
public class ConfigurationUpdatedEvent {
    private final String type = "ConfigurationUpdated";
    private boolean success;
    private JsonNode config;
    private String timestamp;
    private String errorMessage;

    public ConfigurationUpdatedEvent(boolean success, JsonNode config, String timestamp, String errorMessage) {
        this.success = success;
        this.config = config;
        this.timestamp = timestamp;
        this.errorMessage = errorMessage;
    }
}
