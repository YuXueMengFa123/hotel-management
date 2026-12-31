# INIT-05 G1-03 API 契约增量 V1.1（待批准）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | V1.1-g1-draft（待批准） |
| 编制日期 | 2026-12-31 |
| 基线 | 08_API与UI设计说明书_V1.0、INIT-05 实施任务书 V1.1、G1-02/G1-05 |
| 状态 | 待项目负责人审批；批准前不得作为编码依据 |

修订记录：V1.1-g1-draft（2026-12-31）补充多租户组织、门店经营配置、商户/门店状态与成员范围契约；不破坏 V1.0 已批准路径语义，变更点见 §7。

## 1. 通用约定

- 响应沿用现有统一包装，下文只冻结 `data` 载荷；分页响应 `{list,total,pageNum,pageSize}`，`pageNum>=1`，`pageSize` 默认 20、最大 100。时间统一 ISO-8601 UTC，时间字段使用 `time` 后缀；日期仅日期使用 `yyyy-MM-dd`。
- 鉴权：平台接口为 `/platform/**`，使用 PLATFORM principal + §G1-02 平台权限码；租户接口为 `/tenant/**`、`/api/admin/v1/**`、`/api/merchant/v1/**`，必须 TENANT principal 且携带服务端 tenantId/membershipId；`/internal/**` 仅 SERVICE 身份。任何接口都不接受客户端传入的 `tenantId` 覆盖身份上下文。
- 数据范围按 G1-02 §5 在服务端计算；无权限返回 403，不存在或跨租户引用统一 404，不泄露存在性。
- 写接口权限、状态与审计规则遵循 G1-02/G1-05/G1-07。下文“每个写接口”均要求：失败不落业务数据（幂等冲突、权限拒绝等），成功同事务写审计与必要的 Outbox。
- 并发控制：已存在资源的状态/内容修改必须传 `version`（int64），服务端 CAS，不匹配返回 `409 VERSION_CONFLICT`；创建接口不传 version。资源详情返回当前 `version`。
- 幂等创建：租户、商户、门店创建要求 `requestKey`，格式 `[A-Za-z0-9_-]{8,64}`；同作用域同 key 且请求指纹（关键业务字段规范化后的 SHA-256）一致返回已有资源（不重复写/审计，200 或首次 201）；指纹不一致返回 `409 IDEMPOTENCY_CONFLICT`。作用域分别为全局（租户）、租户内（商户）、商户内（门店）。
- 错误响应：`{code, message, details?}`，`code` 为稳定大写下划线码，`message` 不暴露内部堆栈、SQL 或跨租户信息。通用码：`VALIDATION_FAILED`(400)、`UNAUTHENTICATED`(401)、`AUTHZ_VERSION_EXPIRED`(401)、`PERMISSION_DENIED`(403)、`DATA_SCOPE_DENIED`(403)、`RESOURCE_NOT_FOUND`(404)、`VERSION_CONFLICT`(409)、`IDEMPOTENCY_CONFLICT`(409)、`INVALID_STATE_TRANSITION`(409)、`INTERNAL_ERROR`(500)。资源专属码在接口处列出。
- 审计成功/失败事件码见 G1-07；所有写操作不提供物理删除资源接口。

## 2. 平台管理接口

### 2.1 平台配置与城市

