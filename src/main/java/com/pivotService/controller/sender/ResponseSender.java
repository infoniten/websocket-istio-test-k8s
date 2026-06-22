package com.pivotService.controller.sender;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ResponseSender implements MessageSender {
    private final SimpMessagingTemplate messagingTemplate;
    private final String destination = "/topic/trades";

    @Autowired
    public ResponseSender(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Отправка сообщения конкретной сессии через user destination + sessionId header
     */
    public void sendToSession(String sessionId, Object payload) {
        SimpMessageHeaderAccessor headerAccessor = SimpMessageHeaderAccessor.create();
        headerAccessor.setSessionId(sessionId);
        headerAccessor.setLeaveMutable(true);
        messagingTemplate.convertAndSendToUser(
                sessionId,
                destination,
                payload,
                headerAccessor.getMessageHeaders()
        );
    }
}
