# INIT-03 T3-07 角色与数据范围矩阵

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.1、§7.4（T3-07）
- 结论：**PASS（本地合成数据运行时矩阵 23/23；详细原始输出见 runtime-matrix.txt）**

## 夹具

- 租户 1001 星河酒店集团：角色 3001 `TENANT_ADMIN`（ALL_MERCHANT）、3004 `TENANT_MEMBER`（ASSIGNED_STORE）；成员 2001（admin，role 3001）、2004（ry，role 3004）。
- 租户 1002 云栖单体酒店：角色 3002 `TENANT_ADMIN`（ASSIGNED_MERCHANT）；成员 2002（admin，role 3002）、2005（ry，DISABLED，role 3002）。
- 租户 1003 滨海度假酒店：角色 3003 `TENANT_ADMIN`（ASSIGNED_STORE）；成员 2003（ry，role 3003）。
- 商户/门店：1001→商户 5001/5002、门店 6001/6002；1002→商户 5003/5004、门店 6003/6004；1003→商户 5005/5006、门店 6005/6006。
- 数据范围绑定：`ht_merchant_user` 7001（1001/5001/user2）、7002（1002/5003/user1）、7003（1002/5004/user2）；`ht_store_user` 8001（1001/5001/6001/user2）、8002（1003/5005/6005/user2）、8003（1002/5004/6004/user2）。
- 无成员用户：`t3_nomember` (user 9001)。

## 执行

```powershell
# 夹具脚本：database/verify/INIT-03-T3-fixture-reset.sql、INIT-03-T3-fixtures.sql
# 本地网关 18080 登录/切换/getInfo/角色只读接口断言；记录保存为 runtime-matrix.txt
# 四类误用检查见 misuse-checklist.txt
```

## 运行时矩阵（23 项，failCount=0）

| 场景 | 期望/实测 |
|---|---|
| admin@1001/2001 | 200；scope=ALL_MERCHANT，merchants=[], stores=[]；tenantRoles=[TENANT_ADMIN] |
| admin@1002/2002 | 200；scope=ASSIGNED_MERCHANT，merchants=[5003]，stores=[] |
| ry@1003/2003 | 200；scope=ASSIGNED_STORE，merchants=[5005]，stores=[6005] |
| ry@1001/2004 | 200；scope=ASSIGNED_STORE，merchants=[5001]，stores=[6001]；tenantRoles=[TENANT_MEMBER] |
| ry 选 1002/2002（别的用户的成员） | 403“所选租户或成员关系无效” |
| ry 选 1002/2005（DISABLED） | 403 |
| admin 选 1001/2004（别的用户的成员） | 403 |
| ry 选 1002/2999（不存在） | 403 |
| ry 选 9999/2003（租户不存在） | 403 |
| admin 无选择（有多成员） | 200；租户为空，available=[1001,1002] |
| ry 无选择（两个有效成员） | 200；租户为空，available=[1003,1001] |
| t3_nomember 无选择（无成员） | 200；租户为空，available=[] |
| admin@1001 查角色 3001 / 3002 | 3001 返回 200；3002 返回 404 |
| ry@1003 查角色 3003 / 3001 | 3003 返回 200；3001 返回 404 |
| admin@1002 查角色 3002 / 3001 | 3002 返回 200；3001 返回 404 |
| ry 1003/2003→1001/2004 切换 | 200；新范围 merchants=[5001]/stores=[6001]；旧 Token 401 |
| ry 1003/2003→1002/2002 切换 | 403；旧 Token 仍 200 |
| ry 1003/2003→1002/2005 切换 | 403；旧 Token 仍 200 |
| admin 1001/2001→1001/2004 切换 | 403；旧 Token 仍 200 |
| 用户上下文调用 SERVICE-only 状态接口 | 业务码 403“仅允许服务身份调用” |

原始输出共 23 行，最后一行 `RESULT failCount=0`。

- 四类误用：hotel-services、auth、gateway、core 主代码对 `sys_dept` / `DataScopeAspect` / `sys_role` / `v-hasPermi` **0 命中**；`frontend/src` 95 处都是既有若依系统管理页面的菜单按钮权限，租户 `tenantRoles/tenantPermissions` 未用于前端本地授权判断。
- `availableTenants` 每项仅含租户/成员标识与名称，当前选中租户的范围在 `LoginUser`/`getInfo` 计算（S3-06 记录 §1.4 既定口径）。
- 数据范围由 `hotel-auth -> hotel-merchant` 的 SERVICE 上下文接口解析；不通过跨库直读 `hotel_merchant` 获得。

## 证据文件

- `runtime-matrix.txt` — 23 个运行时场景原始断言。
- `misuse-checklist.txt` — 四类误用检索与边界说明。
- 夹具：`database/verify/INIT-03-T3-fixture-reset.sql`、`database/verify/INIT-03-T3-fixtures.sql`。
- 自动化：`TenantSessionServiceTest`、`TenantMerchantScopeClientTest`、`MerchantScopeRepositoryTest`、`MerchantScopeControllerTest`（见 [T3-01 unit-tests.log](../INIT-03-T3-01/unit-tests.log) 与 [T3-08 unit-tests.log](../INIT-03-T3-08/unit-tests.log)）。

## 限制

- 本地合成数据、本地临时密钥；未覆盖真实业务状态（例如员工离职后的历史数据保留/清理规则）。
- `ASSIGNED_STORE` 返回关联门店所属商户集合与门店集合；`ASSIGNED_MERCHANT` 返回 `ht_merchant_user` 中 ACTIVE 的商户。
- 若未来新增角色范围字段或新表，需更新本矩阵与 resolver。
