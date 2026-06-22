package com.pivotService.livebook.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.livebook.CreateLiveBookRequest;
import com.pivotService.livebook.LiveBookRequestValidator;
import com.pivotService.livebook.controller.api.LiveBookControllerApi;
import com.pivotService.livebook.dto.LiveBookDto;
import com.pivotService.livebook.service.LiveBookService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/livebook")
@Tag(name = "LiveBook API", description = "API для управления LiveBook")
public class LiveBookController implements LiveBookControllerApi {

    private final LiveBookService liveBookService;
    private final LiveBookRequestValidator liveBookRequestValidator;
    private final RestTemplate restTemplate;

    private final Counter liveBookCreateCounter;
    private final Counter liveBookCreateErrorCounter;
    private final Timer liveBookCreateRequestTimer;

    private final Counter liveBookGetAllCounter;
    private final Counter liveBookGetAllErrorCounter;
    private final Timer liveBookGetAllRequestTimer;

    @Value("${app.createLiveBookURL}")
    private String createLiveBookURL;

    @Autowired
    public LiveBookController(
            LiveBookService liveBookService,
            LiveBookRequestValidator liveBookRequestValidator,
            RestTemplate restTemplate,
            MeterRegistry meterRegistry
    ) {
        this.liveBookService = liveBookService;
        this.liveBookRequestValidator = liveBookRequestValidator;
        this.restTemplate = restTemplate;

        this.liveBookCreateCounter = meterRegistry.counter("livebook_create_total");
        this.liveBookCreateErrorCounter = meterRegistry.counter("livebook_create_error_total");
        this.liveBookCreateRequestTimer = meterRegistry.timer("livebook_create_duration_seconds");

        this.liveBookGetAllCounter = meterRegistry.counter("livebook_get_all_total");
        this.liveBookGetAllErrorCounter = meterRegistry.counter("livebook_get_all_error_total");
        this.liveBookGetAllRequestTimer = meterRegistry.timer("livebook_get_all_duration_seconds");
    }

    @Override
    @PostMapping(
            value = "/create",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<JsonNode> createLiveBook(@Valid @RequestBody CreateLiveBookRequest request) {
        Timer.Sample sample = Timer.start();
        liveBookCreateCounter.increment();

        log.info(
                "LiveBook created: filter={}, fields={}",
                request.filter(), request.fields()
        );

        //TODO: Переделать валидацию
        //      liveBookRequestValidator.validate(request);
        JsonNode responseFromOtherService = restTemplate.postForObject(createLiveBookURL, request, JsonNode.class);
        sample.stop(liveBookCreateRequestTimer);

        return ResponseEntity.ok(responseFromOtherService);
    }

    @Override
    @GetMapping(
            value = "/all",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<List<LiveBookDto>> getAllLiveBooks() {
        Timer.Sample sample = Timer.start();
        liveBookGetAllCounter.increment();

        try {
            List<LiveBookDto> liveBooks = liveBookService.findAll();

            return ResponseEntity.ok(liveBooks);
        } catch (Exception e) {
            liveBookGetAllErrorCounter.increment();

            log.error("Error while fetching all LiveBooks", e);

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        } finally {
            sample.stop(liveBookGetAllRequestTimer);
        }
    }
}
