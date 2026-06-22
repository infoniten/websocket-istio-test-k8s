package com.pivotService.livebook.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Ответ на создание LiveBook")
public class LiveBookCreateResponse {

    @Schema(
            description = "Код результата",
            example = "200"
    )
    private Integer code;

    @Schema(
            description = "Результат операции",
            example = "Live book created"
    )
    private String result;

    @Schema(
            description = "Описание ошибки, если есть",
            example = "null",
            nullable = true
    )
    private String error;

    @Schema(
            description = "Идентификатор созданного LiveBook",
            example = "110"
    )
    private Long id;
}