| 方法/路径 | 权限 | 请求/响应要点 | 主要错误 |
| --- | --- | --- | --- |
| `GET /platform/configs` | `platform:config:read` | 返回配置项数组 `{configKey,configValue,valueType,description,version,updateTime}`；仅返回白名单非敏感配置，不含密钥/凭证/连接串 | — |
| `GET /platform/configs/{configKey}` | `platform:config:read` | 单配置读取，同上字段 | `RESOURCE_NOT_FOUND` |
| `PUT /platform/configs/{configKey}` | `platform:config:update` | body `{configValue,version,reason}`；按 `valueType` 校验（STRING/INT/BOOL/JSON/ENUM）；CAS 更新并写审计 | `VERSION_CONFLICT`、`VALIDATION_FAILED`、`SENSITIVE_CONFIG_FORBIDDEN` |
| `GET /platform/cities` | `platform:city:read` | query `keyword,status,pageNum,pageSize`；返回 `{id,cityCode,cityName,provinceCode,sort,status,version}` | — |
| `POST /platform/cities` | `platform:city:create` | body `{cityCode,cityName,provinceCode?,sort?}`；`cityCode` 唯一、格式大写字母数字，创建后不可改；初始 ACTIVE | `DUPLICATE_CITY_CODE`、`VALIDATION_FAILED` |
| `PUT /platform/cities/{cityId}` | `platform:city:update` | body `{cityName,provinceCode?,sort?,version}`；`cityCode` 不可修改 | `VERSION_CONFLICT`、`CITY_CODE_IMMUTABLE` |
| `POST /platform/cities/{cityId}/status` | `platform:city:status` | body `{status:'ACTIVE'|'DISABLED',version,reason?}`；停用后不可被新建/修改门店引用，既有门店保留 | `VERSION_CONFLICT`、`INVALID_STATE_TRANSITION` |
| `GET /internal/cities/{cityCode}` | SERVICE | 返回 `{cityCode,cityName,status}` 供商户服务校验门店城市；不存在 404 | `RESOURCE_NOT_FOUND` |

平台配置键与默认值列入种子/初始化文档；`booking.*` 等业务配置的消费方不在 INIT-05 修改。平台城市“DISABLED”是城市启停词汇，不表示租户状态。

### 2.2 租户生命周期

| 方法/路径 | 权限 | 请求/响应要点 | 主要错误 |
| --- | --- | --- | --- |
| `GET /platform/tenants` | `platform:tenant:read` | query `keyword,tenantType,tenantStatus,initStatus,pageNum,pageSize`；返回租户摘要及 `initStatus/defaultMerchantId` | — |
| `POST /platform/tenants` | `platform:tenant:create` | body `{requestKey,tenantName,tenantType:'GROUP'|'SINGLE',ownerUserId,contactName?,contactPhone?,expireTime?}`；服务端生成 `tenantNo`、创建 owner 成员关系与角色；SINGLE 写 `TenantCreated`；返回 201 租户详情（PENDING；GROUP=NOT_APPLICABLE，SINGLE=PROCESSING） | `IDEMPOTENCY_CONFLICT`、`OWNER_NOT_FOUND`、`OWNER_ALREADY_IN_TENANT`(如历史未关闭成员)、`VALIDATION_FAILED` |
| `GET /platform/tenants/{tenantId}` | `platform:tenant:read` | 详情 `{tenantId,tenantNo,tenantName,tenantType,tenantStatus,initStatus,initErrorCode,initErrorMessage,initAttemptCount,initLastAttemptTime,defaultMerchantId,ownerUserId,ownerMembershipId,contactName,contactPhone,expireTime,version,createTime}` | `RESOURCE_NOT_FOUND` |
| `GET /platform/tenants/{tenantId}/init` | `platform:tenant:read` | 初始化轮询专用轻量载荷 `{tenantId,tenantStatus,initStatus,initErrorCode,initErrorMessage,initAttemptCount,initLastAttemptTime,defaultMerchantId,version}`；成功后 `defaultMerchantId` 必填 | `RESOURCE_NOT_FOUND` |
| `PUT /platform/tenants/{tenantId}` | `platform:tenant:update` | body `{tenantName,contactName,contactPhone,expireTime,version}`；不改变 `tenantType/tenantNo/owner/状态`；`expireTime` 不能早于当前时间（已过期租户可延长） | `VERSION_CONFLICT`、`TENANT_TYPE_IMMUTABLE`、`TENANT_CLOSED` |
| `POST /platform/tenants/{tenantId}/status` | `platform:tenant:status` | body `{status,version,reason?}`；按 G1-05 §2 迁移；`PENDING+PROCESSING` SINGLE 禁止手工 ACTIVE/CLOSED；返回最新详情 | `VERSION_CONFLICT`、`INVALID_STATE_TRANSITION`、`TENANT_INIT_NOT_READY`、`TENANT_INIT_IN_PROGRESS`、`TENANT_CLOSED` |
| `POST /platform/tenants/{tenantId}/init/retry` | `platform:tenant:init-retry` | body `{reason?}`；仅 PENDING+FAILED 发起重试并写重试 Outbox；PROCESSING 幂等 202；其余 409；返回 202 init 载荷 | `INIT_NOT_RETRYABLE`、`INIT_IN_PROGRESS`(202 不作为错误) |

