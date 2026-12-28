# 多商户酒店管理与预订平台
# INIT-03 实施任务书 V1.0

| 属性 | 内容 |
|---|---|
| 阶段 | INIT-03 多租户底座：上下文、认证集成与数据隔离 |
| 版本 | V1.0 |
| 状态 | 已制定，待执行/验收；不是验收通过证明 |
| 前置 | INIT-02 基线已冻结于 GitHub `main` 提交 `395419a`（标签 `INIT-02-baseline`，PR #1） |
| 依据 | 工程基线说明书 V1.1 §4.2、§5、§6、§7、§8.2、§12.2、§13、§17；工程初始化实施清单 V1.0 §7（INIT-007/INIT-008）；DB V1.3 全量建表 DDL；上游源码能力差距核对表 V1.0 §4/§5；若依生态能力盘点与复用建议 V1.0 §5；工程基线说明书 V1.1 增量条款 V1.1-4 |
| 冻结起点 | `395419a61c477fa1579659b8f856db98edcd7dc6`；后续开发分支从该提交或已同步的 `main` 切出 |
| 分支纪律 | `main` 禁止直接推送；`develop` 仅接收通过 CI 和代码评审的合并请求；使用短生命周期 `feature/<需求或任务号>-<简述>` 分支 |

## 1. 目标

在 INIT-02 九个服务骨架之上，建立**认证后可信的租户上下文**，覆盖上下文的建立、传播、清理、认证集成与数据隔离，形成可被自动化用例验证的多租户底座。只实现底座能力及验证所需的最小读路径，不实现酒店业务功能。

对应工程基线说明书 V1.1 §13 的 E1 基础底座（认证、用户、权限、租户上下文、统一异常/日志/追踪、配置），退出条件为「用户可登录并安全切换租户；审计可追踪」。

## 2. 冻结服务与端口（沿用 V1.1-4，不得变更）

| 服务 | artifactId/服务名 | 根包名 | 端口 |
|---|---|---|---:|
| 平台 | hotel-platform | `com.ruoyi.hotel.platform` | 9301 |
| 商户 | hotel-merchant | `com.ruoyi.hotel.merchant` | 9302 |
| 产品 | hotel-product | `com.ruoyi.hotel.product` | 9303 |
| 库存 | hotel-inventory | `com.ruoyi.hotel.inventory` | 9304 |
| 订单 | hotel-order | `com.ruoyi.hotel.order` | 9305 |
| 交易 | hotel-trade | `com.ruoyi.hotel.trade` | 9306 |
| 会员 | hotel-member | `com.ruoyi.hotel.member` | 9307 |
| 消息 | hotel-message | `com.ruoyi.hotel.message` | 9308 |
| 运营 | hotel-ops | `com.ruoyi.hotel.ops` | 9309 |

## 3. 实施范围

### 3.1 租户上下文建立（INIT-03-01）

- 建立服务端可信 `TenantContext`，至少包含 `tenantId`、`membershipId`、`userId`、`traceId`，必要时包含经授权解析的 merchant/store 范围及客户端来源（V1.1 §6.1）。
- 上下文在认证成功后由服务端建立；不得信任前端任意传入的 `tenantId`。请求参数/路径中的 tenantId 必须与已认证上下文一致，或通过明确的租户切换流程重新签发/更新上下文。
- 租户模型按 DB V1.3 五张表实施：`ht_tenant`、`ht_tenant_membership`、`ht_tenant_role`、`ht_tenant_role_permission`、`ht_tenant_membership_role`；不以 `sys_user`/`sys_role`/`sys_dept` 替代（差距核对表 §5）。
- 切换租户时重新校验 Membership 状态、租户状态、角色、权限与可访问范围（工程初始化实施清单 §7）。

### 3.2 上下文传播（INIT-03-02）

