package com.pivotService.sessionCaching.sessionStorage;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pivotService.sessionCaching.RedisCachingService;
import com.pivotService.sessionCaching.sessionStorage.model.SessionRequest;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SessionStorage {

    // Map<SessionId, Map<ViewId, Map<RequestId, SessionRequest>>>
    private final Map<String, Map<Integer, Map<String, SessionRequest>>> clientSubscriptions = new ConcurrentHashMap<>();
    private final RedisCachingService redisCachingService;
    private final ObjectMapper objectMapper;

    public SessionStorage(RedisCachingService redisCachingService, ObjectMapper objectMapper) {
        this.redisCachingService = redisCachingService;
        this.objectMapper = objectMapper;
    }

    public void removeSession(String sessionId) {
        clientSubscriptions.remove(sessionId);
        redisCachingService.removeFromCache(sessionId);
    }

    public void addSessionRequest(String sessionID, Integer viewId, SessionRequest sessionRequest) {
        clientSubscriptions.computeIfAbsent(sessionID, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(viewId, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(sessionRequest.requestId(), k -> sessionRequest);
        updateCache();
    }

    public void removeRequestById(String sessionId, Integer viewId, String requestId) {
        Map<Integer, Map<String, SessionRequest>> viewMap = clientSubscriptions.get(sessionId);
        if (viewMap == null) {
            return;
        }

        Map<String, SessionRequest> requests = viewMap.get(viewId);
        if (requests == null) {
            return;
        }

        requests.remove(requestId);
        updateCache();
    }

    public void clearConfigurationByView(String sessionId, Integer viewId) {
        clientSubscriptions.get(sessionId).remove(viewId);
        updateCache();
    }

    public void clearAllConfigurationsBySessionId(String sessionId) {
        clientSubscriptions.remove(sessionId);
        redisCachingService.removeFromCache(sessionId);
    }

    public JsonNode findCurrentConfig(String requestId, String sessionId) {
        Map<Integer, Map<String, SessionRequest>> viewMap = clientSubscriptions.get(sessionId);
        if (viewMap == null) {
            return null;
        }
        for (Map<String, SessionRequest> requests : viewMap.values()) {
            if (requests.containsKey(requestId)) {
                return requests.get(requestId).config();
            }
        }

        return null;
    }

    public Map<String, Map<Integer, Map<String, SessionRequest>>> getClientSubscription() {
        return clientSubscriptions;
    }

    private void updateCache() {
        try {
            for (String sessionId : clientSubscriptions.keySet()) {
                redisCachingService.updateCache(sessionId, objectMapper.writeValueAsString(clientSubscriptions.get(sessionId)));
            }
        } catch (RuntimeException | JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }
}
