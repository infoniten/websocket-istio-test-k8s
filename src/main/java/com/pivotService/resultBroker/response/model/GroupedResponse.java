package com.pivotService.resultBroker.response.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class GroupedResponse {
    private String type;
    private boolean success;
    private List<GroupedResponseItem> data;
}
