# INIT-05 G1-08 TEST 增量与验收映射 V1.2（已批准）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | V1.2（已批准） |
| 编制日期 | 2026-12-31 |
| 基线 | TEST V1.0、INIT-05 任务书 V1.1 §9/§10/§12、G1-01～G1-07、G1-09 |
| 状态 | 已批准（2026-12-31）；G1-D-01 要求 G2 补前端 CI；本文件不新增已实现测试或依赖 |

修订记录：V1.1（2026-12-31）冻结测试分层、合成数据、执行命令、32 个用例组、B5/T5/S5 证据映射与零容忍通过标准；V1.2（2026-12-31）按项目负责人 G1-D-01 决定补入 G2 前端 CI 工作流设计、工具/依赖范围与 TC-CI-03/TC-BLD-02 验收口径。

## 1. 测试策略与分层

| 层级 | 技术与现有设施复用 | 覆盖重点 | 禁止的替代 |
| --- | --- | --- | --- |
| 单元测试 | JUnit 5 + Mockito（现有 Spring Boot 测试设施） | 状态转换、不变量、owner/最后管理员/默认商户保护、幂等指纹、状态机校验、脱敏/Trace 工具、权限码与范围计算 | 不用 mock 替代要验证的事务、Outbox、权限链路 |
| 服务/集成测试 | Spring Boot Test；优先复用现有 H2/MySQL 兼容测试配置；需真实 MySQL 8/Redis 的用例在经批准集成环境执行同一脚本 | 本地事务+审计+Outbox 原子性、CAS 并发、唯一索引、消费者幂等、超时扫描、版本失效 | 不用 mock 替代 DB 约束、MQ/Outbox 或真实授权过滤器 |
| 接口契约与权限对抗 | Spring MVC 测试/真实服务 HTTP；使用合成 JWT/服务身份经过实际认证与租户上下文过滤器 | 路径/方法/字段/错误码、跨租户/跨商户/跨门店/字段越权、旧 Token、内部接口信任边界 | 不绕过认证/授权过滤器；不以 200 代替数据范围断言 |
| 事件与故障注入 | 真实 Outbox 表与消费者调用；测试事务失败钩子、受控消费者异常、停用测试依赖、受控时钟/配置 | 重复/并发/迟到/乱序、发布失败、8 次失败 DLQ、超时扫描、重启恢复 | 不加入生产后门、不长 sleep 等状态、不做无界等待 |
| 前端验证 | 现有构建（npm ci + build:prod）、G2 新增的 `frontend-ci.yml` 构建门禁（§3.1）与经批准测试工具/浏览器；当前基线无 E2E 测试脚本 | 路由/菜单/按钮/字段、校验/加载/空/错误/无权限/确认/轮询、请求与后端断言；远端 CI 运行日志与 dist 产物 | 不新增未批准测试依赖；不用本机构建替代远端 CI；不把人工演示当自动化断言替代 |
| 安全与门禁 | 现有 Maven/CI/依赖扫描工具；无新增依赖则记录现有工具版本与结果 | 零容忍越权、敏感信息、真实密钥/客户数据、依赖漏洞、构建与九 JAR 产物 | 不删减/跳过既有测试制造通过；高风险/严重漏洞不得豁免 |

- 执行顺序：S5-01 基线证据（已 G0）→ S5-04～S5-12 各任务单元/集成/契约测试与持续权限/Trace 验证（S5-10、S5-12 贯穿）→ S5-13 对抗/故障注入/回归汇总 → S5-14 验收/CI/非作者评审/签署。S5-03A 批准并关闭前不得启动 S5-04～S5-12 编码。
- 测试文件建议命名：平台模块 `Platform*Test`/`Tenant*Test`；商户模块 `Merchant*Test`/`Store*Test`/`DefaultOrg*Test`；认证 `TenantSwitch*Test`；每个用例 ID 出现在测试方法显示名、测试报告名或可追溯映射文件（如 `@DisplayName("TC-XT-01 ...")`），保证证据可按 ID 定位。
- 本条目不约束实现细节文件布局；S5 实施须提交“用例 ID—自动化测试/证据路径”对账表，缺失或跳过必须列原因并由项目负责人按 §12 处理，零容忍项不得降级。

## 2. 合成环境与数据

1. 环境兼容任务书锁定栈与已批准 DB 版本（G1 批准前为 V1.3 + 待批 V1.4；批准后测试基线为 V1.4）。测试前备份测试库，测试后仅清理合成批次，不删除证据所依赖的审计/报告；记录数据库、JDK、Maven、Node/npm、Redis/RocketMQ（如适用）实际版本。
2. 固定合成数据批次 `INIT05-G1`：平台管理员 P（PLATFORM，无租户 Membership）；另备平台无权限账号 P0；租户 A（GROUP）与租户 B（SINGLE，默认商户 B1）；A 下商户 A1/A2、门店 A11/A12；B 下默认商户 B1、门店 B11（B11 为测试补建、非自动创建）；账号含租户 A/B 管理员（RTA/RTB）、商户 A1/A2 管理员、门店 A11/B11 管理员、普通员工、同一自然人在 A/B 不同角色、Disabled/QUIT/CLOSED 成员、无角色/伪造参数对抗者；全部姓名/手机号/企业名/编号为明显虚构值（如 `测试租户A`、`13800000001`），不得用真实客户资料/真实密钥。
3. 每个用例使用独立数据种子或事务回滚；跨租户/并发/Outbox 用例在独立批次执行并记录初始/最终 SQL。Redis 授权版本键使用测试前缀/独立 DB，不复用生产键；测试 JWT 使用测试密钥并在结束后作废。
4. 测试报告记录：用例 ID、T5/B5/S5、环境与工具版本、起始提交/构建产物、数据批次、租户/账号/角色/组织关系、操作/输入、断言、服务端响应/DB 查询/事件与 Trace 证据、原始日志/报告路径、执行时间/执行人、失败与复测提交。
5. 证据输出严禁包含真实密钥、Token 原文或未脱敏客户数据；截图/日志中的合成手机号等按 G1-07 脱敏。

## 3. 构建、检查与门禁命令（S5-01 已复核）

```text
git diff --check BASE_SHA HEAD
mvn -B -f backend/pom.xml -DskipTests validate
mvn -B -f backend/pom.xml clean package
mvn -B -f backend/pom.xml test
npm --prefix frontend ci
npm --prefix frontend run build:prod
```

- `BASE_SHA` 必须替换为 S5-01 登记的集成分支/当前 HEAD 的 merge-base 实际提交，不得原样执行占位符。以上命令退出码、完整日志、工作目录、工具版本、起始提交和摘要必须留档。
- 后端现有基线：`mvn test` 通过（G0 证据）；`clean package` 生成九个 `hotel-*.jar`；后续 S5 维护测试用例数不减少、不隐藏失败。前端仅有 `build:prod` 脚本、无测试脚本；`npm --prefix frontend ci` 必须遵守 `package-lock.json`，不擅自引入新依赖。
- `vue-tsc --noEmit` 已知上游/基线类型错误：S5-01 已登记；要求新增/修改代码不增加诊断、不得删除或屏蔽检查制造通过；除非项目负责人批准前端类型/测试门禁，否则 S5-14 如实说明前端以构建/批准验证证据验收，不宣称全量 typecheck 通过。
- CI 基线 `.github/workflows/backend-ci.yml`（Java 17、validate/clean package/test、九 JAR 校验）须运行并留证；`G1-D-01` 已要求 G2 新增独立前端 CI（§3.1）。工作流落地前不得宣称前端有 CI，落地后实际远端运行未通过前亦不得宣称前端 CI 通过。
- 任何故障注入只能通过测试/预发批准测试缝（受控异常钩子、测试配置、停用测试依赖）实施，记录注入与恢复步骤，不绕过真实授权、不污染其他环境、不向生产开放入口。

### 3.1 前端 CI 工作流设计（G1-D-01 批准口径，G2-FE-CI 落地）

本节是项目负责人 2026-12-31 选择“要求在 G2 补前端 CI”后的工作流、工具与依赖范围冻结；由 G2 首项工作落地并验证，不修改既有后端工作流。

