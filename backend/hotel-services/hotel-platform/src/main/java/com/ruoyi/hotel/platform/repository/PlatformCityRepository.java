package com.ruoyi.hotel.platform.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import com.ruoyi.hotel.platform.service.PageResult;
import com.ruoyi.hotel.platform.service.PlatformCityView;

/**
 * 平台全局城市仓储。父级城市通过 parent_id 自关联，省份编码由父级 city_code 映射。
 */
@Repository
public class PlatformCityRepository
{
    private static final String ROW_SELECT = """
            SELECT c.id, c.parent_id, p.city_code AS province_code, c.city_code, c.city_name,
                   c.city_level, c.sort_no, c.status, c.version
            FROM ht_city c
            LEFT JOIN ht_city p ON p.id = c.parent_id
            """;

    private static final String INSERT_SQL = """
            INSERT INTO ht_city (id, parent_id, city_code, city_name, city_level, sort_no, status, version)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String UPDATE_SQL = """
            UPDATE ht_city
            SET city_name = ?, parent_id = ?, city_level = ?, sort_no = ?, version = version + 1
            WHERE id = ? AND version = ?
            """;

    private static final String UPDATE_STATUS_SQL = """
            UPDATE ht_city
            SET status = ?, version = version + 1
            WHERE id = ? AND version = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public PlatformCityRepository(JdbcTemplate jdbcTemplate)
    {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PageResult<PlatformCityView> search(String keyword, String status, int pageNum, int pageSize)
    {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (keyword != null)
        {
            where.append(" AND (c.city_code LIKE CONCAT('%', ?, '%') OR c.city_name LIKE CONCAT('%', ?, '%'))");
            params.add(keyword);
            params.add(keyword);
        }
        if (status != null)
        {
            where.append(" AND c.status = ?");
            params.add("ACTIVE".equals(status) ? 1 : 0);
        }
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_city c" + where, Integer.class,
                params.toArray());
        long total = count == null ? 0L : count;
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(pageSize);
        pageParams.add((long) (pageNum - 1) * pageSize);
        List<PlatformCityView> rows = jdbcTemplate.query(ROW_SELECT + where
                + " ORDER BY c.sort_no ASC, c.id ASC LIMIT ? OFFSET ?", this::mapView, pageParams.toArray());
        return new PageResult<>(List.copyOf(rows), total, pageNum, pageSize);
    }

    public PlatformCityRow findRowById(Long cityId)
    {
        List<PlatformCityRow> rows = jdbcTemplate.query(ROW_SELECT + " WHERE c.id = ?", this::mapRow, cityId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public PlatformCityRow findRowByCode(String cityCode)
    {
        List<PlatformCityRow> rows = jdbcTemplate.query(ROW_SELECT + " WHERE c.city_code = ?", this::mapRow,
                cityCode);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public boolean existsByCode(String cityCode)
    {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_city WHERE city_code = ?",
                Integer.class, cityCode);
        return count != null && count > 0;
    }

    public boolean hasChildren(long cityId)
    {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ht_city WHERE parent_id = ?",
                Integer.class, cityId);
        return count != null && count > 0;
    }

    public void insert(PlatformCityRow row)
    {
        jdbcTemplate.update(INSERT_SQL, row.id(), row.parentId(), row.cityCode(), row.cityName(), row.cityLevel(),
                row.sortNo(), row.status(), row.version());
    }

    public int update(Long cityId, String cityName, long parentId, int cityLevel, int sortNo, long expectedVersion)
    {
        return jdbcTemplate.update(UPDATE_SQL, cityName, parentId, cityLevel, sortNo, cityId, expectedVersion);
    }

    public int updateStatus(Long cityId, int status, long expectedVersion)
    {
        return jdbcTemplate.update(UPDATE_STATUS_SQL, status, cityId, expectedVersion);
    }

    private PlatformCityView mapView(ResultSet rs, int rowNum) throws SQLException
    {
        return new PlatformCityView(rs.getLong("id"), rs.getString("city_code"), rs.getString("city_name"),
                rs.getString("province_code"), rs.getInt("sort_no"), statusName(rs.getInt("status")),
                rs.getLong("version"));
    }

    private PlatformCityRow mapRow(ResultSet rs, int rowNum) throws SQLException
    {
        return new PlatformCityRow(rs.getLong("id"), rs.getLong("parent_id"), rs.getString("province_code"),
                rs.getString("city_code"), rs.getString("city_name"), rs.getInt("city_level"), rs.getInt("sort_no"),
                rs.getInt("status"), rs.getLong("version"), null);
    }

    private static String statusName(int status)
    {
        return status == 1 ? "ACTIVE" : "DISABLED";
    }
}
