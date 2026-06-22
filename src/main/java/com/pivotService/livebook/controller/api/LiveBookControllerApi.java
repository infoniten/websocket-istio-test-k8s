package com.pivotService.livebook.controller.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.livebook.CreateLiveBookRequest;
import com.pivotService.livebook.dto.LiveBookCreateResponse;
import com.pivotService.livebook.dto.LiveBookDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;

import java.util.List;

public interface LiveBookControllerApi {

    @Operation(
            summary = "Создать LiveBook",
            description = "Создает новый LiveBook по переданному описанию"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "LiveBook успешно создан",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = LiveBookCreateResponse.class),
                            examples = @ExampleObject(
                                    name = "successResponse",
                                    summary = "Пример успешного ответа",
                                    value = """
                                    {
                                        "code": 200,
                                        "result": "Live book created",
                                        "error": null,
                                        "id": 110
                                    }
                                    """
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Некорректный запрос",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "409",
                    description = "LiveBook с таким идентификатором уже существует",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = LiveBookCreateResponse.class),
                            examples = @ExampleObject(
                                    name = "duplicateResponse",
                                    summary = "Livebook уже существует",
                                    value = """
                                    {
                                        "code": 409,
                                        "result": null,
                                        "error": "LiveBook with id 110 already exists",
                                        "id": 110
                                    }
                                    """
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "Внутренняя ошибка сервера",
                    content = @Content
            )
    })
    ResponseEntity<JsonNode> createLiveBook(
            @RequestBody(
                    required = true,
                    description = "Описание создаваемого LiveBook",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = CreateLiveBookRequest.class),
                            examples = @ExampleObject(
                                    name = "createRequest",
                                    summary = "Пример запроса",
                                    value = """
                                    {
                                        "filter": "Trade.portfolioId==4052",
                                        "fields": [
                                            "Entity.id",
                                            "FxSpotForwardTrade.baseAmount",
                                            "FxSpotForwardTrade.baseCurrency.code",
                                            "Trade.portfolioId"
                                        ]
                                    }
                                    """
                            )
                    )
            )
            @Valid CreateLiveBookRequest request
    );

    @Operation(
            summary = "Получить все LiveBook",
            description = "Возвращает список всех созданных LiveBook"
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "Список LiveBook успешно получен",
                    content = @Content(
                            mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = LiveBookDto.class)),
                            examples = @ExampleObject(
                                    name = "allLiveBooksResponse",
                                    summary = "Пример ответа",
                                    value = """
                                    [
                                        {
                                            "liveBookId": 109,
                                            "liveBookName": "LiveBook109",
                                            "filter": "Trade.portfolioId==6052",
                                            "fields": [
                                                "Entity.id",
                                                "FxSpotForwardTrade.baseAmount",
                                                "FxSpotForwardTrade.baseCurrency.code",
                                                "Trade.portfolioId"
                                            ]
                                        },
                                        {
                                            "liveBookId": 110,
                                            "liveBookName": "LiveBook110",
                                            "filter": "Trade.portfolioId==6052",
                                            "fields": [
                                                "Entity.id",
                                                "FxSpotForwardTrade.baseAmount",
                                                "FxSpotForwardTrade.baseCurrency.code",
                                                "Trade.portfolioId"
                                            ]
                                        }
                                    ]
                                    """
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "Внутренняя ошибка сервера",
                    content = @Content
            )
    })
    ResponseEntity<List<LiveBookDto>> getAllLiveBooks();
}