| 项 | 批准口径 |
| --- | --- |
| 工作流文件 | 新增 `.github/workflows/frontend-ci.yml`；不修改、不替代、不删除 `.github/workflows/backend-ci.yml` |
| 触发 | 与后端工作流一致：`pull_request`（`main`、`develop`）、`push`（`main`、`develop`、`feature/**`、`fix/**`）、`workflow_dispatch` |
| 权限与并发 | `permissions: contents: read`；`concurrency.group: frontend-ci-${{ github.workflow }}-${{ github.ref }}`，`cancel-in-progress: true` |
| Job/运行器 | 单 job `frontend-ci`；`runs-on: ubuntu-latest`；`timeout-minutes: 20` |
| CI 工具（Actions） | 复用 `actions/checkout@v4`、`actions/upload-artifact@v4`；前端构建使用 `actions/setup-node@v4`（`node-version: '22'`、`cache: npm`、`cache-dependency-path: frontend/package-lock.json`）。这是唯一新增的 CI Action，不引入第三方 GitHub Action |
| 项目依赖与脚本 | 不修改 `frontend/package.json`/`package-lock.json`，不新增 npm 依赖，不新增 lint、typecheck、E2E 或单元测试脚本；CI 使用 Node 22，由 `npm ci` 严格按 `package-lock.json` 安装锁定依赖 |
| 执行命令 | 每一步 `set -euo pipefail` 并将输出 `tee` 到 `build-logs/`：`npm --prefix frontend ci`（日志 `frontend-ci-install.log`）→ `npm --prefix frontend run build:prod`（日志 `frontend-ci-build.log`） |
| 产物与校验 | 校验 `frontend/dist/index.html` 存在且非空；`actions/upload-artifact@v4` 在 `if: always()` 上传 `build-logs/frontend-ci-*.log` 与 `frontend/dist/**`，接口名 `frontend-ci-artifacts`，保留 14 天 |
| 不在范围 | 不执行 `vue-tsc` 门禁、lint、E2E/单元测试、部署/发布、密钥注入；不修改分支保护或仓库 Ruleset |
| 关闭 G0-ISS-04 条件 | 工作流提交并推送后，在真实 GitHub Actions 上至少一次运行成功，归档运行 URL/run id、日志、dist 产物摘要；仅提交 YAML、本地 `npm ci`/`build:prod` 通过均不能关闭 |

落地验收顺序：G2 新增工作流并做 YAML/配置静态核对 → 远端真实运行成功并留证 → 更新 G0-ISS-04 状态为关闭；前端功能页面的 S5-11 回归与 S5-14 验收继续保留本机构建、联调与截图证据。

## 4. 用例组总览与 T5/B5/S5 追踪

| 用例组（编号范围） | 主测点 | 对应 T5 | 对应 B5 | 主要 S5/层级 |
| --- | --- | --- | --- | --- |
| TC-BASE-01～03 | 分支/门禁/基线复现 | T5-01 | B5-001 | S5-03A/14，CI+证据 |
| TC-PLAT-01～08 | 平台配置、城市 | T5-02 | B5-002 | S5-04/11/12，接口+DB+UI |
| TC-TEN-01～10 | 租户生命周期/集团语义 | T5-03/04 | B5-003/004 | S5-05/11/12，接口+DB+UI |
| TC-GRP-01～06 | 集团开通全链路 | T5-04 | B5-004 | S5-05/07/08/09/11，接口+DB+UI |
| TC-MER-01～08 | 商户归属与范围 | T5-09 | B5-005/008 | S5-08/10/13，接口+DB+对抗 |
| TC-STO-01～10 | 门店归属、配置、成员 | T5-10 | B5-005/009 | S5-09/10/13，接口+DB+对抗 |
| TC-SGL-01～08 | 单体默认初始化成功与语义 | T5-05 | B5-006 | S5-05/06/13，集成+DB+事件 |
| TC-IDEM-01～08 | 创建幂等/并发 | T5-06 | B5-006 | S5-05/08/09/06，集成+并发 |
| TC-REC-01～10 | 超时、重试、迟到、恢复 | T5-07 | B5-006/017 | S5-06/13，集成+受控时钟+故障 |
| TC-MEM-01～10 | 多租户成员/角色独立与保护 | T5-08 | B5-007/010 | S5-07/10/13，接口+DB+对抗 |
| TC-SW-01～08 | 切换重验与新上下文 | T5-12 | B5-007/011 | S5-07/10/13，集成+接口 |
| TC-SESS-01～06 | 旧 Token/版本失效/失败关闭 | T5-12 | B5-011/012 | S5-07/10/13，集成+接口 |
| TC-ACL-01～18 | 角色×权限×范围正反矩阵 | T5-11 | B5-010/012/013 | S5-10/13，接口+DB+报告 |
| TC-REG-01～08 | INIT-03/04 回归与测试不削减 | T5-16（并行 T5-11） | B5-018/010 | S5-10/13，回归 |
| TC-XT-01～12 | 跨租户对抗 | T5-09～T5-12 | B5-012 | S5-10/13，接口+DB+拒绝审计 |
| TC-XM-01～12 | 同租户跨商户对抗 | T5-09/11 | B5-013 | S5-08/10/13，接口+DB+拒绝审计 |
| TC-XS-01～12 | 同租户跨门店/字段对抗 | T5-10/11 | B5-013 | S5-09/10/13，接口+DB+拒绝审计 |
| TC-LIFE-01～10 | 停用/关闭边界与保留 | T5-13 | B5-014 | S5-05～10，接口+DB+UI |
| TC-AUD-01～10 | 审计覆盖/字段/原子性/隔离 | T5-14 | B5-015 | S5-12/13，DB+接口+故障 |
| TC-LOG-01～06 | 日志/错误体脱敏与 Trace | T5-14 | B5-015 | S5-12/13，日志扫描+Trace+接口 |
| TC-UI-01～12 | 管理端页面与交互 | T5-15 | B5-016 | S5-11/13，浏览器+构建+证据 |
| TC-EVT-01～10 | Outbox/事件契约/幂等/消费 | T5-05～07/10 | B5-017 | S5-06/08/09/13，集成+MQ |
| TC-FLT-01～12 | 全链路故障注入与恢复 | T5-07 | B5-017 | S5-06/13，故障注入+恢复 |
| TC-BLD-01～03 | 构建、九 JAR、前端构建、diff | T5-16/18 | B5-018/020 | S5-13/14，命令日志 |
| TC-SEC-01～08 | 安全/越权/敏感/注入/依赖 | T5-17 | B5-019 | S5-13/14，扫描+对抗 |
| TC-DEP-01～04 | 依赖/锁文件/版本/无密钥数据 | T5-17 | B5-019 | S5-14，清单+扫描 |
| TC-CI-01～05 | PR/MR、CI、非作者评审、证据 | T5-18 | B5-020 | S5-14，CI+评审记录 |
| TC-ACC-01～03 | B5/D5/签署/G3 验收闭环 | T5-18 | B5-020 | S5-14，证据索引+签署 |

注：所有 T5-11 对应组分别出报告（角色矩阵、跨租户、跨商户、跨门店、回归），不得合并成只有正向用例；TC-SESS 与 TC-SW 的联合覆盖在报告索引中登记，避免重复计数。T5-17 的 `TC-DEP` 与 TC-SEC 共同形成安全报告。

## 5. 逐组用例与断言

### 5.1 基线、平台、租户、集团与商户/门店

#### TC-BASE-01～03（T5-01）

- 01：确认当前分支从 S5-01 登记的集成分支/批准基线切出，开工前 `git status --porcelain` 为空，记录起始/合并 SHA；否则阻断。
- 02：核对 G0 通过记录、G1 文档版本/哈希、S5-03A 批准签署与代码提交；G1 未批准时任何 S5-04～12 代码提交/构建产出均判 FAIL。
- 03：按 §3 重跑基线命令并记录工具版本、退出码、日志、测试数/九 JAR/前端构建/已知 `vue-tsc` 诊断；与 G0 基线对账，不得隐藏失败或删测试。

#### TC-PLAT-01～08（T5-02，B5-002）

- 01：平台管理员 P `GET /platform/configs`、`GET /platform/configs/{key}` 200，仅白名单非敏感项，字段含 configKey/configValue/valueType/description/version/updateTime。
- 02：P 以正确 version 调用 `PUT /platform/configs/{key}` 成功，version+1，DB 持久化，审计 `PLATFORM_CONFIG_UPDATED` 与 traceId；旧 version 再次更新 409 `VERSION_CONFLICT`。
- 03：敏感键（如 `booking.secretKey`）列表/详情不返回、PUT 被 `SENSITIVE_CONFIG_FORBIDDEN` 拒绝；非白名单/非法值/类型错误 400，DB 不变。
- 04：P `GET /platform/cities` 分页/筛选/排序正常（pageSize>100 被限制或 400），返回约定字段；非平台账号（租户管理员/成员/匿名）调用平台接口 401/403，拒绝审计/日志符合 G1-07。
- 05：P `POST /platform/cities` 成功（ACTIVE，version=0）并审计；重复 cityCode 409 `DUPLICATE_CITY_CODE`；非法编码/空名 400；伪造 status/version 不生效。
- 06：`PUT /platform/cities/{id}` 改名/省份/排序成功 version+1；cityCode 修改被 `CITY_CODE_IMMUTABLE` 拒绝；旧 version 409 且审计成功/拒绝正确。
- 07：`POST /platform/cities/{id}/status` ACTIVE→DISABLED→ACTIVE 按 CAS 成功并递增 version/审计；非法状态 400/409；停用后新建/修改门店引用返回 `CITY_NOT_AVAILABLE`，既有门店仍可读。
- 08：平台权限码逐项：有 `platform:config:read` 无 update 的账号仅可读，写 403；城市各动作按 G1-02 权限码拒绝/允许，零越权；不存在未批准表/接口（检查迁移脚本/路由清单）。

#### TC-TEN-01～10（T5-03/04，B5-003/004）

