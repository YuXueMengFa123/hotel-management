# INIT-05 G1-07 审计、日志脱敏与 Trace 规范 V1.1（待批准）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | V1.1-g1-draft（待批准） |
| 编制日期 | 2026-12-31 |
| 基线 | HLD V1.3、DB V1.3、任务书 V1.1、INIT-03 审计基线、G1-02/03/05/06 |
| 状态 | 待项目负责人审批 |

修订记录：V1.1-g1-draft（2026-12-31）冻结审计范围、写入原子性、敏感字段脱敏与 Trace 传播规则。

## 1. 目标与边界

1. 关键业务操作可追溯：谁在何时、以何身份和范围、对哪个对象做了什么、前后状态及结果，可通过 `trace_id` 关联应用日志与 Outbox。
2. 审计只追加，不提供 UPDATE/DELETE API 或页面；业务代码不得暴露修改/删除审计记录的方法。本期不新增审计查询页面，历史查询由授权只读通道/后续阶段提供。
3. 日志与审计记录不得泄露密码、令牌、密钥、完整证件/银行卡、完整联系方式等敏感数据；错误响应不返回堆栈、SQL、内部主机名或第三方原文。
4. 复用现有 `ht_business_audit_log` 与日志框架，不新增审计表、不引入第二套链路追踪产品；不改变 INIT-03 登录/租户切换契约。

## 2. 审计记录模型与写入规则

沿用 `ht_business_audit_log` 字段：`id`、`tenant_id`、`merchant_id`、`operator_user_id`、`operator_name`、`action_type`、`target_type`、`target_id`、`before_state`、`after_state`、`change_payload`、`source_ip`、`trace_id`、`created_at`。

- `tenant_id`：租户业务动作写真实租户 ID；平台全局配置/城市动作写保留值 `0`（平台全局范围，不接受业务租户伪造），`merchant_id=NULL`。此约定不改变表结构。
- 操作者：用户发起的写操作写 `operator_user_id` 和稳定的操作者展示名；系统任务/初始化/补偿消费者写 `operator_user_id=NULL`（若现表约束要求非空，则写 `0` 并在 G1 审批前登记校验结果）、`operator_name='SYSTEM'` 或 `'MERCHANT_SERVICE'`。不得伪装为租户管理员。
- `action_type` 使用稳定英文枚举，如 `PLATFORM_CONFIG_UPDATED`、`CITY_CREATED`、`CITY_UPDATED`、`CITY_STATUS_CHANGED`、`TENANT_CREATED`、`TENANT_UPDATED`、`TENANT_STATUS_CHANGED`、`TENANT_INIT_SUCCEEDED`、`TENANT_INIT_FAILED`、`TENANT_INIT_RETRIED`、`MEMBERSHIP_CREATED`、`MEMBERSHIP_ROLE_CHANGED`、`MEMBERSHIP_STATUS_CHANGED`、`MEMBERSHIP_QUIT`、`ROLE_CREATED`、`ROLE_UPDATED`、`ROLE_STATUS_CHANGED`、`MERCHANT_CREATED`、`MERCHANT_UPDATED`、`MERCHANT_STATUS_CHANGED`、`DEFAULT_MERCHANT_CREATED`、`STORE_CREATED`、`STORE_UPDATED`、`STORE_STATUS_CHANGED`、`STORE_CONFIG_SAVED`、`MERCHANT_MEMBER_ADDED/REMOVED`、`STORE_MEMBER_ADDED/REMOVED`、`AUTHZ_VERSION_INCREMENTED`。实际枚举以实现常量表为准，新增动作须在本文件登记。
- `target_type` 使用 `PLATFORM_CONFIG`/`CITY`/`TENANT`/`MEMBERSHIP`/`ROLE`/`MERCHANT`/`STORE`/`STORE_BUSINESS_CONFIG`/`MERCHANT_MEMBER`/`STORE_MEMBER`；`target_id` 写数值主键（关系动作写被作用用户 ID 或关系主键，必须在变更单中明确且固定）。
- `before_state`/`after_state` 写业务状态或摘要字符串（如 `PENDING→PROCESSING`、`ACTIVE→SUSPENDED`），更新动作可写核心不可变摘要（不得写入完整大对象）；`change_payload` 仅保存白名单差异字段 JSON（字段名、脱敏后的值/标识），禁止保存整行记录、请求体、令牌、密码或 SQL。
- **成功审计原子性**：成功审计与本地业务状态变更在同一数据库事务中写入；审计写入失败使业务事务回滚（fail-closed）。Outbox 事件发布仍在业务事务内写 outbox，再在事务提交后投递；成功审计不通过消息队列补写。跨服务事件消费（默认商户创建/回填）在消费事务内写成功审计，重复消费/幂等重放不重复写成功审计。
- **拒绝/冲突审计**：满足以下之一的已认证操作必须追加拒绝审计行：权限/数据范围拒绝（含同租户跨商户/跨门店与跨租户）、状态/版本/幂等冲突、owner/最后管理员/默认商户保护拒绝、租户切换拒绝、事件归属或请求指纹冲突。`action_type` 使用 `<ACTION>_REJECTED`、`ACCESS_DENIED`、`TENANT_SWITCH_DENIED` 或 `INIT_EVENT_CONFLICT`；`before_state=after_state=资源当前状态`（未知为空），`target_id` 为目标资源/关系或 `0`，`change_payload` 仅 `{result:"DENIED",reasonCode,method,path}`（不含请求体/令牌/原始参数）；`tenant_id` 取调用者服务端已认证租户（无租户的 PLATFORM 为 `0`），不得写目标租户数据范围。拒绝审计在业务事务失败后以独立 `REQUIRES_NEW` 事务写入；写入失败只告警，不改变已决定的 4xx/5xx 响应，也不阻塞业务拒绝。消费冲突 `INIT_EVENT_CONFLICT` 在独立事务写入后 ack 告警；若审计本身不可用则按可重试异常处理（见 G1-06）。
- 未认证的登录/令牌解析失败沿用 INIT-03 认证安全日志（含 traceId、原因码，不记录密码/令牌原文），不写业务审计表，避免匿名请求无限膨胀。系统 5xx 异常写应用 ERROR 日志（traceId、错误码），不伪造业务成功或拒绝审计；业务拒绝同时有结构化 WARN 日志，拒绝审计与应用日志通过 traceId 关联。
- 租户/租户成员/角色/商户/门店/经营配置/商户与门店成员关系/平台配置/城市/初始化状态、重试、默认商户创建与回填，全部关键写操作必须产生审计。只读查询默认不写业务审计（敏感导出若后续新增另行定义）。
- 审计记录保留期遵守合同/合规及运营制度，本期不提供自动清理或删除。导出/查询不得改变审计内容。