- 网关与服务间调用采用可信传递，并**清理客户端伪造的内部上下文头**；Token 仅携带必要租户上下文，不携带完整权限集合。
- 同步调用、Feign/内部调用、Redis Key（按 `tenant_id` 命名）、日志 MDC、链路追踪、审计记录均传递或可解析租户上下文；不得依赖线程本地变量跨线程/跨消息自动传播（V1.1 §2.2、§6.1、§11）。
- MQ 事件体包含 `eventId`、`eventType`、`eventVersion`、`occurredAt`、`traceId`、`tenantId`（平台级事件可为空并明确标识）及必要业务主键与来源服务（V1.1 §8.2）；各业务服务只写本 Schema 的本地 `ht_event_outbox`，不得跨服务写库。
- 后台任务、定时任务、消息消费者、导出任务、回调与重试任务必须显式恢复租户上下文；没有 HTTP 请求也不得绕过隔离（V1.1 §6.2 第 7 条）。

### 3.3 上下文清理（INIT-03-03）

- 请求结束（含异常路径）必须清理上下文，防止线程复用导致租户串号；提供统一清理入口与可观测日志。
- 用户切换租户后，旧租户缓存、页面状态与权限不得残留；缓存 Key、会话与权限解析按当前上下文重新生效。
- Membership 禁用、租户停用或角色撤销后，通过 Token 有效期、版本校验或会话失效机制使旧 Token 及时失效（V1.1 §6.4）。

### 3.4 认证集成（INIT-03-04）

- 针对上游 `LoginUser.java`/`TokenService.java` 现状（仅 token、userid、username、roles、permissions、sysUser，Redis 缓存 LoginUser），补齐 Tenant/Membership 查询、状态校验、当前租户选择与切换、当前 Tenant 下角色/权限解析；同一用户跨 Tenant 可拥有不同角色。
- 角色授权以 membership 为主体，按 tenant 作用域校验 role 所属租户；禁止把其他租户 roleId 绑定到当前 membership；租户管理员全商户/指定商户/门店范围由服务端统一判定。
- 不得误用：`sys_dept` 不等于 Tenant/商户/门店层级；`DataScopeAspect` 部门过滤只可作为 Tenant 范围内的附加过滤；`sys_role` 不可直接替代 DB V1.3 的 Tenant Role/Membership Role；前端 `v-hasPermi` 不构成 API 安全边界。
- 前端管理后台租户切换适配（Tenant Selector、切换清缓存/路由/权限、请求上下文）以服务端重新验证 Membership 为前提（差距核对表 SRC-06）。

### 3.5 数据隔离（INIT-03-05）

- 统一租户数据访问组件/拦截器：租户业务查询强制带 `tenant_id = 当前上下文 tenantId`；新增时 `tenant_id` 从可信上下文赋值；更新/删除同时校验主键与 tenant_id；批量操作逐项校验（V1.1 §6.2）。
- SQL 拦截必须有明确白名单、可观测日志及测试，不可仅依赖字符串拼接；对 Mapper/Repository 增加静态扫描或评审检查，重点排查无租户条件的 select/update/delete（V1.1 §6.3）。
- 全局表按 DB V1.3 白名单处理：`ht_platform_config`、`ht_city`、`ht_room_facility` 不伪造 tenant_id；`ht_message_template.tenant_id=0` 表示平台共享模板、大于 0 表示租户自定义模板。跨租户管理操作只能由明确的平台级权限执行，记录操作者、目标租户、原因和审计日志。
- 租户隔离不能替代商户/门店数据范围授权；NOT NULL 约束只是最后一道防线，不替代应用层授权。
- 若依系统字典 `sys_dict_type`、`sys_dict_data` 继续复用；避免把若依系统初始化 SQL 混入九个酒店业务 Schema。

### 3.6 多租户专项测试（INIT-03-06）

至少准备两个租户、不同商户/门店和多成员角色，覆盖工程初始化实施清单 §7 的 INIT-007/INIT-008 与 V1.1 §12.2 全部用例：

