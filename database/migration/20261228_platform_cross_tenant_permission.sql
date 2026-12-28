-- 平台级跨租户只读权限点（全新环境与已有环境均可执行，重复执行不新增重复权限）。
-- 该权限点仅面向平台管理员：系统 admin 通过 *:*:* 通配权限持有，不授予任何租户角色。
USE `ry-cloud`;

INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`,
    `route_name`, `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`, `create_by`,
    `create_time`, `update_by`, `update_time`, `remark`)
SELECT 1061, '平台跨租户查询', 1, 10, '#', '', '', '', 1, 0, 'F', '0', '0', 'hotel:platform:cross-tenant', '#',
       'admin', NOW(), '', NULL, '仅授予平台管理员的跨租户只读查询权限'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `sys_menu` WHERE `perms` = 'hotel:platform:cross-tenant');
