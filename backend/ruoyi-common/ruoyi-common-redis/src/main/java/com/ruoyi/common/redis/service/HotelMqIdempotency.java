package com.ruoyi.common.redis.service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import com.ruoyi.common.redis.config.HotelRedisKeyFactory;
import com.ruoyi.common.redis.config.HotelRedisProperties;

/**
 * RocketMQ 消费幂等公共组件。
 *
 * <p>使用带随机 token 的短锁串行化同一消息的并发消费，成功后写入去重标记；
 * 锁持有期间由一个守护线程续租，释放时使用 Lua 比较 token 后删除，避免误删其它消费者的锁。
 * 处理失败释放锁并抛出，由 RocketMQ 按重试策略重新投递。数据库副作用本身必须幂等或与业务幂等表配合。</p>
 */
public class HotelMqIdempotency implements DisposableBean
{
    private static final Logger log = LoggerFactory.getLogger(HotelMqIdempotency.class);
    private static final Duration DEFAULT_LOCK_TTL = Duration.ofSeconds(60);
    private static final Duration DEFAULT_RENEW_INTERVAL = Duration.ofSeconds(20);

    private static final RedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);
    private static final RedisScript<Long> RENEW_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('pexpire', KEYS[1], ARGV[2]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final HotelRedisKeyFactory keyFactory;
    private final Duration doneTtl;
    private final Duration lockTtl;
    private final Duration renewInterval;
    private final ScheduledExecutorService lockRenewer = Executors.newSingleThreadScheduledExecutor(runnable ->
    {
        Thread thread = new Thread(runnable, "hotel-mq-idempotency-lock-renewer");
        thread.setDaemon(true);
        return thread;
    });

    public HotelMqIdempotency(StringRedisTemplate redisTemplate, HotelRedisKeyFactory keyFactory,
            HotelRedisProperties properties)
    {
        this(redisTemplate, keyFactory, properties, DEFAULT_LOCK_TTL, DEFAULT_RENEW_INTERVAL);
    }

    /**
     * 可配置短租约的构造器，供真实 Redis 集成测试验证续租和互斥；生产默认使用 60 秒锁 / 20 秒续租。
     */
    public HotelMqIdempotency(StringRedisTemplate redisTemplate, HotelRedisKeyFactory keyFactory,
            HotelRedisProperties properties, Duration lockTtl, Duration renewInterval)
    {
        this.redisTemplate = redisTemplate;
        this.keyFactory = keyFactory;
        this.doneTtl = properties.getMqIdempotencyTtl() != null && !properties.getMqIdempotencyTtl().isNegative()
                && !properties.getMqIdempotencyTtl().isZero()
                ? properties.getMqIdempotencyTtl() : Duration.ofHours(24);
        if (lockTtl == null || lockTtl.isZero() || lockTtl.isNegative()
                || renewInterval == null || renewInterval.isZero() || renewInterval.isNegative()
                || renewInterval.compareTo(lockTtl) >= 0)
        {
            throw new IllegalArgumentException("幂等锁租约与续租间隔配置非法");
        }
        this.lockTtl = lockTtl;
        this.renewInterval = renewInterval;
    }

    /**
     * @return true=首次执行；false=已成功处理过（重复消息）
     */
    public boolean executeOnce(String consumerGroup, String eventId, Runnable action)
    {
        if (consumerGroup == null || consumerGroup.isBlank() || eventId == null || eventId.isBlank())
        {
            throw new IllegalArgumentException("幂等键参数不能为空");
        }
        String doneKey = keyFactory.hashedGlobalKey("mq-idem-done", consumerGroup + "|" + eventId);
        String lockKey = keyFactory.hashedGlobalKey("mq-idem-lock", consumerGroup + "|" + eventId);
        if (Boolean.TRUE.equals(redisTemplate.hasKey(doneKey)))
        {
            return false;
        }
        String token = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, token, lockTtl);
        if (!Boolean.TRUE.equals(locked))
        {
            throw new IllegalStateException("同一消息正在被其他消费者处理，稍后重试");
        }
        ScheduledFuture<?> renewal = startRenewal(lockKey, token);
        try
        {
            // 必须在拿到锁后复查：另一个消费者可能已在本次 setIfAbsent 之前完成并写入 done 标记。
            if (Boolean.TRUE.equals(redisTemplate.hasKey(doneKey)))
            {
                return false;
            }
            action.run();
            redisTemplate.opsForValue().set(doneKey, "1", doneTtl);
            return true;
        }
        finally
        {
            renewal.cancel(false);
            unlock(lockKey, token);
        }
    }

    private ScheduledFuture<?> startRenewal(String lockKey, String token)
    {
        return lockRenewer.scheduleAtFixedRate(() ->
        {
            try
            {
                redisTemplate.execute(RENEW_SCRIPT, List.of(lockKey), token,
                        String.valueOf(lockTtl.toMillis()));
            }
            catch (Exception e)
            {
                log.warn("Failed to renew MQ idempotency lock {}: {}", lockKey, e.getMessage());
            }
        }, renewInterval.toMillis(), renewInterval.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void unlock(String lockKey, String token)
    {
        try
        {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), token);
        }
        catch (Exception e)
        {
            log.warn("Failed to release MQ idempotency lock {}: {}", lockKey, e.getMessage());
        }
    }

    @Override
    public void destroy()
    {
        lockRenewer.shutdownNow();
    }
}
