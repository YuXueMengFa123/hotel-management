# INIT-04 Nacos 配置与服务发现说明

- 日期：2026-12-29
- 对应任务：S4-06（D4-06）
- 配置源目录：`deploy/local/nacos/configs/`

## 1. 当前配置

本地 Nacos 使用默认公开命名空间（`tenant_id` 为空，`DEFAULT_GROUP`），共 13 份配置（`evidence/INIT-04/s4-06-nacos-config-list.txt`）：

- 共享：`application-dev.yml`
- 9 个酒店服务：`hotel-platform-dev.yml`、`hotel-merchant-dev.yml`、`hotel-ops-dev.yml`、`hotel-product-dev.yml`、`hotel-inventory-dev.yml`、`hotel-order-dev.yml`、`hotel-trade-dev.yml`、`hotel-member-dev.yml`、`hotel-message-dev.yml`
- 已有应用：`ruoyi-auth-dev.yml`、`ruoyi-gateway-dev.yml`、`ruoyi-system-dev.yml`

所有 9 个酒店服务 `bootstrap.yml` 均配置：

```yaml
spring:
  cloud:
    nacos:
      discovery:
        server-addr: ${NACOS_SERVER_ADDR:127.0.0.1:8848}
        namespace: ${NACOS_NAMESPACE:}
      config:
        server-addr: ${NACOS_SERVER_ADDR:127.0.0.1:8848}
        namespace: ${NACOS_NAMESPACE:}
  config:
    file-extension: yml
    import:
      - nacos:application-${spring.profiles.active}.${spring.config.file-extension}
      - nacos:${spring.application.name}-${spring.profiles.active}.${spring.config.file-extension}
```

## 2. 验证结果

- `hotel-config-init` 启动发布以及单独重发后，13 份配置存在；
- 9 个酒店服务注册到 Nacos，gateway `/actuator/health` 显示发现 12 个服务；
- 所有 9 个酒店服务健康检查均有 `discovery=UP`；共享 `application-dev.yml` 中的 `management.endpoint.health.show-details` 与 trace 等公共配置已导入。
- 配置发布命令：`docker compose -f deploy/local/docker-compose.yml run --rm hotel-config-init`（脚本 `deploy/local/nacos/publish-configs.sh`）。

## 3. 风险与限制

- **本地 Nacos 鉴权关闭**：`NACOS_AUTH_ENABLE=false`，`nacos.core.auth.enabled=false`；打开需要同时为 config-init、发布脚本和 12 个应用客户端提供登录凭据，本阶段未启用，必须作为生产部署前强制整改项。
- 本地 Nacos 元数据库使用专用 `hotel_nacos` 账号；验证见数据库账号证据。
- 本轮未新增 Nacos 命名空间隔离；服务端命名空间仍为默认公开空间，租户隔离由业务上下文与数据层实现，不由 Nacos 命名空间承担。