- 跨租户读取/更新/删除/导出、ID 猜测、批量接口、缓存命中、消息消费均不得穿透租户边界（至少覆盖 API、SQL、缓存、MQ 四类）。
- 切换租户后旧租户缓存、页面状态和权限不残留；Membership 禁用、租户停用、角色撤销后旧 Token 不能继续访问受限资源。
- 消息消费者、定时任务、导出任务、回调与重试正确恢复上下文；租户管理员全商户与指定商户/门店范围准确生效；全局字典/配置与租户私有数据边界正确。

## 4. 依赖约束

1. 不修改根 POM 已锁定的 Java、Spring Boot、Spring Cloud、Spring Cloud Alibaba 等技术版本；九个服务名称、端口、groupId、artifactId、版本继承关系保持不变。
2. 认证集成若需扩展原若依模块（`ruoyi-auth`、`ruoyi-gateway`、`ruoyi-common-security` 等），须最小化改动并经独立评审，不得破坏若依既有系统管理能力和九个服务边界。
3. 数据隔离所需的最小数据库访问、Redis、Nacos、MQ 客户端引入，必须按已批准 HLD V1.1/DB V1.3 口径并单独评审；不得默认启用 Seata，不得用若依日志/Quartz/Seata 模块替代 Outbox。
4. 当前交付包 `06_待补齐的批准基线文件/缺件清单.md` 所列 SRS/BPD/HLD/API/UI/TEST 正式版与 DB V1.3 完整设计说明书尚未取回。若某项实施依赖这些缺失文档才能确定口径，**停止该子项实施并提交问题报告**，不得以推测替代批准基线。
5. CI 流水线（PRE-008）与保护分支/代码评审规则（PRE-004）尚未落实；合并请求按 §4.2 执行，不得以自测替代 CI 与代码评审。
6. 前端依赖锁文件尚未固定，涉及前端租户切换适配时先按 V1.1-7 记录实际包管理器与构建结果，不得擅自更换包管理器基线。

## 5. 禁止事项

- 不修改已批准的 SRS/BPD/HLD/API/UI/TEST/DB V1.3 设计；发现冲突先提交变更申请。
- 不实现业务接口与业务流程：房型/库存/订单/支付退款/入住退房/长租/会员优惠券等属 E2 及以后阶段。
- 不整体引入社区多租户插件、Flowable、报表/BI、Elasticsearch、分库分表等扩展（若依盘点 §7、差距核对表 §6、`V1.1-8` 主线口径）。
- 不跨服务写库、不让业务线程以非事务双写替代 Outbox；不在 Token 中放完整权限集合；不信任客户端传入的 tenant_id 或内部上下文头。
- 不直接把上游 Docker Compose 示例（MySQL 5.7 口径）作为部署配置；不修改 Docker/Nacos/MySQL 配置除非经评审的独立任务授权。
- 禁止把个人临时调试代码、密钥、真实客户数据和构建产物提交仓库；不直接推送 `main`，不绕过 CI/评审合并 `develop`。
- 不删除、覆盖或格式化与 INIT-03 无关的文件；基线冻结提交链与验收证据必须保留。

## 6. 实施步骤

1. 核对工作区与分支：确认从 `395419a` / `INIT-02-baseline` 起点切出功能分支，INIT-02 提交链与证据完好。
2. 补齐前置缺件与 CI 门禁；无法补齐的按 §4.4 提交问题报告并明确影响范围。
3. 依据 DB V1.3 五张租户模型表与 §3.1 设计并实现 `TenantContext` 及建立/校验/切换流程（INIT-03-01）。
4. 实现网关与服务端的可信传递、伪造头清理、Redis/MQ/MDC/追踪上下文及显式恢复机制（INIT-03-02）。
5. 实现统一清理入口、异常路径清理与切换租户的缓存/权限失效（INIT-03-03）。
6. 完成认证集成、Membership 状态与 tenant 作用域角色/权限解析、前端租户切换适配（INIT-03-04）。
7. 实现统一租户数据访问组件、全局表白名单、静态扫描与平台级跨租户审计（INIT-03-05）。
8. 编写并运行多租户专项测试与质量门禁（INIT-03-06），保存完整测试证据。
9. 执行根工程 Maven `validate` / `clean package`、单元测试与静态检查；检查 Git 差异、`git diff --check` 与工作区状态。
10. 输出逐项自测报告与完整命令/日志摘要，按 §4.2 发起合并请求（说明影响模块、接口/数据库变更、测试证据、配置变化与回滚方式），不自行宣布验收通过。

