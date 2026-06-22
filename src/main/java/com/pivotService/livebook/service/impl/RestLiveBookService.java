package com.pivotService.livebook.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.livebook.dto.LiveBookDto;
import com.pivotService.livebook.exception.LiveBookAlreadyExistsException;
import com.pivotService.livebook.service.LiveBookService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class RestLiveBookService implements LiveBookService {

    private final RestTemplate restTemplate;
    private final Map<Long, LiveBookDto> storage = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    @Value("${app.getLiveBookURL}")
    private String getLiveBookURL;

    public RestLiveBookService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public LiveBookDto create(LiveBookDto request) {
        LiveBookDto liveBook = copy(request);

        LiveBookDto previous = storage.putIfAbsent(liveBook.liveBookId(), liveBook);

        if (previous != null) {
            throw new LiveBookAlreadyExistsException(
                    "LiveBook with id " + liveBook.liveBookId() + " already exists"
            );
        }

        return copy(liveBook);
    }

    private void updateAll() {
        String jsonResponse = restTemplate.getForObject(getLiveBookURL, String.class);
        List<LiveBookDto> liveBooks;
        try {
            // Парсим JSON в список
            liveBooks = objectMapper.readValue(
                    jsonResponse,
                    new TypeReference<List<LiveBookDto>>() {}
            );
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        storage.clear();
        storage.putAll(liveBooks.stream()
                .collect(Collectors.toMap(
                        LiveBookDto::liveBookId,
                        Function.identity()
                )));
    }

    @Override
    public List<LiveBookDto> findAll() {
        updateAll();
        return storage.values().stream()
                .map(this::copy)
                .sorted(Comparator.comparing(LiveBookDto::liveBookId))
                .toList();
    }

    private LiveBookDto copy(LiveBookDto source) {
        return LiveBookDto.builder()
                .liveBookId(source.liveBookId())
                .liveBookName(source.liveBookName())
                .filter(source.filter())
                .fields(source.fields() == null ? List.of() : new ArrayList<>(source.fields()))
                .build();
    }
}
