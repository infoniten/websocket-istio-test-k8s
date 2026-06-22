package com.pivotService.livebook.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

import java.util.List;

@Builder
public record LiveBookDto(
        Long liveBookId,
        String liveBookName,
        String filter,
        List<@NotBlank String> fields
) {
}
