package com.ruoyi.hotel.platform.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.ruoyi.hotel.platform.service.PlatformConfigView;

/**
 * 平台全局配置仓储。ht_platform_config 不属于任何租户，SQL 不经过 TenantJdbcTemplate。
 */
@Repository
public class PlatformConfigRepository
{
    private static final String SELECT_SQL = """
            SELECT config_key, config_value, config_type, config_desc, version, update_time
            FROM ht_platform_config
            """;

    private static final String UPDATE_SQL = """
            UPDATE ht_platform_config
            SET config_value = ?, version = version + 1, update_time = CURRENT_TIMESTAMP(3)
            WHERE config_key = ? AND version = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public PlatformConfigRepository(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<PlatformConfigView> findAll()
    {
        return jdbcTemplate.query(SELECT_SQL + " ORDER BY config_key, id", this::map);
    }

    public Optional<PlatformConfigView> findByKey(String configKey)
    {
        List<PlatformConfigView> rows = jdbcTemplate.query(SELECT_SQL + " WHERE config_key = ?", this::map,
                configKey);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public int updateValue(String configKey, String configValue, long expectedVersion)
    {
        return jdbcTemplate.update(UPDATE_SQL, configValue, configKey, expectedVersion);
    }

    private PlatformConfigView map(ResultSet rs, int rowNum) throws SQLException
    {
        return new PlatformConfigView(rs.getString("config_key"), rs.getString("config_value"),
                rs.getString("config_type"), rs.getString("config_desc"), rs.getLong("version"),
                isoUtc(rs, "update_time"));
    }

    static String isoUtc(ResultSet rs, String column) throws SQLException
    {
        LocalDateTime value = rs.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC).toString();
    }
}