## 3. 日志分级与内容禁令

- 使用参数化日志（SLF4J 占位符），禁止字符串拼接用户输入。
- `INFO`：受理关键动作、状态变化结果、消费成功/幂等跳过摘要（仅事件 ID、类型、资源 ID、traceId）。
- `WARN`：可预期业务拒绝（状态冲突、版本冲突、重复关系、权限不足、幂等指纹冲突）；记录错误码和资源标识，不记录请求体。
- `ERROR`：未预期异常、Outbox 耗尽/DLQ、审计写入失败回滚、依赖不可用；记录异常类型/脱敏消息、错误码、traceId；堆栈只进服务端日志，不返回客户端。
- **绝对禁止进入日志、审计 payload、错误响应**：密码/密码散列、JWT/refresh token、session id、Authorization/Cookie 原文、客户端密钥、`ht_platform_config` 敏感键值、完整手机号/证件号/银行卡号（未脱敏时一律不打印）、完整请求/响应体、数据库连接串、SQL 参数全量、第三方原始错误响应。
- 允许的标识：内部用户/租户/商户/门店/角色数字 ID、请求 ID、脱敏后的手机号或邮箱、必要的业务编号；日志不打印密钥本身，即使调试关闭也保持同样禁令。

## 4. 脱敏规则