`POST /platform/tenants` 中 `ownerUserId` 必须为既有启用账号；`tenantName` 1–128 字符；`contactPhone` 仅作联系用途，响应按权限可脱敏展示；`tenantNo` 生成规则在实现中固定并唯一（如 `T`+数字 ID），不可由客户端指定。默认商户名由事件携带，取 `tenantName` 加固定后缀（如“默认商户”），总长不超过商户名上限。

## 3. 租户成员与角色接口

| 方法/路径 | 权限 | 请求/响应要点 | 主要错误 |
| --- | --- | --- | --- |
| `GET /tenant/memberships` | `tenant:member:read` | query `keyword,status,roleId,pageNum,pageSize`；按成员可见范围过滤（TENANT_ADMIN 全量；其他角色仅本人摘要，除非显式授予 read 权限与范围） | `PERMISSION_DENIED` |
| `GET /tenant/memberships/{membershipId}` | `tenant:member:read` 或本人 | 返回 `{membershipId,userId,username,employeeNo,employeeName,isOwner,membershipStatus,version,roleIds,roles,expireTime,createTime}`；不跨租户 | `RESOURCE_NOT_FOUND`、`MEMBERSHIP_OWNER_REQUIRED` |
| `POST /tenant/memberships` | `tenant:member:create` | body `{userId,roleIds,employeeNo?,employeeName?,expireTime?}`；要求账号启用、本租户无未关闭成员关系（唯一键）、角色都属于本租户且启用、`roleIds` 非空；创建即 ACTIVE，不要求范围先建立；范围经商户/门店成员接口配置 | `DUPLICATE_MEMBERSHIP`、`ROLE_NOT_FOUND`、`ROLE_DISABLED`、`USER_DISABLED`、`VALIDATION_FAILED` |
| `PUT /tenant/memberships/{membershipId}/roles` | `tenant:member:role` | body `{roleIds,version}`；全量替换角色集合，非空；owner 必须保留 TENANT_ADMIN；不得移除最后一名租户管理员角色；递增成员授权版本 | `VERSION_CONFLICT`、`OWNER_PROTECTED`、`LAST_TENANT_ADMIN`、`ROLE_DISABLED` |
| `POST /tenant/memberships/{membershipId}/status` | `tenant:member:status` | body `{status:'ACTIVE'|'DISABLED'|'CLOSED',version,reason?}`；按 G1-05 §4；owner/最后管理员保护；递增版本 | `VERSION_CONFLICT`、`OWNER_PROTECTED`、`LAST_TENANT_ADMIN`、`INVALID_STATE_TRANSITION` |
| `POST /tenant/memberships/{membershipId}/quit` | 本人（无需治理权限码） | body `{version}`；仅本人、非 owner；ACTIVE/DISABLED→QUIT；递增版本；返回 204 | `MEMBERSHIP_OWNER_REQUIRED`、`OWNER_PROTECTED`、`VERSION_CONFLICT`、`INVALID_STATE_TRANSITION` |
| `GET /tenant/role` | `tenant:role:read` | query `keyword,status,pageNum,pageSize`；返回 `{roleId,roleCode,roleName,dataScopeType,isSystem,status,version,memberCount}` | `PERMISSION_DENIED` |
| `GET /tenant/role/{roleId}` | `tenant:role:read` | 详情含 `permissionCodes[]`、`dataScopeType`、`isSystem`、`status`、`version`；跨租户 404 | `RESOURCE_NOT_FOUND` |
| `POST /tenant/role` | `tenant:role:create` | body `{roleName,dataScopeType:'ASSIGNED_MERCHANT'|'ASSIGNED_STORE',permissionCodes[],remark?}`；仅自定义角色；权限码须来自本租户可授予集合且非 `tenant:*`；创建 ACTIVE、version=0；返回 201 | `VALIDATION_FAILED`、`PERMISSION_NOT_GRANTABLE`、`ROLE_QUOTA_EXCEEDED`(>50)、`DUPLICATE_ROLE_NAME` |
| `PUT /tenant/role/{roleId}` | `tenant:role:update` | body `{roleName,permissionCodes[],remark?,version}`；不改 `roleCode/dataScopeType`；系统角色返回 `SYSTEM_ROLE_IMMUTABLE`；变更影响成员的授权版本 | `VERSION_CONFLICT`、`SYSTEM_ROLE_IMMUTABLE`、`PERMISSION_NOT_GRANTABLE` |
| `POST /tenant/role/{roleId}/status` | `tenant:role:status` | body `{status:'ACTIVE'|'DISABLED',version,reason?}`；系统角色不可停用；有 ACTIVE 成员占用停用返回 `ROLE_IN_USE`；成功后增量影响成员版本 | `ROLE_IN_USE`、`SYSTEM_ROLE_IMMUTABLE`、`VERSION_CONFLICT` |