- 01：P 创建 GROUP：201，`tenantStatus=PENDING`、`initStatus=NOT_APPLICABLE`、`defaultMerchantId=NULL`；ownerUserId 生成 `isOwner=1` 成员与 `TENANT_ADMIN` 角色；无 `TenantCreated` Outbox、无默认商户。
- 02：P 创建 SINGLE：201，`PENDING+PROCESSING`、`initAttemptCount=0`、`initLastAttemptTime` 非空、`defaultMerchantId=NULL`、`TenantCreated` Outbox 同事务存在；响应/事件归属正确。
- 03：`GET /platform/tenants` 按 keyword/tenantType/tenantStatus/initStatus/分页过滤正确；P `GET /platform/tenants/{id}` 和 `/init` 字段完整；未知 id 404；租户上下文调用平台接口 403/401。
- 04：`PUT /platform/tenants/{id}` 修改 tenantName/contactName/contactPhone/expireTime 成功、version+1、审计；改 tenantType 返回 409 `TENANT_TYPE_IMMUTABLE`；tenantNo/owner/status 即使出现在 body 也不得生效（被忽略或 400，绝不改值）；CLOSED 任意修改返回 409 `TENANT_CLOSED`。
- 05：GROUP PENDING→ACTIVE（显式启用）成功；SINGLE PENDING+PROCESSING 手工置 ACTIVE/CLOSED 被 `TENANT_INIT_IN_PROGRESS` 拒绝；CLOSED 后任何状态动作、修改被拒绝（`TENANT_CLOSED`/`INVALID_STATE_TRANSITION`）。
- 06：ACTIVE↔SUSPENDED 合法；PENDING/CLOSED 非法转换 409；错误状态名（含 `DISABLED`）按 G1-05 词表拒绝/映射，不产生非法 DB 值。
- 07：租户关闭（ACTIVE/SUSPENDED→CLOSED）成功，CLOSED 不可恢复；级联关闭下属未关闭商户及其门店（记录此前已关闭对象不重复变更）；数据/关联/默认商户记录保留且可历史只读，无物理删除接口/行。
- 08：并发/旧版本更新同一租户，仅一个 CAS 成功，其余 409 `VERSION_CONFLICT`，DB/审计一致；`GET /init` 轮询载荷在 SUCCESS 时 defaultMerchantId 必填。
- 09：group/租户状态与业务名称映射正确（PENDING/ACTIVE/SUSPENDED/CLOSED；NOT_APPLICABLE/PROCESSING/SUCCESS/FAILED），前端/接口一致；未批准状态不出现。
- 10：以上成功、拒绝、非法转换均按 G1-07 留痕（成功动作审计、已认证拒绝审计）；跨租户尝试不泄露目标存在性并计入 TC-XT。

#### TC-GRP-01～06（T5-04，B5-004）

- 01：平台创建 GROUP 并建立 owner 管理员成员关系（创建租户接口的 ownerUserId）后，租户管理员能登录并切换到该租户（仅在 GROUP 启用 ACTIVE 后）。
- 02：GROUP 创建/启用全流程不产生默认商户、不写 `TenantCreated`，`initStatus` 始终 `NOT_APPLICABLE`；若消费者收到 GROUP 的误投事件则拒绝且不改数据。
- 03：租户 A 管理员创建商户 A1/A2（PENDING→ACTIVE）并各建门店 A11/A12（商户 ACTIVE 后），归属分别正确、无默认商户被误创建。
- 04：平台管理员 P 不能以租户身份读写 A 的成员/商户/门店（401/403），租户管理员不能调用平台接口；商户/门店管理员按 G1-02 仅见授权范围。
- 05：A 下所有创建/更新/启停/成员/角色动作产生对应审计与 traceId，审计字段符合 G1-07，租户 B 不可读 A 的审计。
- 06：以 B 管理员身份尝试用 A 的 tenantId/merchantId/storeId/membershipId 读取或修改全部返回拒绝/404，不泄漏数据，成功越权数为 0。

#### TC-MER-01～08（T5-09，B5-005/008）

- 01：租户 A 管理员（需 `merchant:create`）创建 A1：201，tenantId 取服务端上下文、状态 PENDING、isDefault=false、默认 settlementMode=PLATFORM/commissionRate=0；请求体/头伪造 tenantId 不生效或被拒绝。
- 02：创建请求 `requestKey` 缺失/非法 400；同 key 同 payload 重放不重复建（由 TC-IDEM 验证）；同租户允许重名，两个相同 merchantName 可建且各自 merchantNo/id 唯一，仅 merchantNo 唯一并按 id 定位；不能通过请求字段设置 isDefault=true。
- 03：租户 A 管理员列表仅见 A1/A2；商户 A1 管理员仅见 A1；B 管理员不见 A；筛选/分页/关键字在范围内生效，不因 pageSize/排序越界。
- 04：A 管理员/商户 A1 管理员读取 A1 成功；商户 A1 管理员读取 A2 按矩阵返回 404/403 且无数据；跨租户 B 访问 A1 返回 404/403。
- 05：修改允许字段（名称/联系人/电话/城市/地址/备注）成功、version+1、审计；修改 merchantNo/isDefault/status/settlementMode/commissionRate 被拒绝/忽略并返回 `FIELD_IMMUTABLE`；城市必须启用。
- 06：商户 PENDING→ACTIVE→SUSPENDED→ACTIVE→CLOSED 合法；CLOSED 不可恢复；非法转换 400/409；普通商户启停按权限码执行。
- 07：默认商户 `isDefault=true` 通过普通 `/status` 停用/关闭返回 `DEFAULT_MERCHANT_PROTECTED`，通过兼容 `disable`/`enable` 同样拒绝或只履行不破坏保护；没有接口撤销 isDefault 或删除商户；租户级联关闭默认商户后历史可读。
- 08：商户成员入口：`GET/POST/DELETE /api/admin/v1/merchants/{id}/members` 按 G1-02/03 权限与范围工作；添加需本租户 ACTIVE 成员且具 ASSIGNED_MERCHANT/ALL_MERCHANT 角色，否则 `MEMBER_NOT_ACTIVE`/`MEMBER_SCOPE_ROLE_MISMATCH`；关系写入/恢复/删除、幂等、递增租户授权版本，不删除账号/商户。

#### TC-STO-01～10（T5-10，B5-005/009）

- 01：在 ACTIVE 商户 A1 下创建门店 A11（随后启用为 ACTIVE）：201、初始 PENDING、默认 storeType=STANDARD，merchantId/tenantId 归属正确，城市启用；有 `store:create` 且范围内成功。
- 02：在 PENDING/SUSPENDED/CLOSED 商户下创建返回 `MERCHANT_NOT_ACTIVE`；在无权限商户（A2/B1）下创建被拒；伪造 merchantId 不改变归属，不产生无主/双归属门店。
- 03：列表 A 管理员见 A1/A2 下门店，商户 A1 管理员仅见 A1 门店，门店 A11 管理员/员工仅见 A11；merchantId 筛选不越界；分页正确。
- 04：A1 管理员/租户管理员读取 A11 成功；A11 管理员读取 A12/B11 拒绝；跨租户路径 ID 不泄漏存在性；`GET /api/admin/v1/merchants/{id}/stores` 仅返回该商户且范围内门店。
- 05：更新门店允许字段成功、version+1、审计；storeType 仅 STANDARD/FLAGSHIP/BUDGET，未知值 400 `VALIDATION_FAILED`；修改 storeNo/merchantId/status 被拒绝/不生效；城市停用后引用被拒，既有门店可读；地址/经纬度边界校验。
- 06：门店 PENDING→ACTIVE→SUSPENDED→ACTIVE→CLOSED 合法；商户关闭级联关闭下属门店；CLOSED 不可重开；门店管理员模板无 `store:status`，调用被 403。
- 07：经营配置 GET：不存在时返回 404 `RESOURCE_NOT_FOUND`（不返回未持久化初始对象）；存在时返回实际值/version；权限 `store:config:read` 校验。
- 08：`PUT /business-config`：首次创建不传 version 成功且 version=0；再次提交必须带当前 version，成功后 version+1、旧 version 409；存在时缺 version 返回 400 `VALIDATION_FAILED`；标准时间/确认模式/超时 1–1440/超售等字段校验生效；不返回/接受未批准字段。
- 09：配置校验：`oversellEnabled=false` 时 `oversellLimit>0` 被拒；启用时 0–9999 合法、>9999 拒绝；门店非 ACTIVE 返回 `STORE_NOT_ACTIVE`；无权限 403；合法配置 DB 持久化。
- 10：门店成员 `GET/POST/DELETE /api/merchant/v1/stores/{id}/members` 按 G1-02/03：仅本租户 ACTIVE 且具 ASSIGNED_STORE/ALL_MERCHANT 角色可加；permissionType NORMAL/MANAGER，重复 POST 幂等覆盖；删除仅关系行、幂等 204、递增租户授权版本；不能访问其它门店/租户成员。

### 5.2 单体初始化、幂等、重试与事件/故障

#### TC-SGL-01～08（T5-05，B5-006）