| 数据 | 接口/页面返回 | 审计 `change_payload` | 日志 |
| --- | --- | --- | --- |
| 手机号 | 列表默认脱敏 `138****5678`；有权限详情编辑可按最小必要返回，但仅写入允许字段 | 仅末 4 位或掩码值 | 一律掩码，不打印原始值 |
| 邮箱 | 列表按最小必要可脱敏 | 掩码 | 掩码 |
| 证件号/银行卡号 | 不在本期采集/展示字段中；若历史字段出现，仅末 4 位 | 仅末 4 位 | 禁止 |
| 密码/令牌/会话/密钥 | 永不返回，置空或拒绝 | 永不写入 | 永不写入 |
| 平台配置 | 只返回白名单非敏感键（配置键/类型/说明/值/版本）；敏感键不出现在列表、详情、错误 | 只记配置键/版本/变更字段名，不记值或值摘要 | 只记键/版本 |
| 地址/姓名/联系人 | 业务需要可展示；审计/日志在最小必要时使用或摘要 | 仅必要字段/脱敏值 | 默认不打印，调试也不得打印全量对象 |

- 后端统一脱敏工具必须被日志/审计/序列化复用，禁止各控制器自行拼接掩码导致漏网；前端掩码仅是展示，不替代后端脱敏。
- 若业务错误消息可能包含用户输入（如格式校验），对外返回前统一清洗/长度限制，不得原样回显包含敏感内容的长文本；具体错误消息按 G1-03 错误码映射，不回传底层异常文本。
- 平台配置保存请求仅允许白名单配置键，服务端拒绝 `secret`、`token`、`password`、`key`、`dsn` 等敏感键（`SENSITIVE_CONFIG_FORBIDDEN`）。

## 5. Trace 规范

1. 入口所有 HTTP 请求（网关/服务 Filter）读取 `X-Trace-Id`；仅接受字符集 `[A-Za-z0-9._-]{1,64}`，不合法或缺失时生成 UUID（无连字符）作为 traceId。禁止 CR/LF 与日志控制字符注入。
2. traceId 写入 MDC（字段名 `traceId`），同时可带 `tenantId`、`merchantId`、`userId`（仅标识，不含敏感信息）；每个请求结束清理 MDC，异步线程/线程池显式传递（TaskDecorator 或上下文包装），不得读取到上一请求残留值。
3. 所有响应返回 `X-Trace-Id` 响应头；错误响应也必须带该头，消息体不含堆栈。审计 `trace_id` 与当次请求一致；跨服务 Feign/HTTP 调用自动传播同名头，消息 Outbox 信封可带 `traceId` 用于生产/消费关联但不作为业务幂等键。
4. 定时任务（初始化扫描）每次扫描生成单次 run traceId，逐租户日志可带 `jobTraceId`+资源 ID；消费者以消息头 `traceId`（若无则新生成）贯穿 ack/重试/DLQ 日志，Druid 连接池等基础设施日志不得覆盖 MDC 根因字段。
5. 对外错误只返回标准错误码、安全中文消息和可定位的 traceId（响应头）；运维通过 traceId 查服务端日志。不得在响应中回传下游原始响应、SQL、异常类全限定名之外的内部细节。

## 6. 关键链路与验收

- 创建租户：请求 Filter 生成 trace → 平台服务事务写 tenant/owner membership/outbox/audit → 提交后发布 `TenantCreated` → 商户服务消费（传播 trace、幂等检查、写 merchant/outbox MEMBER_CREATED 时为默认商户事件/audit）→ 平台消费 `DefaultMerchantCreated`（CAS 回填+audit）→ 全链路可用 traceId 串联，租户/商户/审计表与该租户关联。
- 失败链路：SQL/审计失败触发回滚且不发布事件；权限/版本/状态拒绝返回安全错误码+响应头 traceId，日志无载荷；Outbox 耗尽进入 DLQ 日志含 eventId/traceId，不记录 payload 敏感值。
- G1-08 用例 `TC-AUD-01～10` 验证审计字段完整性、追加性、原子回滚、系统操作者、范围/租户隔离与平台全局 `tenant_id=0`；`TC-LOG-01～06` 验证禁止项扫描（日志/审计/错误体不含密码、令牌、密钥、完整手机号/证件号）、trace 生成/传播/清理/响应头及并发隔离。测试断言不得把真实密钥写入输出；使用明显合成测试值并在测试后清理日志。

## 7. 未决与变更控制

- 现有代码若仍输出完整入参/异常堆栈或使用非参数化日志，S5-04 起逐处整改并纳入 Reviewer/CI 检查；实现期如发现新敏感字段须先更新本文件并走 G1-CR，不得先记录后补。
- 本文生效后替代 G1 其他文件中的脱敏/日志表述；若 G1-03/06 与本文件不一致，以批准后的 G1-07 规则为准并修订关联文件。