`GET /tenant/memberships` 的可见范围：拥有 `tenant:member:read` 且 TENANT_ADMIN 模板可看全量；商户/门店管理员即使持 `tenant:member:read`（模板未授予）也不可见；如需在商户成员页查看候选人，使用商户/门店成员只读接口并仅返回当前范围。用户搜索候选账号接口不在 INIT-05 新增：创建成员使用平台已有用户 ID/账号选择能力（既有系统用户 API），不作为本增量范围。

## 4. 商户接口（复用 API V1.0 路径）

商户管理以租户管理员/被授权成员调用，路径沿用 `/api/admin/v1/merchants`，不新增第二套商户资源路径。同租户允许商户重名（仅 `merchantNo` 全局唯一，资源按 `merchantId` 定位，不做名称唯一性限制）。

| 方法/路径 | 权限 | 请求/响应要点 | 主要错误 |
| --- | --- | --- | --- |
| `GET /api/admin/v1/merchants` | `merchant:read` | query `keyword,status,pageNum,pageSize`；仅返回数据范围内商户；字段 `{id,merchantNo,merchantName,merchantStatus,isDefault,settlementMode,commissionRate,cityCode,address,contactName,version}` | — |
| `POST /api/admin/v1/merchants` | `merchant:create` | body `{requestKey,merchantName,contactName,contactPhone,cityCode,address,settlementMode?:'PLATFORM'|'MERCHANT',commissionRate?:0..1,remark?}`；创建 `PENDING`、`isDefault=false`；`settlementMode` 默认 PLATFORM、`commissionRate` 默认 0；tenant 必须 ACTIVE；返回 201 | `IDEMPOTENCY_CONFLICT`、`INVALID_STATE_TRANSITION`、`CITY_NOT_AVAILABLE`、`VALIDATION_FAILED` |
| `GET /api/admin/v1/merchants/{merchantId}` | `merchant:read` | 商户详情（范围校验） | `RESOURCE_NOT_FOUND`、`DATA_SCOPE_DENIED` |
| `PUT /api/admin/v1/merchants/{merchantId}` | `merchant:update` | body `{merchantName,contactName,contactPhone,cityCode,address,remark?,version}`；不得改 `merchantNo/isDefault/status/settlementMode/commissionRate`（结算模式与费率属后续审批范围） | `VERSION_CONFLICT`、`FIELD_IMMUTABLE`、`CITY_NOT_AVAILABLE` |
| `POST /api/admin/v1/merchants/{merchantId}/status` | `merchant:status` | body `{status:'ACTIVE'|'SUSPENDED'|'CLOSED',version,reason?}`；按 G1-05 §6；CLOSED 级联关闭门店；返回最新摘要 | `VERSION_CONFLICT`、`INVALID_STATE_TRANSITION`、`DEFAULT_MERCHANT_PROTECTED`(默认商户仅允许平台合规下线，INIT-05 普通接口禁止停用/关闭) |
| `POST /api/admin/v1/merchants/{merchantId}/enable` | `merchant:status` | API V1.0 兼容别名：等价 `/status` 目标 `ACTIVE`（仅 PENDING/SUSPENDED 可转）；body `{version}`；UI 不再使用 | 同上 |
| `POST /api/admin/v1/merchants/{merchantId}/disable` | `merchant:status` | API V1.0 兼容别名：等价 `/status` 目标 `SUSPENDED`（仅 ACTIVE 可转）；body `{version}`；UI 不再使用 | 同上 |
| `GET /api/admin/v1/merchants/{merchantId}/stores` | `merchant:read` | API V1.0 已有只读列表；query 分页/status/keyword；范围校验；不返回跨商户门店 | `DATA_SCOPE_DENIED` |
| `GET /api/admin/v1/merchants/{merchantId}/members` | `merchant:member:read` | 返回本商户范围成员关系 `{userId,username,employeeNo,employeeName,employeeStatus}`；仅当前商户 | `DATA_SCOPE_DENIED` |
| `POST /api/admin/v1/merchants/{merchantId}/members` | `merchant:member:manage` | body `{userId,employeeNo?,employeeName?}`；目标用户须为本租户 ACTIVE 成员且拥有启用 ASSIGNED_MERCHANT 或 ALL_MERCHANT 角色；写入/恢复 `ht_merchant_user` ACTIVE；已存在同值幂等返回 200；递增租户授权版本 | `MEMBER_NOT_ACTIVE`、`MEMBER_SCOPE_ROLE_MISMATCH`、`DATA_SCOPE_DENIED` |
| `DELETE /api/admin/v1/merchants/{merchantId}/members/{userId}` | `merchant:member:manage` | 删除本商户商户关系及该商户下该用户的门店关系（关系行删除，不删账号/商户/门店）；幂等 204；递增租户授权版本 | `DATA_SCOPE_DENIED` |