- 01：P 以 SINGLE 创建（ownerUserId 有效）：201 返回 `PENDING/PROCESSING`、`initStatus=PROCESSING`、`TenantCreated` Outbox 同事务；返回体不含默认商户 ID。
- 02：商户消费者处理 `TenantCreated` 后恰好生成一个默认商户 `B1`：tenantId 正确、`isDefault=1`、`merchantStatus=ACTIVE`、固定 `merchantNo`、`requestKey=default:{tenantId}`、结算 PLATFORM/佣金 0，并写确定性 `DefaultMerchantCreated` Outbox 同事务。
- 03：平台消费者处理 `DefaultMerchantCreated` 后租户 CAS 为 `ACTIVE+SUCCESS`、`default_merchant_id=B1`、清空错误，version+1，审计与 trace 正确。
- 04：全流程未创建任何默认门店（`ht_store` 无该租户自动记录）；也不自动创建额外商户/管理员成员关系/角色权限；owner 成员与 TENANT_ADMIN 权限模板存在且仅一套。
- 05：默认商户名称/编码规则符合 G1-06；无 PII 进入事件 payload；事件信封字段/版本/归属（tenantId/merchantId/aggregate/eventId）正确。
- 06：租户在初始化期间处于非 ACTIVE 时无法切换到该租户/使用业务；成功后租户管理员可登录切换并在范围内看到默认商户；`defaultMerchantId` 与 `/init` 返回值一致。
- 07：GROUP 租户创建完全不触发 `TenantCreated`/默认商户消费者语义；SINGLE 类型仅在 SINGLE 路径产生默认商户。
- 08：并发/重复/重复消息场景按 TC-IDEM/TC-EVT 断言：无第二个默认租户/商户、无第二个管理员关系、`SUCCESS` 不回退；数据库唯一约束和查询结果正面证明。

#### TC-IDEM-01～08（T5-06，B5-006）

- 01：同租户创建请求同 `requestKey` 同指纹重放返回同一 `tenantId`/资源，不新增行；首次 201，重放 200，并带原资源版本。
- 02：同 `requestKey` 不同 payload 返回 409 `IDEMPOTENCY_CONFLICT`，无新行/无覆盖；字段顺序/空值/未提供字段不改变指纹；字符串前后空白/大小写差异视为不同 payload 返回 409；`requestKey`/服务端字段不纳入指纹（按 G1-09 规范化）。
- 03：并发 N 个相同租户创建请求：仅一个租户行/Outbox/审计成功，其余返回已有资源或幂等冲突；无第二个 owner/角色/默认商户事件。
- 04：同租户商户创建同 key 同 payload 重放返回同一商户，不新增行/不重复审计；不同 payload 409；不同租户可独立使用相同 key。
- 05：同商户门店创建同 key 同 payload 重放返回同一门店；不同 payload 409；不同商户可独立使用相同 key；非法 key 长度/字符 400。
- 06：幂等重放不重复写成功审计/Outbox；首次校验失败/事务回滚不留业务行、审计、Outbox 或幂等占位，同 key 修正 payload 重试可成功；已提交后再同 key 改 payload 返回 409 `IDEMPOTENCY_CONFLICT`。
- 07：并发重复商户/门店创建由 DB 唯一约束兜底，只有一个成功，其余业务错误码正确；查询 DB 验证恰好一行。
- 08：同 key 并发创建时请求指纹哈希稳定（字段排序/规范化/空值处理一致），无指纹漂移导致错误 409 或重复资源。

#### TC-REC-01～10（T5-07，B5-006/017）

- 01：SINGLE 创建后超过 120s 无成功事件：超时扫描 CAS 置 `PENDING+FAILED`、`initErrorCode=INIT_TIMEOUT`、错误消息安全固定、version+1、`initAttemptCount` 不递增；写审计，不发新事件。
- 02：扫描并发/重复运行时仅一次 CAS 成功，仅一次超时审计；未到期/非 SINGLE/非 PROCESSING 记录不更新。
- 03：P 对 `PENDING+FAILED` 调 `/init/retry`：202（或契约）→`PROCESSING`、`initAttemptCount+1`、`initLastAttemptTime=now`、清空错误、version+1，同事务写 `TenantDefaultMerchantRetryRequested` 与审计。
- 04：对 `PROCESSING` 重试：202 幂等，不发第二条重试事件、不递增 `initAttemptCount`/version；对 SUCCESS/CLOSED/NOT_APPLICABLE/非 SINGLE 返回 `INIT_NOT_RETRYABLE` 409；无权限 403。
- 05：FAILED 状态收到迟到/有效 `DefaultMerchantCreated`（key/hash 一致）可 CAS→ACTIVE+SUCCESS，不要求先重试；错误 hash、已 CLOSED、已占用 defaultMerchantId 的迟到事件不覆盖，记 `INIT_EVENT_CONFLICT` 审计/告警并 ack。
- 06：重试事件送达后商户服务命中已有默认商户/恢复 FAILED Outbox：不创建第二商户，只恢复/重写确定性成功事件；随后平台成功回填，最终 ACTIVE+SUCCESS+唯一 defaultMerchantId。
- 07：人工重试多次失败：每次均受 `initAttemptCount` 有界记录（不无限授权/不产生第二商户），每次失败可查；最终成功路径与人工排查入口按 G1-06（无生产后门）。
- 08：重试事件重复/乱序/并发：商户幂等 ack，只存在一条默认商户与一条有效成功事件；平台重复成功消费幂等；`SUCCESS` 不回退为 PROCESSING/FAILED。
- 09：租户 PENDING+FAILED 被平台关闭后：不再允许重试/激活；若迟到成功事件到达按冲突不改变 CLOSED；级联只对存在商户执行，审计/告警可查。
- 10：服务/中继重启恢复：未发送 Outbox 恢复发布；PROCESSING 在超时后扫描/重试；失败事件补发；最终无重复商户/无错误归属/无 SUCCESS 却无默认商户，所有结果带 traceId 与证据。

#### TC-EVT-01～10（T5-05～07/10，B5-017）

- 01：本地事务原子性：创建 SINGLE 租户成功则租户/owner/角色/`TenantCreated`/成功审计同提交；任一写入失败全部回滚（DB 无部分行、无事件、无审计），客户端同 `requestKey` 可重试。
- 02：Outbox 发布至少一次：提交后投递；发送前/中故障不丢失，恢复后发布；成功消费 ack 后不无限重发；重试次数/退避按 G1-06 配置。
- 03：重复 `TenantCreated`/重试事件：商户按 `default:{tenantId}` 唯一键幂等，仅一个默认商户、一条确定性成功事件；重复消费不重复审计成功。
- 04：商户消费失败（可重试异常）触发重试/租户状态保持 PROCESSING；8 次投递后按 G1-06 进 DLQ/告警，超时扫描可置 FAILED，人工重试恢复。
- 05：`DefaultMerchantCreated` 确定性 eventId 幂等：生产重复/回放不产生第二成功事件；平台重复消费幂等 ack、审计不重复、成功状态不回退。
- 06：事件字段/归属校验：行 tenantId 与 data 不一致、tenantType 非 SINGLE、key/hash 不匹配、isDefault false、merchantStatus 非 ACTIVE 等拒绝且不修改数据，记冲突审计/告警。
- 07：乱序/迟到：成功事件先到/迟到仍按状态机（FAILED 可激活，CLOSED 不可）；旧重试事件不使 SUCCESS 回退，不创建重复；消费后不残留 ThreadLocal 上下文。
- 08：Outbox 失败策略：达到 maxRetries 后 FAILED 可由既有 replay 接口恢复，replay 审计/日志留痕且不绕过授权；运维恢复同一流程幂等。
- 09：审计失败回滚/消费补写：成功审计与业务同事务；消费成功但审计写失败按 G1-07 回滚/重试，不出现业务成功审计缺失；幂等成功分支可补写缺失成功审计而不重复。
- 10：Trace/信封：事件 sourceService/aggregate/eventVersion/payload data 正确；消费日志与审计能通过 traceId 关联生产请求，DLQ 日志含 eventId/traceId 不含敏感载荷；topic 仅 `hotel-events`。

#### TC-FLT-01～12（T5-07，B5-017）

