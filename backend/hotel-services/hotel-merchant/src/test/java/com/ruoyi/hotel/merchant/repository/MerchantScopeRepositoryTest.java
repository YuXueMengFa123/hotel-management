package com.ruoyi.hotel.merchant.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.system.api.model.MerchantScopeData;

class MerchantScopeRepositoryTest
{
    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void combinesEmployeeMerchantsAndStoreAssignments()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, 200L, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        StubJdbcTemplate jdbc = new StubJdbcTemplate();
        MerchantScopeRepository repository = new MerchantScopeRepository(jdbc);

        MerchantScopeData scope = repository.findUserScope(7L);

        assertEquals(java.util.Set.of(11L, 12L, 13L), scope.getMerchantIds());
        assertEquals(java.util.Set.of(12L, 13L), scope.getStoreMerchantIds());
        assertEquals(java.util.Set.of(501L, 502L), scope.getStoreIds());
        assertEquals(2, jdbc.calls.size());
        for (Object[] args : jdbc.calls)
        {
            assertEquals(100L, args[0]);
            assertEquals(7L, args[1]);
        }
    }

    @Test
    void usesCurrentContextTenantAndSuppliedUserForEveryQuery()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 200L, 300L, 8L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        StubJdbcTemplate jdbc = new StubJdbcTemplate();
        MerchantScopeRepository repository = new MerchantScopeRepository(jdbc);

        repository.findUserScope(8L);

        assertEquals(2, jdbc.calls.size());
        for (Object[] args : jdbc.calls)
        {
            assertEquals(200L, args[0]);
            assertEquals(8L, args[1]);
        }
    }

    @Test
    void rejectsMissingOrTenantlessContextBeforeAnyQuery()
    {
        StubJdbcTemplate missingContextJdbc = new StubJdbcTemplate();
        MerchantScopeRepository missingContextRepository = new MerchantScopeRepository(missingContextJdbc);
        assertThrows(IllegalStateException.class, () -> missingContextRepository.findUserScope(7L));
        assertTrue(missingContextJdbc.calls.isEmpty());

        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, null, 200L, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        StubJdbcTemplate tenantlessJdbc = new StubJdbcTemplate();
        MerchantScopeRepository tenantlessRepository = new MerchantScopeRepository(tenantlessJdbc);
        assertThrows(IllegalStateException.class, () -> tenantlessRepository.findUserScope(7L));
        assertTrue(tenantlessJdbc.calls.isEmpty());
    }

    private static class StubJdbcTemplate extends JdbcTemplate
    {
        private final List<Object[]> calls = new ArrayList<>();

        @Override
        @SuppressWarnings("unchecked")
        public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args)
        {
            calls.add(args);
            if (sql.contains("ht_merchant_user"))
            {
                return (List<T>) List.of(11L, 12L);
            }
            if (sql.contains("ht_store_user"))
            {
                return (List<T>) List.of(new MerchantScopeRepository.StoreAssignment(12L, 501L),
                        new MerchantScopeRepository.StoreAssignment(13L, 502L));
            }
            return List.of();
        }
    }
}
