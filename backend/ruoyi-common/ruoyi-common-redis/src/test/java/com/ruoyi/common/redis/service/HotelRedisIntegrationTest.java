package com.ruoyi.common.redis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Duration;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import com.ruoyi.common.redis.config.HotelRedisKeyFactory;
import com.ruoyi.common.redis.config.HotelRedisProperties;

/**
 * 真实 Redis 集成测试，使用本地 Compose Redis（127.0.0.1:16379）。
 * 仅在显式设置 HOTEL_REDIS_INTEGRATION=true 时执行，普通 CI 不依赖外部 Redis。
 */
@EnabledIfEnvironmentVariable(named = "HOTEL_REDIS_INTEGRATION", matches = "true")
class HotelRedisIntegrationTest
{
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;
    private String prefix;
    private HotelRedisProperties properties;
    private HotelRedisKeyFactory keys;
    private HotelMqIdempotency idempotency;

    @BeforeAll
    static void connect()
    {
        String host = System.getenv().getOrDefault("HOTEL_REDIS_IT_HOST", "127.0.0.1");
        int port = Integer.parseInt(System.getenv().getOrDefault("HOTEL_REDIS_IT_PORT", "16379"));
        connectionFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port));
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void disconnect()
    {
        if (connectionFactory != null)
        {
            connectionFactory.destroy();
        }
    }

    @BeforeEach
    void setUp()
    {
        prefix = "hotel-it-" + UUID.randomUUID().toString().substring(0, 8);
        properties = new HotelRedisProperties();
        properties.setKeyPrefix(prefix);
        properties.setMqIdempotencyTtl(Duration.ofMinutes(5));
        keys = new HotelRedisKeyFactory(properties);
        idempotency = new HotelMqIdempotency(redis, keys, properties);
    }

    @AfterEach
    void cleanUp()
    {
        idempotency.destroy();
        Set<String> keysToDelete = redis.keys(prefix + ":*");
        if (keysToDelete != null && !keysToDelete.isEmpty())
        {
            redis.delete(keysToDelete);
        }
    }

    @Test
    void tenantKeysAreIsolatedAndSerializeUtf8ValuesWithTtl()
    {
        String tenant1001 = keys.tenantKey(1001, "profile", "user");
        String tenant1002 = keys.tenantKey(1002, "profile", "user");

        redis.opsForValue().set(tenant1001, "租户1001-原始值", Duration.ofMinutes(5));

        assertEquals("租户1001-原始值", redis.opsForValue().get(tenant1001));
        assertNull(redis.opsForValue().get(tenant1002));

        redis.opsForValue().set(tenant1002, "租户1002-覆盖值", Duration.ofMinutes(5));
        assertEquals("租户1001-原始值", redis.opsForValue().get(tenant1001));
        assertEquals("租户1002-覆盖值", redis.opsForValue().get(tenant1002));
        Long ttl = redis.getExpire(tenant1001, TimeUnit.SECONDS);
        assertTrue(ttl != null && ttl > 0 && ttl <= 300);
    }

    @Test
    void concurrentDuplicateIsRejectedAndDoneMarkerSkipsReplay() throws Exception
    {
        String group = "hotel-it-group";
        String eventId = "event-" + UUID.randomUUID();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger executions = new AtomicInteger();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try
        {
            Future<Boolean> first = executor.submit(() -> idempotency.executeOnce(group, eventId, () ->
            {
                executions.incrementAndGet();
                entered.countDown();
                await(release);
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));

            assertThrows(IllegalStateException.class,
                    () -> idempotency.executeOnce(group, eventId, executions::incrementAndGet));

            release.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS));
            assertEquals(1, executions.get());
            assertFalse(idempotency.executeOnce(group, eventId, executions::incrementAndGet));
            assertEquals(1, executions.get());

            String doneKey = keys.hashedGlobalKey("mq-idem-done", group + "|" + eventId);
            String lockKey = keys.hashedGlobalKey("mq-idem-lock", group + "|" + eventId);
            assertTrue(Boolean.TRUE.equals(redis.hasKey(doneKey)));
            assertFalse(Boolean.TRUE.equals(redis.hasKey(lockKey)));
            Long ttl = redis.getExpire(doneKey, TimeUnit.SECONDS);
            assertTrue(ttl != null && ttl > 0 && ttl <= 300);
        }
        finally
        {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void lockIsRenewedWhileActionRunsBeyondInitialLease() throws Exception
    {
        HotelMqIdempotency shortLease = new HotelMqIdempotency(redis, keys, properties,
                Duration.ofMillis(1500), Duration.ofMillis(300));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try
        {
            Future<Boolean> first = executor.submit(() -> shortLease.executeOnce("renew-group", "renew-event", () ->
            {
                entered.countDown();
                await(release);
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            // 初始租约 1.5 秒，等待 2.2 秒后锁仍应存在（已由续租脚本延长）。
            Thread.sleep(2200);
            assertThrows(IllegalStateException.class,
                    () -> shortLease.executeOnce("renew-group", "renew-event", () -> { }));
            release.countDown();
            assertTrue(first.get(5, TimeUnit.SECONDS));
        }
        finally
        {
            release.countDown();
            executor.shutdownNow();
            shortLease.destroy();
        }
    }

    @Test
    void businessFailureReleasesLockAndAllowsRetry()
    {
        String group = "failure-group";
        String eventId = "failure-event";
        AtomicInteger executions = new AtomicInteger();

        assertThrows(IllegalStateException.class, () -> idempotency.executeOnce(group, eventId, () ->
        {
            executions.incrementAndGet();
            throw new IllegalStateException("business failure");
        }));
        String lockKey = keys.hashedGlobalKey("mq-idem-lock", group + "|" + eventId);
        assertFalse(Boolean.TRUE.equals(redis.hasKey(lockKey)));

        assertTrue(idempotency.executeOnce(group, eventId, executions::incrementAndGet));
        assertFalse(idempotency.executeOnce(group, eventId, executions::incrementAndGet));
        assertEquals(2, executions.get());
    }

    @Test
    void staleOwnerCannotReleaseAnotherOwnersLock()
    {
        String lockKey = keys.hashedGlobalKey("mq-idem-lock", "owner-group|owner-event");
        redis.opsForValue().set(lockKey, "owner-B", Duration.ofSeconds(30));
        DefaultRedisScript<Long> unlock = new DefaultRedisScript<>(
                "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
                Long.class);

        assertEquals(0L, redis.execute(unlock, List.of(lockKey), "owner-A"));
        assertEquals("owner-B", redis.opsForValue().get(lockKey));
        assertEquals(1L, redis.execute(unlock, List.of(lockKey), "owner-B"));
        assertFalse(Boolean.TRUE.equals(redis.hasKey(lockKey)));
    }

    @Test
    void unavailableRedisFailsClosedWithoutRunningConsumerAction()
    {
        LettuceConnectionFactory unavailable = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", 16399));
        unavailable.afterPropertiesSet();
        StringRedisTemplate unavailableRedis = new StringRedisTemplate(unavailable);
        unavailableRedis.afterPropertiesSet();
        HotelMqIdempotency unavailableIdempotency = new HotelMqIdempotency(unavailableRedis, keys, properties,
                Duration.ofMillis(500), Duration.ofMillis(200));
        AtomicInteger executions = new AtomicInteger();
        try
        {
            assertThrows(RuntimeException.class,
                    () -> unavailableIdempotency.executeOnce("unavailable-group", "unavailable-event",
                            executions::incrementAndGet));
            assertEquals(0, executions.get());
        }
        finally
        {
            unavailableIdempotency.destroy();
            unavailable.destroy();
        }
    }

    @Test
    void unavailableRedisFailsClosedThenProcessesOnceAfterEndpointReturns() throws Exception
    {
        int port = 16399;
        LettuceConnectionFactory factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration("127.0.0.1", port));
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        HotelMqIdempotency recovering = new HotelMqIdempotency(template, keys, properties,
                Duration.ofMillis(500), Duration.ofMillis(200));
        AtomicInteger executions = new AtomicInteger();
        TcpForwarder forwarder = null;
        try
        {
            assertThrows(RuntimeException.class,
                    () -> recovering.executeOnce("recover-group", "recover-event", executions::incrementAndGet));
            assertEquals(0, executions.get());

            forwarder = new TcpForwarder(port, 16379);
            forwarder.start();
            RuntimeException lastFailure = null;
            boolean firstExecution = false;
            for (int attempt = 0; attempt < 20 && !firstExecution; attempt++)
            {
                try
                {
                    firstExecution = recovering.executeOnce("recover-group", "recover-event",
                            executions::incrementAndGet);
                }
                catch (RuntimeException e)
                {
                    lastFailure = e;
                    Thread.sleep(250);
                }
            }
            assertTrue(firstExecution, "Redis client did not recover after endpoint returned: " + lastFailure);
            assertEquals(1, executions.get());
            assertFalse(recovering.executeOnce("recover-group", "recover-event", executions::incrementAndGet));
        }
        finally
        {
            recovering.destroy();
            if (forwarder != null)
            {
                forwarder.close();
            }
            factory.destroy();
        }
    }

    private static final class TcpForwarder
    {
        private final int listenPort;
        private final int targetPort;
        private final ExecutorService pool = Executors.newCachedThreadPool();
        private final List<Socket> sockets = new CopyOnWriteArrayList<>();
        private volatile ServerSocket serverSocket;

        private TcpForwarder(int listenPort, int targetPort)
        {
            this.listenPort = listenPort;
            this.targetPort = targetPort;
        }

        private void start() throws Exception
        {
            serverSocket = new ServerSocket(listenPort);
            pool.submit(() ->
            {
                while (!serverSocket.isClosed())
                {
                    try
                    {
                        Socket client = serverSocket.accept();
                        Socket upstream = new Socket("127.0.0.1", targetPort);
                        sockets.add(client);
                        sockets.add(upstream);
                        pool.submit(() -> copy(client, upstream));
                        pool.submit(() -> copy(upstream, client));
                    }
                    catch (Exception ignored)
                    {
                        if (serverSocket.isClosed())
                        {
                            return;
                        }
                    }
                }
            });
        }

        private static void copy(Socket from, Socket to)
        {
            try (InputStream in = from.getInputStream(); OutputStream out = to.getOutputStream())
            {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) >= 0)
                {
                    out.write(buffer, 0, read);
                    out.flush();
                }
            }
            catch (Exception ignored)
            {
                // 连接关闭即结束转发。
            }
        }

        private void close()
        {
            try
            {
                if (serverSocket != null)
                {
                    serverSocket.close();
                }
            }
            catch (Exception ignored)
            {
            }
            for (Socket socket : new ArrayList<>(sockets))
            {
                try
                {
                    socket.close();
                }
                catch (Exception ignored)
                {
                }
            }
            pool.shutdownNow();
        }
    }

    private static void await(CountDownLatch latch)
    {
        try
        {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待并发测试闩锁被中断", e);
        }
    }
}