- 01：租户创建本地事务失败（如审计/租户/角色插入失败）：全部回滚、无 Outbox、无部分数据；错误返回统一码/traceId，不泄漏 SQL。
- 02：Outbox 发布前服务宕机/中继停用：租户仍 PENDING+PROCESSING；恢复发布器后事件发送；超时则按失败/重试/迟到路径恢复。
- 03：商户服务不可用/消费抛可重试异常：MQ 重试、租户最终超时→FAILED；恢复服务后可重试成功，不重复商户。
- 04：商户已建但成功事件 Outbox 写入/发布失败：租户保持 PROCESSING/最终 FAILED；恢复/重试后命中已有商户，只补发/恢复成功事件，最终成功。
- 05：商户服务宕机/重启后：唯一索引与幂等检查阻止重复默认商户；成功事件可被发布器/重试恢复。
- 06：平台消费 `DefaultMerchantCreated` 失败（DB/审计/宕机）：事件可重投，租户状态不变或最终超时；恢复后成功回填，不重复写。
- 07：`DefaultMerchantCreated` 生产重复、乱序、迟到：平台 CAS 串行，一次成功；冲突事件不覆盖；FAILED 迟到成功可激活，CLOSED 不激活。
- 08：平台消费异常/重启/消息重投：SUCCESS 幂等 ack、审计补写、无重复版本异常；Outbox/消费者审计一致。
- 09：超时扫描与成功事件并发：CAS 仅一胜者；若扫描先置 FAILED，成功事件仍可激活；若成功先置 SUCCESS，扫描不改成 FAILED。
- 10：审计/日志组件故障：成功业务事务内审计失败则回滚未提交事务（无业务成功/无事件），不破坏已提交历史数据；提交后日志/监控故障不影响已提交数据且不导致越权放行（按 G1-07/06）。
- 11：授权版本键/Redis 不可用：认证/授权失败关闭（拒绝，不放行旧范围），不产生越权；恢复后状态与版本一致，不缓存旧权限。
- 12：故障注入后全链路回归：无重复默认租户/商户/管理员关系，无 SUCCESS 无默认商户、无错误归属；注入/恢复步骤与原始日志/DB/事件证据完整。

### 5.3 成员、切换、授权、拒绝审计

#### TC-MEM-01～10（T5-08，B5-007/010）

- 01：租户 A 管理员为有效启用账号创建成员：201，ACTIVE、非 owner、归属当前租户，角色来自本租户启用角色且非空；角色/成员相关 version 与审计正确。
- 02：同租户重复成员关系返回 `DUPLICATE_MEMBERSHIP`；同账号加入 B 租户成功且 A/B 成员/角色独立；账号不复制（同一 sysUserId）。
- 03：A 管理员可列/看 A 成员；角色权限矩阵按 G1-02；B 管理员不可见 A；同人 A 失效不影响 B 登录/成员/角色。
- 04：`PUT /tenant/memberships/{id}/roles`：全量替换非空角色、version+1、成员授权版本递增；`roleIds` 去重（集合语义），去重后为空 400 `VALIDATION_FAILED`；不存在/跨租户角色 404 `RESOURCE_NOT_FOUND`；停用角色 409 `ROLE_DISABLED`；移除 owner 的 TENANT_ADMIN 返回 409 `OWNER_PROTECTED`，最后管理员返回 409 `LAST_TENANT_ADMIN`；审计完整。
- 05：owner 不可被禁用/关闭/退出/移出角色；尝试返回 `OWNER_PROTECTED`/`MEMBERSHIP_OWNER_REQUIRED`，DB 不变，拒绝审计。
- 06：最后一名 ACTIVE 且拥有启用 TENANT_ADMIN 的成员：禁用/关闭/撤角色被 `LAST_TENANT_ADMIN` 拒绝；不是最后一名且非 owner 可禁用但保持至少一名管理员；并发禁用两名管理员只允许保留一名（约束/锁验证）。
- 07：成员状态机 ACTIVE↔DISABLED、ACTIVE/DISABLED→QUIT（仅本人非 owner）、ACTIVE/DISABLED→CLOSED（管理员非 owner）；QUIT/CLOSED 终态不能恢复；QUIT/CLOSED 成员不能重新加入原租户（唯一键）；版本/审计。
- 08：成员禁用/关闭/角色变化后旧 Token/会话被版本拒绝，A 失效不影响 B；B 的角色/范围/成员状态独立验证。
- 09：成员创建/更新不接受 tenantId 覆盖、不能授予 PLATFORM 权限/tenant:* 治理权限码、不能自我提权或授予他人超出自身可授予集合；越权尝试拒绝并审计。
- 10：成员分页/筛选/count/版本并发正确；`member:read` 仅本人摘要与管理员范围内的可见性符合 G1-02；无权限读取返回拒绝，无泄漏。

#### TC-SW-01～08（T5-12，B5-007/011）

- 01：用户同时在 A/B 有效成员时调用 `POST /auth/tenant/switch` 到有效目标：服务端重新校验目标成员/角色/租户状态/版本，签发只含必要标识不全量权限的上下文/token，响应与新上下文来自服务端。
- 02：目标租户为 PENDING（含 SINGLE 未 SUCCESS）、SUSPENDED、CLOSED 或成员非 ACTIVE 时切换拒绝；GROUP 仅 ACTIVE 允许；失败不返回目标租户敏感信息。
- 03：无目标 membership、角色停用/无启用角色、成员范围为空（若角色需范围且未建立）时切换失败关闭；不签发半有效上下文。
- 04：A 角色/成员/范围版本变化后旧 token 请求 A 首次后续请求即被拒绝并返回 401 `AUTHZ_VERSION_EXPIRED`，B 仍有效；切换 A→B 成功仅因 B 有效、重新签发新上下文。
- 05：Token 载荷不含完整权限/敏感信息；不能通过客户端传入 tenantId 设定上下文；服务端 tenantId/membershipId 绑定可靠。
- 06：切换目标的有效性再次校验成员状态、租户状态、角色状态与版本；切换目标已被撤销/禁用/关闭时拒绝；不能以前端旧列表绕过。
- 07：旧 token、旧上下文、伪造/重放切换参数在受保护接口全部被拒；成功越权=0，拒绝/切换按 G1-07 留痕（成功/拒绝审计或认证日志）。
- 08：前端只使用服务端菜单/权限/范围；隐藏按钮不传权限，直接调接口仍被后端拒绝；刷新/切换后页面权限与服务端一致（TC-UI 联动）。

#### TC-SESS-01～06（T5-12，B5-011）

- 01：角色授予/撤销/权限或角色状态变化后，该角色下 ACTIVE 成员的成员授权版本递增；旧 token 首次后续请求即被拒并返回 401 `AUTHZ_VERSION_EXPIRED`；未持有该角色的成员版本不变。
- 02：成员禁用/关闭/退出及 owner 保护失败场景：成功禁用后旧 token 拒绝；被拒绝的禁用不改版本/状态；A 变更不影响 B。
- 03：商户/门店范围添加或移除（含删除关系）后租户授权版本递增；同租户旧 token 被拒并重新登录/切换；DB 关系与下一请求范围一致，无旧范围缓存。
- 04：平台暂停/关闭租户后，该租户用户会话/切换被拒；恢复 ACTIVE 后新登录/切换成功；版本/状态组合正确，CLOSED 不恢复。
- 05：版本号缺失/过期/伪造、旧 token 多次重放：全部失败关闭，不请求下游业务；错误响应统一且不暴露内部。
- 06：Redis/版本服务瞬时不可用：认证/授权不放行旧权限（失败关闭），恢复后一致；不缓存错误版本导致永久拒绝或越权（可重试/重新登录行为记录）。

#### TC-ACL-01～18（T5-11，B5-010/012/013）

参数化矩阵按角色×操作×组织层级×状态执行，所有 18 项均须同时有正向与反向断言；报告给出 total/denied/successful-escalation 计数。

- 01：平台管理员：配置/城市/租户全部权限码对应接口正向成功；无对应权限码的平台子角色拒绝。
- 02：平台管理员无任何租户 Membership：`/tenant/**`、`/api/admin/v1/**`、`/api/merchant/v1/**` 全部拒绝；不能读取租户业务数据/审计。
- 03：租户管理员（TENANT_ADMIN）：本租户所有商户/门店查询、创建、更新、启停、成员/角色范围内操作符合模板；不含平台权限；不越到 B。
- 04：租户管理员对同租户商户 A1/A2 均可管理（ALL_MERCHANT）；仍受状态机（PENDING/CLOSED 等）与字段不可变约束，不是无限制写。
- 05：商户管理员（MERCHANT_ADMIN）在已授权 A1：`merchant:read/update`、`merchant:member:read/manage`、`store:read/create/update/status`、`store:config:read/update`、`store:member:read/manage` 及 A1 门店正向；无 `merchant:create/status`、无 `tenant:*` 治理；不管理 A2/B。
- 06：商户管理员在未授权商户 A2/B1：所有商户/门店/配置/成员路径拒绝；伪造 path/query/header/body 标识不扩大范围。
- 07：商户员工（MERCHANT_STAFF）仅只读范围内商户资料与门店/配置/成员只读；任何写/状态/经营配置保存/成员管理拒绝；范围内读正常。
- 08：门店管理员（STORE_ADMIN）在授权 A11：读/改门店、读/改 A11 配置、管理 A11 成员符合模板；不能读/写 A12/B11；不能启停/关闭门店（无 `store:status`）；不能跨商户建店。
- 09：门店员工（STORE_STAFF）仅读 A11 及允许的关联商户摘要、门店配置只读、成员只读；任何写/状态/成员管理拒绝；A12/B11 全部拒绝。
- 10：同人跨租户 A/B 不同角色：请求按服务端当前上下文的 membership/角色判定；A 的商户管理员不能因 B 的租户管理员角色在 A 提权；两租户并发请求互不串上下文。
- 11：多角色叠加（自定义角色+系统角色，或跨范围）：权限并集但数据范围仍交并受限于有效关系；超出租户/商户/门店范围的操作全部拒绝，无“角色叠加扩大越界”。
- 12：自定义角色（ASSIGNED_MERCHANT 或 ASSIGNED_STORE）只能获本租户可授予权限码；不能含 `tenant:*`/PLATFORM；边界范围内正向，越权/缺权限拒绝；权限码变更即时影响。
- 13：无角色、无受保护权限、角色停用、成员禁用/QUIT/CLOSED、租户非 ACTIVE、默认拒绝路径全部无法访问；错误不泄露资源存在性/其他租户数据。
- 14：字段级越权：请求体/响应字段（isDefault、status、settlementMode、commissionRate、tenantId、merchantId、storeId、roleCode 等）不能通过写接口篡改；不可变字段被拒；响应不返回未授权字段/敏感脱敏正确。
- 15：列表/筛选/分页/排序/按 ID 查询/关联子列表（商户下属门店、成员、配置）全部按范围过滤；不存在通过分页越界、负 page/超大 pageSize、空筛选返回他组织数据。
- 16：默认商户保护与 owner/最后管理员保护按角色操作：即使具备管理权限码，保护规则先于/并与权限共同拒绝；合法平台/租户动作不受误伤。
- 17：拒绝与越权审计：已认证拒绝均按 G1-07 生成 `ACCESS_DENIED`/`*_REJECTED` 审计（调用者租户/平台范围），记录原因码/traceId 无敏感数据；跨租户目标数据未被读/写；攻击者不读受害租户审计。
- 18：零越权汇总：逐角色逐操作逐状态矩阵中越权成功数=0；合法范围正向用例全通过；测试报告可追溯到 `TC-ACL-01～17`、XT/XM/XS 与权限码清单。