默认商户保护：`isDefault=true` 不得通过普通接口关闭/停用、不得撤销唯一默认标志；其创建/激活只由初始化事件链路产生。若租户 CLOSED 由平台级联关闭默认商户，用户需查看历史可读。默认商户成员/门店由租户管理员在范围内正常配置。

## 5. 门店与经营配置接口（复用 API V1.0 路径）

| 方法/路径 | 权限 | 请求/响应要点 | 主要错误 |
| --- | --- | --- | --- |
| `GET /api/merchant/v1/stores` | `store:read` | query `merchantId?,keyword,status,pageNum,pageSize`；按范围收窄；返回 `{id,storeNo,merchantId,storeName,storeStatus,cityCode,address,contactName,version}` | — |
| `POST /api/merchant/v1/stores` | `store:create` | body `{requestKey,merchantId,storeName,storeType,contactName,contactPhone,cityCode,address,longitude?,latitude?,remark?}`；`storeType` 仅 `STANDARD`（标准店，默认）/`FLAGSHIP`（旗舰店）/`BUDGET`（经济型），未知值 `VALIDATION_FAILED`；商户必须 ACTIVE；创建 `PENDING`；城市必须启用；返回 201 | `IDEMPOTENCY_CONFLICT`、`MERCHANT_NOT_ACTIVE`、`CITY_NOT_AVAILABLE`、`DATA_SCOPE_DENIED`、`VALIDATION_FAILED` |
| `GET /api/merchant/v1/stores/{storeId}` | `store:read` | 详情（范围校验；可显示 SUSPENDED/CLOSED 历史） | `RESOURCE_NOT_FOUND`、`DATA_SCOPE_DENIED` |
| `PUT /api/merchant/v1/stores/{storeId}` | `store:update` | body `{storeName,storeType,contactName,contactPhone,cityCode,address,longitude?,latitude?,remark?,version}`；`storeType` 仅 `STANDARD/FLAGSHIP/BUDGET`，未知值 `VALIDATION_FAILED`；不得改 `storeNo/merchantId/status`；商户须 ACTIVE | `VERSION_CONFLICT`、`FIELD_IMMUTABLE`、`CITY_NOT_AVAILABLE`、`DATA_SCOPE_DENIED`、`VALIDATION_FAILED` |
| `POST /api/merchant/v1/stores/{storeId}/status` | `store:status` | body `{status:'ACTIVE'|'SUSPENDED'|'CLOSED',version,reason?}`；按 G1-05 §6；递增授权版本 | `VERSION_CONFLICT`、`INVALID_STATE_TRANSITION`、`MERCHANT_NOT_ACTIVE` |
| `GET /api/merchant/v1/stores/{storeId}/business-config` | `store:config:read` | 返回 `{storeId,standardCheckinTime,standardCheckoutTime,confirmMode,confirmTimeoutMinutes,hourlyEnabled,longRentEnabled,oversellEnabled,oversellLimit,version}` | `RESOURCE_NOT_FOUND` |
| `PUT /api/merchant/v1/stores/{storeId}/business-config` | `store:config:update` | body `{standardCheckinTime,standardCheckoutTime,confirmMode,confirmTimeoutMinutes,hourlyEnabled,longRentEnabled,oversellEnabled,oversellLimit,version?}`；不存在时创建初始 version=0（body 不传 version）；存在时必传当前 version 并 CAS+1，缺失返回 400 `VALIDATION_FAILED`；`standardCheckinTime/standardCheckoutTime` 为 `HH:mm`，`confirmTimeoutMinutes` 1–1440，`confirmMode` AUTO/MANUAL；`oversellLimit` 0–9999 且仅启用超售时可 >0；门店须 ACTIVE（`STORE_NOT_ACTIVE`） | `VERSION_CONFLICT`、`VALIDATION_FAILED`、`STORE_NOT_ACTIVE` |
| `GET /api/merchant/v1/stores/{storeId}/members` | `store:member:read` | 返回 `{userId,username,employeeNo,employeeName,permissionType}`；仅本门店 | `DATA_SCOPE_DENIED` |
| `POST /api/merchant/v1/stores/{storeId}/members` | `store:member:manage` | body `{userId,permissionType:'NORMAL'|'MANAGER',employeeNo?,employeeName?}`；目标用户为本租户 ACTIVE 成员且拥有启用 ASSIGNED_STORE 或 ALL_MERCHANT 角色；写 `ht_store_user`（同 key 幂等覆盖 permissionType）；递增租户授权版本 | `MEMBER_NOT_ACTIVE`、`MEMBER_SCOPE_ROLE_MISMATCH`、`DATA_SCOPE_DENIED` |
| `DELETE /api/merchant/v1/stores/{storeId}/members/{userId}` | `store:member:manage` | 删除本门店成员关系；幂等 204；递增租户授权版本 | `DATA_SCOPE_DENIED` |

