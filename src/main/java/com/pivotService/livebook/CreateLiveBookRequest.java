package com.pivotService.livebook;

import java.util.List;

public record CreateLiveBookRequest(
        String filter,
        List<String> fields
) {
}