#### TC-REG-01～08（T5-16/11，B5-018）

- 01：INIT-03 登录/认证、账号状态、登录失败与审计日志不回归；现有安全测试全部通过。
- 02：INIT-03 租户切换基线（有效/无效/旧 token）与 `/auth/tenant/switch` 不回归，新增语义（SINGLE 初始化、版本检查）有覆盖。
- 03：TenantContext/内部信任传播/服务身份校验/`TenantJdbcTemplate` 租户隔离测试全部通过；新增服务遵循同一机制，SQL 扫描无裸 tenant SQL 绕过。
- 04：INIT-03 多租户隔离与审计基线测试通过；跨租户 404/403 与拒绝审计符合 G1-07。
- 05：INIT-04 公共响应/异常处理/Outbox/健康检查基线测试通过；错误码映射不破坏现有客户端解析。
- 06：九服务模块/端口/健康检查/启动基线不被 INIT-05 破坏；现有测试总数不减少（G0 为 48 套件 235 用例，其中 7 个 Redis 集成跳过）、不新增失败。
- 07：前端现有构建、路由、登录/切换页面、菜单基线不回归，不新增基线 `vue-tsc` 诊断；包锁文件不意外改变。
- 08：G0 已知诊断/跳过说明在新报告中原样对账（7 跳过不被改成通过），新增差异有审批/修复证据；INIT-03/04 回归报告可复核。

#### TC-XT-01～12（T5-09～12，B5-012）

均使用租户 A 的有效账号与 B 的资源/标识，验证成功越权=0；重点路径探测/路径 ID/筛选/请求体/头伪造并用 DB 断言无修改；返回 404/403 不泄漏目标存在性，拒绝审计归调用者范围。

- 01：平台接口（`/platform/configs`、`/platform/cities`、`/platform/tenants`）被租户 A/B 账号访问全部拒绝；平台管理员以伪造租户业务上下文访问不走通。
- 02：B 租户管理员调用 A 的租户详情/修改/状态、`/platform/tenants/{B}` 企图越权查询/修改 A → 拒绝/404；平台管理员不能借 `/tenant/**` 读租户业务数据。
- 03：租户 A 在创建成员/角色/商户/门店时伪造 `tenantId=B`、路径/查询串或头部租户 → 归属仍为 A 或被拒；不能写入 B；B 数据不变。
- 04：A 调用 B 的成员详情/角色分配/状态/退出（含路径 ID membershipId）全部拒绝；A 管理员只影响 A 成员；B 成员/角色不变。
- 05：A 调用 B 的角色列表/详情/更新/启停（roleId）以及自定义角色引用 B 的 roleId → 404/403，不读取/不修改；角色仅本租户可授予。
- 06：A 调用 B 的商户列表/详情/更新/状态、`enable/disable`（merchantId）全部拒绝；不返回 B 商户数据；列表查询/分页不混入 B。
- 07：A 对 B 商户添加/删除成员，或对 B 的成员关系通过 A 商户接口操作 → 拒绝；DB 范围关系不变；仅允许本租户/范围内。
- 08：A 调用 B 门店列表/详情/更新/状态/商户下属门店（storeId/merchantId）全部拒绝；不能将门店建到 B 商户；不误改其归属。
- 09：A 读取/保存 B 门店经营配置（含 GET/PUT）拒绝；不能借 A 门店路径写 B storeId；校验 B 配置版本/行不变。
- 10：A 对 B 门店成员列表/添加/删除（含 permissionType）全部拒绝；不修改 B 门店人员关系；合法 A 范围路径仍工作。
- 11：内部接口 `/internal/membership/**`、`/internal/merchant-scope/**`、`/internal/cities/**`、`/internal/outbox/**` 仅 SERVICE 身份，租户/平台 JWT 不能调用、外部伪造头/服务身份不能被信任；跨租户参数不匹配拒绝；合法服务调用成功。
- 12：认证/切换跨租户：A 用户尝试切换到无 B Membership 的 B、伪造 tenantId/membershipId 或目标非 ACTIVE 全部拒绝；只接受服务端上下文；A 原有上下文不被错误切换为目标；拒绝留痕且 A/B 数据隔离。

#### TC-XM-01～12（T5-09/11，B5-013）

同一租户 A 内 A1/A2 及其门店，使用已认证及伪造参数访问；成功越权=0、合法范围操作通过、拒绝有审计。

- 01：商户 A1 管理员（MERCHANT_ADMIN，仅授权 A1）列出商户只返回 A1，不含 A2/B；租户 A 管理员（ALL_MERCHANT）可看 A1/A2（正向）。
- 02：A1 管理员读取 A2 详情（merchantId=A2）→404/403，无数据；读取 A1 成功；不泄露 A2 名称/编号等。
- 03：A1 管理员更新 A2 资料 →拒绝（无 `merchant:update` 范围或范围外）；具有自定义 `merchant:update` 且 ASSIGNED_MERCHANT 仅授 A1 的成员改 A2 也拒绝；A1 内合法更新成功。
- 04：A1 管理员（模板不含 `merchant:status`）启停 A1/A2 均拒绝；自定义角色含 `merchant:status` 但仅授 A1：A1 合法状态动作成功，A2 拒绝且 DB 不变。
- 05：A1 管理员列出 A2 门店（`GET /api/admin/v1/merchants/{A2}/stores`）拒绝；`GET /api/merchant/v1/stores` 仅返回 A1 下范围内；A1 正向列表正确。
- 06：A1 管理员在 A2 下创建门店（A2 为 ACTIVE）→ `DATA_SCOPE_DENIED`/404，不新增；在 A1 下创建正向成功（若 A1 为 ACTIVE 且角色有 `store:create`）。
- 07：A1 管理员更新 A2 门店 →拒绝；A2 门店 `merchantId` 被改写为 A1 或反向不可行；A1 合法更新成功并 version+1。
- 08：A1 管理员读/写 A2 门店经营配置 →拒绝，A2 配置不变；A1 配置读/写合法成功。
- 09：A1 管理员管理 A2 门店成员（列表/添加/删除）→拒绝；不能把 A2 成员加到 A1 未经授权的关系或反之；DB 关系/授权版本只随合法操作变化。
- 10：STORE_ADMIN 仅授门店 A11（属 A1）：读/改 A11/配置/成员正向，读/改同商户 A12 拒绝（同租户跨门店）；不能访问 A2/B。
- 11：跨字段/越权参数：伪造 `merchantId` 于 query/body/header、篡改商户编码/租户 ID、使用 `pageSize`/筛选绕过范围均不生效；无越权数据/写；按字段不可变错误码处理。
- 12：R1 报告汇总零越权；所有 A1/A2 正向用例通过且拒绝审计可查（调用者范围）、A 与 B 隔离；与 TC-ACL/XT/XS 去重登记。

#### TC-XS-01～12（T5-10/11，B5-013）

在同一租户 A、商户 A1 下测试 A11/A12（及跨商户 A2 门店）与字段/状态边界。