门店状态动作由 `store:status` 权限执行；门店管理员模板不含 `store:status`（启停/关闭由商户管理员或租户管理员执行），与 G1-02 一致。经营配置修改允许 STORE_ADMIN。`API V1.0 /api/merchant/v1/profile` 继续作为商户资料只读入口保留，不扩展结算字段。

## 6. 认证接口与内部接口

- `POST /auth/tenant/switch`：沿用 V1.0 请求/响应与旧 token 撤销语义；租户必须 ACTIVE，SINGLE 初始化未成功（tenant_status 仍 PENDING）不可切换；GROUP 未启用不可切换；无启用角色/有效范围失败关闭；成员禁用的 token 因版本不匹配失效，不允许切换到该成员关系。
- `GET /internal/membership/user/{userId}`、`GET /internal/merchant-scope/user/{userId}`、`GET /internal/tenant/{tenantId}/membership/{membershipId}/role` 等现有 SERVICE 接口保留；返回 `membershipStatus/roles/dataScope/version`；跨租户参数不符校验失败。
- `GET /internal/outbox/failed`、`POST /internal/outbox/{id}/replay` 沿用，仅 SERVICE；replay 记录审计/运维日志。新增城市查询见 §2.1。
- 错误码补充：`TENANT_INIT_NOT_READY`(409)、`TENANT_INIT_IN_PROGRESS`(409)、`INIT_NOT_RETRYABLE`(409)、`TENANT_CLOSED`(409)、`OWNER_PROTECTED`(409)、`LAST_TENANT_ADMIN`(409)、`ROLE_IN_USE`(409)、`ROLE_DISABLED`(409)、`SYSTEM_ROLE_IMMUTABLE`(409)、`MEMBER_NOT_ACTIVE`(409)、`MEMBER_SCOPE_ROLE_MISMATCH`(409)、`DUPLICATE_MEMBERSHIP`(409)、`DEFAULT_MERCHANT_PROTECTED`(409)、`MERCHANT_NOT_ACTIVE`(409)、`STORE_NOT_ACTIVE`(409)、`CITY_NOT_AVAILABLE`(409)、`OWNER_NOT_FOUND`(404)、`OWNER_ALREADY_IN_TENANT`(409)、`USER_DISABLED`(409)、`PERMISSION_NOT_GRANTABLE`(403)、`ROLE_QUOTA_EXCEEDED`(409)、`DUPLICATE_ROLE_NAME`(409)、`DUPLICATE_CITY_CODE`(409)、`CITY_CODE_IMMUTABLE`(409)、`FIELD_IMMUTABLE`(409)、`TENANT_TYPE_IMMUTABLE`(409)。

