package com.pivotService.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.config.model.ConnectedEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.fasterxml.jackson.core.JsonProcessingException;

@Configuration
@EnableWebSocketMessageBroker
@EnableWebSocket
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final ObjectMapper objectMapper;

    public WebSocketConfig(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // 1. Конфигурация STOMP для Frontend
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*"); // Разрешаем CORS
    }

    // отправка SessionId в хедерах при установлении websocket соединения
    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor =
                        StompHeaderAccessor.wrap(message);

                if (SimpMessageType.CONNECT_ACK.equals(accessor.getMessageType())) {
                    String sessionId = (String) message.getHeaders().get("simpSessionId");
                    ConnectedEvent connectedEvent = new ConnectedEvent(sessionId);

                    byte[] okIs = null;
                    try {
                        okIs = objectMapper.writeValueAsBytes(connectedEvent);
                    } catch (JsonProcessingException e) {
                        throw new RuntimeException(e);
                    }
                    return MessageBuilder.createMessage(
                            okIs,
                            message.getHeaders()
                    );
                }

                return message;
            }
        });
    }

    // конфигурация для хартбитов
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        ThreadPoolTaskScheduler taskScheduler = new ThreadPoolTaskScheduler();
        taskScheduler.setPoolSize(1);
        taskScheduler.setThreadNamePrefix("heartbeat-");
        taskScheduler.initialize();
        // Сервер отправляет в /topic/trades (используем user destinations для приватности)
        registry.enableSimpleBroker("/topic", "/queue")
                .setTaskScheduler(taskScheduler)
                .setHeartbeatValue(new long[]{10000, 10000}); // heartbeat каждые 10 сек
        // Клиент отправляет в /app/trades
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }
}
