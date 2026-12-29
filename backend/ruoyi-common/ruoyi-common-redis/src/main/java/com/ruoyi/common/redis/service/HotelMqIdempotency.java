package com.ruoyi.common.redis.service;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.ruoyi.common.redis.config.HotelRedisKeyFactory;
import com.ruoyi.common.redis.config.HotelRedisProperties;

/**
 * RocketMQ 消费幂等公共组件。
 *
 * <p>使用短锁串行化同一消息的并发消费，成功后写入去重标记；处理失败释放锁并抛出，
 * 由 RocketMQ 按重试策略重新投递。数据库副作用本身必须幂等或与业务幂等表配合。</p>
 */
public class HotelMqIdempotency
{
    private static final Duration LOCK_TTL = Duration.ofSeconds(60);
    private final StringRedisTemplate redisTemplate;
    private final HotelRedisKeyFactory keyFactory;
    private final Duration doneTtl;

    public HotelMqIdempotency(StringRedisTemplate redisTemplate, HotelRedisKeyFactory keyFactory,
            HotelRedisProperties properties)
    {
        this.redisTemplate = redisTemplate;
        this.keyFactory = keyFactory;
        this.doneTtl = properties.getMqIdempotencyTtl() != null && !properties.getMqIdempotencyTtl().isNegative()
                && !properties.getMqIdempotencyTtl().isZero()
                ? properties.getMqIdempotencyTtl() : Duration.ofHours(24);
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
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", LOCK_TTL);
        if (!Boolean.TRUE.equals(locked))
        {
            throw new IllegalStateException("同一消息正在被其他消费者处理，稍后重试");
        }
        try
        {
            action.run();
            redisTemplate.opsForValue().set(doneKey, "1", doneTtl);
            return true;
        }
        finally
        {
            redisTemplate.delete(lockKey);
        }
    }
}