## 7. 相对 API V1.0 的增量与兼容

1. 新增 `/platform/configs`、`/platform/cities` 与租户初始化/重试/状态接口；新增 `/tenant/memberships`、`/tenant/role` 写接口；商户/门店新增 `/status`、成员范围接口和门店经营配置 CAS 语义。
2. 已批准路径 `/api/admin/v1/merchants/**`、`/api/merchant/v1/stores/**` 保持为唯一商户/门店资源路径；`/platform/tenants`、`/tenant/role` 与现有代码前缀一致；不新增第二套 `/merchant/merchants` 或 `/store/stores`。
3. `enable`/`disable` 作为 `/status` 的兼容别名保留，标记弃用但不移除；新建/列表/详情按租户数据范围过滤，权限码从通用 admin 权限细化为 G1-02 权限码，升级时同步菜单/API 权限种子。
4. 对 API V1.0 已有字段只增不改语义，新增必填字段（如 `version` 用于修改、`requestKey` 用于创建）在 V1.1 升级窗口内由前端同步；不存在破坏性字段重命名。
5. 商户结算方式/费率、`/api/merchant/v1/profile` 扩展、订单/房型/库存等非 INIT-05 契约不在本文范围。

## 8. 验收映射

- B5-002：平台配置与城市接口；B5-003/B5-004：租户生命周期、集团开通与管理员成员/角色；B5-005：商户/门店唯一归属与成员入口；B5-006：单体默认租户/商户初始化、重试与恢复。
- B5-007/B5-010/B5-011/B5-012/B5-013：多租户成员/角色独立、角色—权限—范围、切换重验、跨租户与跨组织拒绝；B5-008/B5-009：商户/门店创建、查询、修改、启停、配置、成员与范围。
- B5-014：停用/关闭保留、无物理删除与受保护操作；B5-015：接口成功/拒绝审计与脱敏；B5-016：管理端页面所调用的接口契约；B5-017：初始化事件/幂等/超时/恢复相关接口语义。
- T5-01～T5-18 的接口断言、权限矩阵与契约测试在本文件冻结后按 G1-08 设计；API 变更须走变更单并重评 G1。
