# S5-04 平台配置与城市基础数据证据说明

> 任务：S5-04 平台基础管理实施（平台配置、城市基础数据）｜日期：2026-12-31｜分支：`feature/init-05-platform-base`｜状态：实施完成，待 S5-10/S5-11/S5-13 与 G3 汇总复核

## 1. 范围与环境

- 依据：已批准 G1-03（平台配置、城市接口）、G1-02（权限码）、G1-05（状态/CAS）、G1-07（审计/Trace）、G1-08（TC-PLAT-01～08 的 S5-04 后端部分）。S5-04 不包含 S5-11 前端页面，也不替代表 S5-10 的全接口越权矩阵与 S5-13 的对抗/回归。
- 后端：Oracle JDK `21.0.7`，Maven 3.9.9；`hotel-platform-1.0.0-SNAPSHOT.jar` SHA-256 `ad7e62d706ae0a3845054cd6ca59d42dcdb43036c76659ede948e7049e9550c1`。
- 数据库：与共享库隔离的临时 `mysql:8.0` 容器，实际版本 **8.0.46**，库表由 V1.3 基线 + V1.4 迁移初始化；另启用审计接收器，将平台服务发出的 BusinessAudit 事件写入 `hotel_ops.ht_business_audit_log`（表结构沿用 INIT-03 审计迁移）。
- 上下文：测试用 Ed25519 密钥、临时数据库口令和认证方式仅保存在本机临时运行目录，**不提交仓库**；本目录仅保存脱敏后的响应、日志、计数和数据库投影。`hotel-platform` 监听 `127.0.0.1:19301`，通过真实 HTTP 与 MySQL 持久化验证，不经过网关转发；网关鉴权与路径白名单由单测覆盖（见 `gateway-common-tests.log`）。

## 2. 本地校验命令与结果

在 `backend` 目录执行：

1. `mvn -q -pl hotel-services/hotel-platform -am test`：exit 0；聚合报告见 `test-summary.json`（`hotel-platform` 54 tests/11 suites，0 failure/error；`ruoyi-common-core` 111、`ruoyi-common-redis` 19（7 skipped，12 executed））。
2. `mvn -q -pl hotel-services/hotel-platform -am -DskipTests package`：exit 0；生成可执行 JAR。
3. `mvn -q -pl ruoyi-gateway -am test`：exit 0；`ruoyi-gateway` 12 tests/2 suites，0 failure/error（见 `test-summary.json` 与 `gateway-common-tests.log`）。
4. 以隔离 MySQL 启动上述 JAR，清理隔离库后执行 23 个真实 HTTP 用例：`TOTAL=23 PASSED=23 FAILED=0`，生成 `http-results.json`。

说明：Surefire 原始单测日志中可能含本地路径与普通测试输出，不含运行密钥/数据库口令；`test-summary.json` 为最终 XML 报告的汇总。

## 3. 真实接口场景摘要

`http-results.json` 记录 23 个请求的名称、方法、路径、traceId、HTTP 状态、业务 `code`、响应数据与断言结论，全部通过：

| 类别 | 覆盖场景 | 结果 |
| --- | --- | --- |
| 平台配置 | 白名单列表、敏感键不返回（404）、无 update 权限 403、敏感键/非白名单/非法 INT 400、成功更新 CAS（version 0→1、落库与审计）、旧版本 409、未认证 401 | 8/8 PASS |
| 城市数据及其他 | 平台读列表、无 create 权限 403、省/地市创建、重复 code 409、更新成功 CAS（version 0→1、名称/排序变更）、cityCode 不可变 409、旧版本 409、停用 CAS、停用旧版本 409、同态 409、USER 上下文 403、内部 SERVICE 查询 200（反映停用状态）、平台上下文访问内部接口 403、未认证 401 | 15/15 PASS（总计 23/23） |

## 4. 数据库与审计核对

- `db-counts.json`：`platformConfigCount=2`、`cityCount=3`、`auditCount=18`、`deniedCount=4`。
- `platform-configs.jsonl`：最终 `booking.advanceDays=31/version=1`，白名单配置 `hotel.name` 保持未改；敏感键和非白名单配置没有写入。
- `cities.jsonl`：`SH` 为省/直辖市（`parentId=0`、`cityLevel=1`）、停用 `status=0/version=1`；`SH01` 为地市、`parentId` 指向 SH 的精确雪花 ID、`version=1`、名称/排序已更新。
- `audit-rows.jsonl`：18 条业务审计，覆盖 `PLATFORM_CONFIG_UPDATED(_REJECTED)`、`CITY_CREATED(_REJECTED)`、`CITY_UPDATED(_REJECTED)`、`CITY_STATUS_CHANGED(_REJECTED)`、`ACCESS_DENIED`；`ACCESS_DENIED` 4 条含平台权限不足（config/city create）、USER 调用平台状态接口、PLATFORM 调用内部城市接口。每条成功/拒绝请求的 `request_id` 与响应 traceId 可对应。
- 审计明细不记录 `configValue` 原值；敏感键仅记录键名和 `SENSITIVE_CONFIG_FORBIDDEN` 拒绝码，不记录值。内部接口非 SERVICE 拒绝现已写入 `ACCESS_DENIED`（`requiredPermission=SERVICE`），覆盖 G1-07「已认证拒绝留痕」要求。

> 注：`auditCount=18` 对应最终 23 用例运行；其中 `PLATFORM_CONFIG_UPDATED_REJECTED` 4 条分别为敏感键、非白名单键、旧版本冲突和非法 INT 值。

## 5. 文件清单

| 文件 | 内容 |
| --- | --- |
| `http-results.json` | 23 个最终真实 HTTP 请求与断言 |
| `test-summary.json` | 最终 Surefire 按模块测试套件/用例/跳过汇总 |
| `hotel-platform-tests.log` | `hotel-platform -am test` Maven 控制台日志 |
| `gateway-common-tests.log` | `ruoyi-gateway -am test` Maven 控制台日志 |
| `audit-rows.jsonl` | 最终隔离库 18 条业务审计逐行 JSON（已脱敏投影） |
| `platform-configs.jsonl` | 最终平台配置表投影 |
| `cities.jsonl` | 最终城市表投影 |
| `db-counts.json` | 最终计数核对 |
| `sha256.txt` | 本目录交付文件的 SHA-256 清单（不含自身） |

## 6. 未在本任务中覆盖的事项

- S5-11 前端页面、交互、无权限/空态/确认留 S5-11；S5-04 仅交付后端 API/服务/单测/接口证据。
- 平台配置/城市全量权限矩阵、网关端到端转发、门店引用停用城市 `CITY_NOT_AVAILABLE`、INIT-03/04 全回归分别在 S5-10/S5-13 汇总；本任务只覆盖 S5-04 范围内权限码、直接服务 HTTP 与核心持久化/审计。
- 临时运行脚本含本机测试凭据和私钥，不纳入仓库；正式复现按 G1-03/G1-08 与部署环境注入密钥。
