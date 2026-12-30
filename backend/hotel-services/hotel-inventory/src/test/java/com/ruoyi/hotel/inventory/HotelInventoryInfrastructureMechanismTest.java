package com.ruoyi.hotel.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;
import com.ruoyi.common.redis.config.HotelRedisKeyFactory;

/**
 * 骨架服务机制测试：验证统一基础设施依赖、公共 Outbox 本地事务提交/回滚和租户 Key 约定。
 * 当前无业务入口，机制测试不代表业务行为已验收。
 */
@SpringBootTest(classes = HotelInventoryApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.cloud.bootstrap.enabled=false",
                "spring.cloud.nacos.config.enabled=false",
                "spring.cloud.nacos.discovery.enabled=false",
                "spring.config.import=optional:file:./nonexistent-test-import.yml",
                "spring.datasource.url=jdbc:h2:mem:hotel_inventory_mechanism;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.sql.init.mode=never",
                "spring.autoconfigure.exclude=org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration",
                "hotel.outbox.publisher-enabled=false",
                "hotel.redis.key-prefix=hotel-test"
        })
class HotelInventoryInfrastructureMechanismTest
{
    @Autowired
    private HotelOutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private HotelRedisKeyFactory keyFactory;

    @BeforeEach
    void createOutboxTable()
    {
        jdbcTemplate.execute("DROP TABLE IF EXISTS ht_event_outbox");
        jdbcTemplate.execute("""
                CREATE TABLE ht_event_outbox (
                  id BIGINT PRIMARY KEY, tenant_id BIGINT NULL, merchant_id BIGINT NULL, store_id BIGINT NULL,
                  operator_id BIGINT NULL, trace_id VARCHAR(128) NOT NULL, event_id VARCHAR(128) NOT NULL,
                  aggregate_type VARCHAR(64) NOT NULL, aggregate_id VARCHAR(128) NOT NULL,
                  event_type VARCHAR(128) NOT NULL, payload CLOB NOT NULL, publish_status VARCHAR(16) NOT NULL,
                  retry_count INT NOT NULL, next_retry_time TIMESTAMP NULL, publish_time TIMESTAMP NULL,
                  create_time TIMESTAMP NOT NULL, CONSTRAINT uk_inventory_outbox_event_id UNIQUE (event_id)
                )
                """);
    }

    @Test
    void outboxCommitsAndRollsBackWithTheServiceLocalTransaction()
    {
        Instant now = Instant.now();
        transactionTemplate.executeWithoutResult(status -> outboxRepository.insert(1L, 1001L, 7L, "trace-1",
                "inventory-event-1", "ROOM", "1", "ROOM_CREATED", "{\"data\":{}}", now));
        assertEquals(1, count());

        assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status ->
        {
            outboxRepository.insert(2L, 1001L, 7L, "trace-2", "inventory-event-2", "ROOM", "2", "ROOM_CREATED",
                    "{\"data\":{}}", now);
            throw new IllegalStateException("simulated business rollback");
        }));
        assertEquals(1, count());
    }

    @Test
    void tenantRedisKeysUseTheServiceKeyContract()
    {
        String tenantKey = keyFactory.tenantKey(1001L, "inventory", "room");
        assertTrue(tenantKey.startsWith("hotel-test:tenant:1001:inventory:"));
        assertTrue(!tenantKey.equals(keyFactory.tenantKey(1002L, "inventory", "room")));
    }

    private int count()
    {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_event_outbox", Integer.class);
        return count == null ? 0 : count;
    }
}