- 01：STORE_STAFF 仅授 A11：`GET /api/merchant/v1/stores` 只返回 A11，不返回 A12/A2 门店；读取 A11 成功、字段符合只读模板。
- 02：STORE_STAFF/STORE_ADMIN 读取 A12 或 A2 门店详情 →拒绝/404，无数据；读取 A11 成功。
- 03：STORE_ADMIN 仅授 A11 更新 A12 门店 →拒绝；更新 A11 合法字段成功、version+1、审计 `STORE_UPDATED`。
- 04：STORE_ADMIN（无 `store:status`）对 A11/A12 状态动作拒绝；自定义角色含 `store:status` 但仅授 A11：A11 合法状态成功，A12 拒绝；无越权。
- 05：STORE_ADMIN 读 A12 经营配置 →拒绝，A12 配置不泄漏；读 A11 成功。
- 06：STORE_ADMIN 写 A12 经营配置（合法/非法字段、旧/新 version）→拒绝，A12 配置及版本不变；写 A11 合法值成功、CAS 版本+1。
- 07：STORE_ADMIN 看 A12 成员列表 →拒绝；看 A11 成员成功；不返回 A12 成员信息。
- 08：STORE_ADMIN 在 A12 添加/删除成员、或对 A12 用户改权限类型 →拒绝；A12 关系与授权版本不变；A11 合法管理成功并递增版本。
- 09：权限边界：STORE_ADMIN/STORE_STAFF 调商户创建/角色/平台接口 →拒绝；STORE_ADMIN 不能建新商户/建新门店（无权限或范围外）；不自我提权。
- 10：ASSIGNED_MERCHANT 角色若具备 `store:read`（或 `store:create` 等按模板）只能覆盖其授权商户下门店，不含 A2 门店；访问 A2 门店详情/列表/写操作全部拒绝；伪造 merchantId 不扩大。
- 11：请求体/路径冲突：`POST/PUT` 中 tenantId 被服务端覆盖/拒绝，`merchantId` 与 store 所属不一致被拒；`storeId` 路径属于 A12 但 body 改为 A11 不生效；返回字段不泄漏 A12。
- 12：状态边界：门店所属商户 SUSPENDED/CLOSED 或门店自身非 ACTIVE 时写操作按 G1-05/G1-03 拒绝（`MERCHANT_NOT_ACTIVE`/`STORE_NOT_ACTIVE`/状态码）；读历史按范围；恢复 ACTIVE 后合法操作正常；拒绝审计完整。

### 5.4 生命周期、审计日志与 UI

#### TC-LIFE-01～10（T5-13，B5-014）

- 01：租户 ACTIVE→SUSPENDED→ACTIVE：状态/版本/审计正确；暂停后其成员旧 token 被版本/状态拒绝，恢复后重新登录/切换可用。
- 02：租户 ACTIVE/SUSPENDED→CLOSED 终态；CLOSED 后所有写、切换拒绝，租户/成员/角色/商户/门店/配置记录仍可历史查询（按授权），无物理删除。
- 03：商户 ACTIVE→SUSPENDED：商户本身不可写/不可被新建订单等（仅按本阶段范围断言），既有门店记录保留；不改变门店状态；恢复 ACTIVE 后正常；门店归属关系不变。
- 04：商户 ACTIVE/SUSPENDED→CLOSED：商户终态，级联关闭其下未关闭门店（每店 CAS+审计），门店历史可读；无物理删除商户/门店/成员/配置。
- 05：门店 ACTIVE→SUSPENDED→ACTIVE（合法路径）；SUSPENDED 下经营配置保存/编辑拒绝 `STORE_NOT_ACTIVE`；CLOSED 后不可恢复、不可写，历史配置仍可读。
- 06：默认商户保护：普通接口不能禁用/关闭/删除/改 isDefault；租户关闭时仅平台级联关闭允许；默认商户及其门店/成员关系保留，审计记录正确。
- 07：成员/角色生命周期结束（QUIT/CLOSED、角色停用）：账号不删除、关系历史保留；被禁成员旧 token 失效；A 停用不影响 B；撤销后的权限/范围不残留缓存。
- 08：所有资源均无 DELETE 物理删除路由；尝试未批准删除路径返回 404/405，不删除数据；管理端无删除按钮；DB 行与关联完整性保持。
- 09：受保护动作（owner/最后管理员/默认商户/系统角色/ROLE_IN_USE/城市被引用等）被拒绝，状态/版本/行数据不变，并按 G1-07 写拒绝审计。
- 10：停用/关闭后按角色/范围读取历史正常；未授权角色读取拒绝；业务状态通知/事件只在 G1-06 批准范围内发生，不虚构下游订单/退款/结算影响。

#### TC-AUD-01～10（T5-14，B5-015）

- 01：成功动作覆盖：平台配置/城市、租户创建/修改/状态/初始化成功/失败/重试、成员创建/角色/状态/退出、角色创建/更新/启停、商户创建/更新/状态、默认商户创建、门店创建/更新/状态、经营配置保存、商户/门店成员增删，均在 `ht_business_audit_log` 产生对应动作记录。
- 02：字段完整性：每行包含 tenant_id、merchant_id（适用）、operator_user_id/operator_name、action_type、target_type、target_id、before_state、after_state、change_payload、source_ip、trace_id、created_at；成功审计与实际变化一致。
- 03：系统动作（初始化成功/失败/重试、事件消费回填、级联关闭）操作者写 `SYSTEM`/系统标识，不伪装管理员；traceId 与请求/任务/消息关联；租户/商户范围正确。
- 04：原子性：业务事务内审计失败使业务回滚；成功提交必有审计/Outbox；幂等重放/重复消费不重复成功审计；迟到/冲突不伪造成成功。
- 05：拒绝/冲突审计：已认证越权（跨租户/跨商户/跨门店/字段/角色越权）、状态/版本/幂等冲突、owner/最后管理员/默认商户保护、切换拒绝均产生 `ACCESS_DENIED`/`*_REJECTED`/`TENANT_SWITCH_DENIED`/`INIT_EVENT_CONFLICT` 审计；payload 不含敏感原值/请求体。
- 06：追加性/不可变：无 UPDATE/DELETE 审计的业务接口/服务方法；审计写入后业务变更不会修改历史行；数据库账号权限最小化；测试尝试删除/篡改无公开入口。
- 07：查询隔离：租户 A 不可读 B 的审计；平台全局 `tenant_id=0` 审计仅平台授权角色可见；权限/范围过滤在服务端；这期若无审计查询 API，验证只读通道/数据库权限与设计一致。
- 08：平台跨租户/租户管理动作审计：租户创建/状态/初始化重试/关闭级联等记录平台/系统操作者与 traceId；租户管理员不能写平台审计或伪造操作者。
- 09：响应错误与异常：400/401/403/404/409/500 统一错误结构、无堆栈/SQL/内部异常原文；每个响应含 `X-Trace-Id` 且可在服务端日志定位本条错误。
- 10：证据/日志中的审计样例与 DB 查询一致；审计记录保留可查（测试不删除其依赖证据）；报告含计数/缺口（应为 0）。

#### TC-LOG-01～06（T5-14，B5-015）

- 01：敏感禁止扫描：对测试全链路服务端日志、审计 payload、错误响应/证据检索密码、Token、Authorization/Cookie、密钥、完整手机号、证件号/银行卡号、连接串、SQL 参数原文——命中真实/合成敏感值项数=0（允许脱敏掩码）；平台配置敏感键不输出值。
- 02：脱敏规则：手机号/邮箱/证件/配置 `change_payload` 按 G1-07 §4 输出；业务需要的详情返回最小必要字段；列表默认掩码；错误消息长度/清洗符合规范。
- 03：Trace 生成/校验：缺失或非法 `X-Trace-Id`（含换行/超长/非法字符）由入口生成 UUID；合法值原样传播；响应头 `X-Trace-Id` 与日志/审计一致。
- 04：跨服务/异步传播：平台→商户 Feign/MQ、商户→平台消费、超时扫描/重试、DLQ 重试日志能用 traceId 串联；生产者/消费者事件日志关联；无 traceId 泄露敏感数据。
- 05：MDC/线程隔离与清理：并发请求/线程池复用不串 traceId/tenantId/userId；请求/消费结束清理 MDC/上下文；异常路径同样清理；测试用多线程/重复请求验证。
- 06：错误日志内容与分级：业务拒绝为 WARN 含原因码/ID；未预期异常为 ERROR 服务端堆栈/grep 确认无用户敏感载荷；DLQ/审计失败/Outbox 耗尽告警日志含 eventId/traceId 不含载荷秘密；客户端不接收服务端堆栈。

#### TC-UI-01～12（T5-15，B5-016）

按 G1-04 页面与真实后端执行；每项记录路由、角色、操作、请求/响应、控制台/网络错误、截图/录制（合成数据、脱敏）。

