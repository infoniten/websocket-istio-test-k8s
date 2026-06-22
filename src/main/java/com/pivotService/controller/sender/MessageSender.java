package com.pivotService.controller.sender;

/**
 * Интерфейс для отправки сообщений
 */
public interface MessageSender {
    void sendToSession(String sessionId, Object payload);
}
