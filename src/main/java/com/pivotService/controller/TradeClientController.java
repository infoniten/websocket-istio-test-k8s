package com.pivotService.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.pivotService.requestProcessing.RequestProcessDispatcher;
import com.pivotService.requestProcessing.v2.V2RequestProcessDispatcher;
import com.pivotService.sessionCaching.sessionStorage.SessionStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;
import org.springframework.context.event.EventListener;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.sql.SQLException;

@Controller
@RequiredArgsConstructor
@Slf4j
public class TradeClientController {

    private final RequestProcessDispatcher requestProcessDispatcher;
    private final V2RequestProcessDispatcher v2RequestProcessDispatcher;
    private final SessionStorage sessionStorage;

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        sessionStorage.removeSession(sessionId);
        log.info("Disconnected: {}", sessionId);
    }

    @MessageMapping("/config")
    public void handleClientRequest(
            @Payload JsonNode request,
            SimpMessageHeaderAccessor headerAccessor
    ) throws SQLException {
        requestProcessDispatcher.dispatchClientRequest(request, headerAccessor);
    }

    @MessageMapping("/v2/config")
    public void handleClientRequestV2(
            @Payload JsonNode request,
            SimpMessageHeaderAccessor headerAccessor
    ) throws SQLException {
        v2RequestProcessDispatcher.dispatchClientRequest(request, headerAccessor);
    }
}