- 01：平台管理员菜单/路由：平台配置、城市管理、租户管理/详情可访问；非平台账号不显示/直访 403；导航刷新保持正确。
- 02：租户管理员菜单/工作空间：组织概览、成员、角色、商户、门店可访问；路由直达/刷新按服务端权限；INIT-03 登录与租户切换器复用，不出现第二套切换器。
- 03：列表与筛选：各列表分页/关键字/状态/类型/角色等筛选与后端一致；空态/加载态/总数/重置正确；无横向越界数据。
- 04：表单校验：平台配置、城市新增/编辑、租户向导、成员/角色、商户、门店、经营配置合法/非法输入（必填/长度/时间/数值范围/枚举/重复编码）前端提示与服务端错误一致；按钮防重复提交。
- 05：加载/错误/重试：慢请求显示加载态；接口 4xx/5xx 显示统一错误信息，可重试；无堆栈/SQL/敏感信息；不出现空白页或未处理 Promise。
- 06：无权限：无权限按钮不渲染；直接访问未授权路由进入 403 页面；后台接口仍由服务端拒绝；页面不展示越权数据；403/401 处理符合 G1-04。
- 07：确认/取消：启停/关闭/退出/移除成员关系/停用角色均有确认框与影响说明；取消不发请求；确认后刷新状态一致；无删除租户/成员/商户/门店按钮。
- 08：租户初始化：SINGLE 创建后详情 2 秒轮询、页面隐藏暂停、SUCCESS 显示默认商户 ID、FAILED 显示错误+重试按钮（权限控制）、重试后继续轮询；GROUP 显示 NOT_APPLICABLE 与启用按钮；关闭/暂停文案/动作正确。
- 09：门店经营配置：首次保存/带 version 更新/冲突提示刷新；超售关闭时上限不可编辑/校验，超售开启时 0–9999 可编辑；时间选择器/确认模式/超时（1–1440）前端校验；STORE_NOT_ACTIVE 提示正确。
- 10：操作后刷新/回读：创建/更新/启停/成员关系变更后刷新列表/详情与 DB 一致（B5-016）；默认商户保护按钮隐藏且直接调用仍被拒提示；版本冲突后重新加载不覆盖他人更新。
- 11：角色/范围可见性：平台/租户管理员/商户管理员/门店管理员/员工按 G1-02 看到不同菜单、按钮、字段与数据范围；前端隐藏/修改参数无法绕过（与后端对抗断言联动）；同人跨租户切换后权限/数据立即切换。
- 12：体验/可访问性：中文文案与状态标签准确；确认框键盘可操作/标签关联；1366×768 桌面布局可用；错误/空态/加载态不遮挡操作；无未批准的新页面/字段/按钮，浏览器控制台/网络无意外错误。

### 5.5 构建、安全、依赖与验收闭环

#### TC-BLD-01～03（T5-16/18，B5-018/020）

- 01：后端 `mvn -B -f backend/pom.xml -DskipTests validate` 与 `clean package` 退出码 0，生成九个 `hotel-*.jar`，记录日志/产物清单/与 G0 数量核对。
- 02：前端 `npm --prefix frontend ci` 成功且锁文件无意外变更，`npm --prefix frontend run build:prod` 退出码 0、生成 `frontend/dist/index.html` 及构建产物；`vue-tsc` 诊断不高于 G0 基线，不删除/屏蔽检查；前端 CI 按 TC-CI-03 另有独立远端运行证据。
- 03：`git diff --check BASE_SHA HEAD` 无输出（退出码 0）；`mvn -B -f backend/pom.xml test` 退出码 0、既有测试数不减少、跳过项（7 个 Redis IT 等）说明与 G0 一致；构建/测试日志完整可复核。

#### TC-SEC-01～08（T5-17，B5-019）

- 01：越权零容忍汇总：TC-XT/XM/XS/ACL 的跨租户/跨商户/跨门店/字段越权成功计数均为 0；任何 >0 阻断并修复重测。
- 02：平台/租户/内部身份边界：无 PLATFORM 权限的租户账号访问平台接口拒绝；无 SERVICE 身份的请求访问内部接口拒绝；伪造服务头/租户头/用户头失败；内部信任传播不泄漏。
- 03：垂直/自我提权：租户管理员不能授予 PLATFORM/tenant:* 治理权限或越权角色；成员不能改自己/他人角色超出可授予集合；系统角色不可改；拒绝并审计。
- 04：敏感信息暴露：接口响应/错误/日志/审计/前端页面/证据不含密码、Token、密钥、平台敏感配置、完整手机号/证件号；错误不回显堆栈/SQL/内部主机/第三方原文；脱敏检查符合 G1-07。
- 05：输入与注入/XSS：城市/租户/成员/角色/商户/门店/配置名称/备注/地址/编号中的脚本/HTML、SQL 特殊字符、超长输入、换行/日志注入字符按校验/清洗拒绝或安全渲染；无 SQL 注入、存储/反射 XSS、日志注入。
- 06：幂等/并发/重放滥用：重复提交/并发创建/重试接口不产生重复资源/无限授权；非法 requestKey/version/状态绕过被拒；DLQ/replay 仅授权服务/运维可用并留痕。
- 07：依赖与漏洞：使用现有依赖扫描工具无高风险/严重（或按 §12 无豁免项关闭），新增依赖（如有）已审批锁定版本；记录工具/版本/结果。
- 08：仓库/数据合规：仓库、测试日志、截图、证据中无真实密钥、Token、连接串、真实客户/证照/手机号；扫描结果与人工复核记录齐全，无未批准后端后门/调试接口。

#### TC-DEP-01～04（T5-17，B5-019）

- 01：对比 G0/基线与变更后的 Maven 依赖树/npm lock，无未批准新增依赖；确有必要的新增必须有审批记录、版本锁定与安全评估。
- 02：`backend/pom.xml`、`frontend/package.json`、`frontend/package-lock.json` 无意外版本漂移；`npm ci` 可复现安装；Maven 可离线/缓存可复现（按环境）。
- 03：工具链版本/构建镜像/CI 配置符合锁定基线（Java/Git/Maven/Node/npm），记录版本差异及批准；不因未记录的环境差异造成假通过。
- 04：第三方依赖/许可证/漏洞扫描结果留证；无真实密钥/敏感数据入库；安全基线差异（如 INIT-03/04 已知缺陷）记录且不被本轮新增放大。

#### TC-CI-01～05（T5-18，B5-020）

- 01：PR/MR 从正确目标分支（当前集成分支/受保护分支）切出，包含本轮批准范围与合并基准，无未登记提交/生成物污染。
- 02：实际 CI（后端 `backend-ci.yml` 的 validate/clean package/test/九 JAR 校验）通过并留日志/退出码；若 CI 配置或环境被修改记录审批，不能只引用本地结果。
- 03：G2 落地的前端 CI（`.github/workflows/frontend-ci.yml`，§3.1）在真实 GitHub Actions 运行通过并留运行 URL/run id、安装与构建日志、`frontend/dist` 产物摘要和退出码；本机构建或仅提交 YAML 均不能替代；工作流配置变更按 G1 变更控制审批。
- 04：非作者评审记录（PR/MR 评论/结论），评审人不是实现作者，覆盖范围/权限/事件/审计/测试；评审意见已闭环或登记。
- 05：合并 SHA、证据索引、测试报告、D5-01～D5-17、G0/G1 记录、CI 日志、审批签署一致可追溯；工作区最终干净。

#### TC-ACC-01～03（T5-18，B5-020）

- 01：B5-001～B5-020 逐项验收报告/证据索引完整，每项有测试/证据/结论（通过或按 §12 正式处理），无缺项；T5-01～T5-18 盘点无遗漏；S5-13 全部强制用例通过。
- 02：零容忍项（跨租户/跨商户/跨门店/字段越权成功=0、敏感泄露=0、真实密钥/客户数据=0、物理删除=0、测试削减=0）全部为 0 或按 §12 正式决策；D5-01～D5-17 与部署/恢复/回滚说明满足；遗留风险/后续依赖（订单/退款/结算）仅登记不虚构验收。
- 03：CI 实际通过并合并到批准分支，PR/MR 非作者评审通过，项目负责人按阶段门 G3 签署；合并 SHA、CI 结果、报告/证据/审批记录一致，最终结论方可写“通过”。

## 6. 通过判定、失败处理与证据索引

1. **通过条件**：T5-01～T5-18 全部执行且结果有原始证据；B5-001～B5-020 全部满足；零容忍项为 0；构建/CI/评审/签署闭环；本文件所列所有组 01..N 用例全部通过或经 §12 正式处理（零容忍项不得豁免）。任一强制项失败、缺证据、测试被跳过（无批准）不得宣称完成/通过。
2. **失败处理**：记录用例 ID/断言/环境/起始提交/原始日志/复现步骤；修复后提交新 commit 回归受影响用例+相关回归组；不能用重跑偶然通过覆盖首次失败记录，应保留失败与复测证据。
3. **证据索引建议**：`docs/engineering/INIT-05/` 下按 D5-01～D5-17/S5-xx/用例组保存报告与日志摘要链接；原始大日志可存证据目录并保证路径/哈希可复核（禁止提交真实密钥/个人数据）。最终 `S5-14` 证据索引须把本文件每组映射到测试类/报告与执行记录。
4. **变更控制**：本文件为 2026-12-31 项目负责人批准的 G1 V1.2 基线；实现中如需变更用例、放宽断言、跳过测试或新增测试依赖，须提交 `G1-CR-xx` 更新受影响 G1 文档并重新审批；不得在实现测试中删除/弱化零容忍断言。
