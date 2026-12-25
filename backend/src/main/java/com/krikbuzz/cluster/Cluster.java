package com.krikbuzz.cluster;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

/**
 * Everything that goes through Redis when several instances run. With no REDIS_URL there is only this
 * instance: it is always the leader and nothing is sent anywhere.
 */
@Component
public class Cluster {
    private static final Logger log = LoggerFactory.getLogger(Cluster.class);
    private static final String CHANNEL = "krikbuzz:events", LEADER = "krikbuzz:leader", WATCHED = "krikbuzz:watched:";
    private static final long LEASE_MS = 10_000;

    // Take the lease if it is free, or extend it if it is ours. Done in one step inside Redis.
    private static final DefaultRedisScript<Long> LEAD = new DefaultRedisScript<>("""
            if redis.call('get', KEYS[1]) == ARGV[1] then redis.call('pexpire', KEYS[1], ARGV[2]) return 1 end
            if redis.call('set', KEYS[1], ARGV[1], 'NX', 'PX', ARGV[2]) then return 1 end
            return 0""", Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) end
            return 0""", Long.class);
    // Sliding window: returns 0 when allowed, otherwise the milliseconds to wait.
    private static final DefaultRedisScript<Long> LIMIT = new DefaultRedisScript<>("""
            local now, window = tonumber(ARGV[1]), tonumber(ARGV[2])
            redis.call('zremrangebyscore', KEYS[1], 0, now - window)
            if redis.call('zcard', KEYS[1]) >= tonumber(ARGV[3]) then
              local oldest = redis.call('zrange', KEYS[1], 0, 0, 'WITHSCORES')
              return window - (now - tonumber(oldest[2]))
            end
            redis.call('zadd', KEYS[1], now, ARGV[4])
            redis.call('pexpire', KEYS[1], window)
            return 0""", Long.class);

    private final String id = UUID.randomUUID().toString();
    private final LettuceConnectionFactory factory;
    private final StringRedisTemplate redis;
    private RedisMessageListenerContainer listener;
    private ScheduledExecutorService election;
    private volatile long leaderUntil;

    public Cluster(@Value("${cluster.redis-url:}") String url) {
        if (url.isBlank()) {
            factory = null;
            redis = null;
            return;
        }
        URI uri = URI.create(url.trim());
        RedisStandaloneConfiguration server =
                new RedisStandaloneConfiguration(uri.getHost(), uri.getPort() < 0 ? 6379 : uri.getPort());
        if (uri.getUserInfo() != null) {
            String[] login = uri.getUserInfo().split(":", 2);
            if (login.length == 2 && !login[0].isEmpty()) server.setUsername(login[0]);
            server.setPassword(login[login.length - 1]);
        }
        var client = LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(2));
        if ("rediss".equals(uri.getScheme())) client.useSsl();
        factory = new LettuceConnectionFactory(server, client.build());
        factory.afterPropertiesSet();
        factory.start();
        redis = new StringRedisTemplate(factory);
    }

    public boolean enabled() {
        return redis != null;
    }

    /** True on the one instance that produces balls and runs the background jobs. */
    public boolean leader() {
        return redis == null || System.currentTimeMillis() < leaderUntil;
    }

    /** Starts receiving the other instances' messages, then takes part in choosing the leader. */
    public void start(Consumer<String> onMessage, Runnable beforeLeading) {
        if (redis == null) return;
        listener = new RedisMessageListenerContainer();
        listener.setConnectionFactory(factory);
        listener.setTaskExecutor(Executors.newSingleThreadExecutor()); // one thread keeps messages in order
        listener.addMessageListener((message, pattern) -> {
            String text = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
            // Our own messages come back too: skip them.
            if (!text.startsWith(id)) onMessage.accept(text.substring(id.length()));
        }, new ChannelTopic(CHANNEL));
        listener.afterPropertiesSet();
        listener.start();
        election = Executors.newSingleThreadScheduledExecutor();
        election.scheduleWithFixedDelay(() -> elect(beforeLeading), 0, 3, TimeUnit.SECONDS);
    }

    private void elect(Runnable beforeLeading) {
        try {
            long asked = System.currentTimeMillis();
            boolean won = Long.valueOf(1).equals(redis.execute(LEAD, List.of(LEADER), id, String.valueOf(LEASE_MS)));
            if (!won) {
                leaderUntil = 0;
                return;
            }
            if (!leader()) {
                beforeLeading.run(); // catch up with the database before producing anything
                log.info("This instance is now the leader.");
            }
            leaderUntil = asked + LEASE_MS;
        } catch (Exception e) {
            log.warn("Leader check failed: {}", e.getMessage());
        }
    }

    public void send(String message) {
        if (redis == null) return;
        try {
            redis.convertAndSend(CHANNEL, id + message);
        } catch (Exception e) {
            log.warn("Could not publish to Redis: {}", e.getMessage());
        }
    }

    /** Milliseconds this fan must wait, 0 if allowed. Shared by all instances. Throws if Redis is down. */
    public long limit(String key, int limit, long windowMs) {
        long now = System.currentTimeMillis();
        Long wait = redis.execute(LIMIT, List.of("krikbuzz:rate:" + key), String.valueOf(now),
                String.valueOf(windowMs), String.valueOf(limit), UUID.randomUUID().toString());
        return wait == null ? 0 : wait;
    }

    public void markWatched(String matchId) {
        if (redis != null) redis.opsForValue().set(WATCHED + matchId, "1", Duration.ofSeconds(10));
    }

    public boolean watchedAnywhere(String matchId) {
        return redis != null && Boolean.TRUE.equals(redis.hasKey(WATCHED + matchId));
    }

    @PreDestroy
    void stop() {
        try {
            if (election != null) election.shutdownNow();
            if (redis != null) redis.execute(RELEASE, List.of(LEADER), id); // hand over at once
            if (listener != null) listener.destroy();
            if (factory != null) factory.destroy();
        } catch (Exception e) {
            log.warn("Redis shutdown: {}", e.getMessage());
        }
    }
}
