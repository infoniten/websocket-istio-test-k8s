package com.pivotService.sessionCaching;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class RedisCachingService {
    private final RedisTemplate redisTemplate;

    @Value("${app.redis-cache-ttl-second:3600}") // TTL в секундах, по умолчанию 1 час
    private long sessionTtl;

    public RedisCachingService(RedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void updateCache(String sessionId, String value) {
        String key = "session:" + sessionId;
        redisTemplate.opsForValue().set(key, value, sessionTtl, TimeUnit.SECONDS);
        System.out.println("Updated cache for Session ID : " + sessionId);
    }

    public void removeFromCache(String sessionId) {
        String key = "session:" + sessionId;
        redisTemplate.delete(key);
    }
}
