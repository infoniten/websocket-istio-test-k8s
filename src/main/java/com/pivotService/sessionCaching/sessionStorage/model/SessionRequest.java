package com.pivotService.sessionCaching.sessionStorage.model;

import com.fasterxml.jackson.databind.JsonNode;

public record SessionRequest(
        String clientId,
        String requestId,
        JsonNode config,
        String sql
) {
}
