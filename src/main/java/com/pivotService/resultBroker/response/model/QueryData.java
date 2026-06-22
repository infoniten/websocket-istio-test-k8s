package com.pivotService.resultBroker.response.model;

import java.util.List;
import java.util.Map;

/**
 * Данные, извлечённые из ResultSet один раз и хранимые в памяти.
 * Позволяет переиспользовать результат для нескольких подписчиков.
 */
public record QueryData(
        List<String> columns,
        List<Map<String, Object>> rows
) {
}
