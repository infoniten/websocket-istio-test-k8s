package com.pivotService.config.model;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ConnectedEvent {
    private final String type = "Connected";
    private String clientID;
}