## 7. 验收命令

```powershell
mvn -f .\backend\pom.xml -DskipTests validate
mvn -f .\backend\pom.xml -DskipTests clean package
mvn -f .\backend\pom.xml test
```

另需执行多租户专项测试、Mapper/Repository 静态扫描与配置/密钥检查，并保留输出。Git 检查：

```powershell
git status --short
git diff --check
git diff --stat
```

验收必须证明运行时行为：至少两个租户的真实调用、缓存、异步消费与导出路径，不得仅以静态代码或配置文件存在作为通过证据。

## 8. 硬性验收标准

| 编号 | 验收项 | 通过标准 |
|---|---|---|
| B3-001 | 上下文建立 | 认证后建立可信 TenantContext，字段齐全；前端传入 tenantId 不能决定上下文 |
| B3-002 | 认证与切换 | Tenant/Membership 查询、状态校验、当前租户选择与切换可用；切换后重新校验 Membership/角色/权限/范围 |
| B3-003 | 可信传播 | 网关与服务间传递可信、客户端伪造内部头被清理；Token 不含完整权限集合 |
| B3-004 | 非 HTTP 上下文 | Redis Key、MQ 事件、日志 MDC、链路追踪、异步消费者/定时任务/导出/回调均正确携带或恢复上下文；Outbox 本地 Schema 部署 |
| B3-005 | 上下文清理 | 正常与异常路径均清理；切换租户后旧租户缓存/权限不残留；禁用 Membership/停用租户/撤销角色后旧 Token 失效 |
| B3-006 | 数据访问隔离 | 查询/新增/更新/删除/批量均强制 tenant_id；全局表白名单正确；拦截器有白名单、日志与扫描检查；平台级跨租户操作有授权与审计 |
| B3-007 | 角色与数据范围 | 角色以 membership 为主体按 tenant 作用域校验；商户/门店范围由服务端统一判定；未误用 sys_dept/DataScopeAspect/sys_role/v-hasPermi |
| B3-008 | 隔离专项测试 | V1.1 §12.2 与实施清单 INIT-007/INIT-008 用例全通过，覆盖 API、SQL、缓存、MQ 四类越权路径，高危问题清零 |
| B3-009 | 构建与门禁 | 根工程 `validate`/`clean package`、单元测试与静态检查通过；无新增高危漏洞与未批准依赖/版本升级 |
| B3-010 | Git 与分支纪律 | 差异仅限授权范围；`git diff --check` 无错误；无密钥/客户数据/构建产物入库；提交信息含任务编号，合并请求要素齐全 |

所有硬性验收项必须通过；任何一项失败，INIT-03 判定不通过，不允许有条件通过。

## 9. 自测报告交付格式

执行者必须逐项填写 B3-001 至 B3-010 的：执行命令/检查方法、实际结果、日志或文本证据、结论。另附：

- Maven validate / clean package / 单元测试完整摘要；
- 多租户专项测试用例清单与结果（含两个租户、商户/门店范围、角色矩阵）；
- 上下文建立/传播/清理的运行时证据与伪造头清理验证；
- 数据隔离静态扫描结果、全局表白名单清单与平台级操作审计样例；
- 配置变化、依赖引入及版本清单（含经评审的变更记录）；
- Git status、diff stat、diff check 结果；
- 未解决问题、缺件影响及是否影响验收；
- 影响模块、接口/数据库变更、测试证据、配置变化与回滚方式（供合并请求复用）。

## 10. 阶段完成定义

只有项目负责人依据本任务书核验所有证据并明确判定通过，且合并请求通过 CI 与代码评审按 §4.2 合入集成分支后，INIT-03 才算完成。执行者自测通过不等于项目验收通过；此前不得宣布进入 INIT-04 或开始酒店业务功能开发。
