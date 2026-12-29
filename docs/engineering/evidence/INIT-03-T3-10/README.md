# INIT-03 T3-10 九服务启动顺序与回归

- 执行日期：2026-12-29（环境信息 + 本轮启动/Smoke 留档）
- 依据：INIT-03 任务书 V1.2.1 §7.6；S3-03A 服务端口/上下文
- 结论：**PASS（9 个端口可启动；9301/9302/9309 经健康检查/重启与系统 Smoke；其余 6 个骨架无业务端点，文档已限定）**

## 服务与端口

| 服务 | 端口 | 本阶段状态 | 证据 |
|---|---|---|---|
| hotel-platform | 9301 | healthy，重启通过 | `restart-platform-merchant-ops.txt` |
| hotel-merchant | 9302 | healthy，重启通过 | `restart-platform-merchant-ops.txt` |
| hotel-product | 9303 | 骨架启动、Tomcat 端口可监听、停止后端口释放 | `skeleton-services-startup.txt` |
| hotel-inventory | 9304 | 同上 | 同上 |
| hotel-order | 9305 | 同上 | 同上 |
| hotel-trade | 9306 | 同上 | 同上 |
| hotel-member | 9307 | 同上 | 同上 |
| hotel-message | 9308 | 同上 | 同上 |
| hotel-ops | 9309 | healthy，重启通过 | `restart-platform-merchant-ops.txt` |

- 顺序：MySQL/Redis/Nacos -> RocketMQ namesrv/broker -> 网关/认证/系统 -> 酒店服务；3 个有上下文的 Java 服务经 Docker healthcheck，6 个骨架目前没有 Spring Boot Actuator，仅验证启动日志 `Tomcat started on port 930x`、HTTP 端口接受（无业务接口）和进程终止后端口释放。
- 系统 Smoke（`system-smoke.txt`）：admin 登录 200；`/system/user/getInfo` 返回 roles/permissions、租户字段与 `availableTenants`（2 项）；`/system/user/getRouters` 200（4 个路由）；`/system/user/list` 200（total=3）。后台系统模块未因租户改造破坏既有管理链路。
- 环境：Java 21.0.7、Maven 3.9.9、MySQL 8.0.46、Redis 7.4.12、Nacos v3.0.2、RocketMQ 5.3.1（`environment.txt`）；当前 Compose 已纳入 hotel-merchant，12 个 hotel-* 容器运行。
- 回归：完整测试最新为 185 个通过（见 [T3-01 README](../INIT-03-T3-01/README.md)、`s3-09-test.log`）；S3-08 当时快照为 145 个测试（含新增 auth 7 + merchant 5），T3-04/05/06/08 定向复跑当时 92 个；评审修复后 T3-06 定向为 45 个（与 T3-04 14、T3-05 10、T3-08 30 合计 99 个定向测试）；共 32 模块 clean package 构建 SUCCESS。
- S3-09 依赖治理回归（2026-12-29）：`hotel-platform` 重建后重启，容器 healthy、RocketMQ 消费监听正常；角色撤销/授予运行链路通过，证据见 [T3-05 依赖治理回归](../INIT-03-T3-05/dependency-remediation-regression.txt)。

## 限制

- 6 个骨架服务当前没有业务接口和上下文过滤器组件；仅证明“可启动/端口监听/可停止”，不证明业务健康或上下文接入。S3-03A/任务书要求这些服务未来接入时必须复用统一的 `X-Hotel-Context` 校验，届时补业务健康/上下文验证。
- T3-10 的“无错误日志/错误级别不出现”以启动日志与健康检查为准；骨架服务的日志未见业务错误。
