# INIT-03 T3-02 登录、切换与 Token 声明边界

- 执行日期：2026-12-29（运行时证据复用 2026-12-28 的本地 Docker 栈）
- 依据：INIT-03 任务书 V1.2.1 §7.2、§7.4；S3-03A 上下文设计
- 结论：**PASS（S3-08 补充运行时复验；系统管理员 smoke 与本轮租户切换均通过）**

## 执行

```powershell
# 本地真实栈：admin 带 tenantId=1001&membershipId=2001 登录
# 验证 JWT payload 无 roles/permissions；切换 1002/2002；旧 Token 失效；无效切换拒绝
# 完整请求/响应记录见 runtime-auth-check.txt
```

## 结果

- `admin` 选 1001/2001 登录业务码 200；JWT payload 仅含租户/成员/用户/版本声明，不含 `roles`、`permissions` 集合。
- 切换到 1002/2002 成功；新 `/system/user/getInfo` 返回租户 1002、成员 2002、范围 `ASSIGNED_MERCHANT`、`scopeMerchantIds=[5003]`。
- 旧 Token 经网关访问 `/system/user/getInfo` 返回业务码 401 `登录状态已过期`；新 Token 返回 200。
- 无效目标 9999/9999 切换返回业务码 403，旧 Token 仍保持有效（失败不误伤当前会话）。
- 登录/切换响应与 `getInfo` 字段含义见 S3-06 记录 §2.3（历史运行时证据）。

## 证据文件

- `runtime-auth-check.txt` — 本轮登录/JWT 声明/切换/旧 Token/非法切换记录。
- 对应自动化用例：`TokenControllerTest`、`TenantSessionServiceTest`（见 [T3-08 unit-tests.log](../INIT-03-T3-08/unit-tests.log) 与 command.txt）。
- 系统管理 smoke 见 [T3-10 system-smoke.txt](../INIT-03-T3-10/system-smoke.txt)。

## 限制

- 本套件不证明前端所有缓存场景；前端整页 reload 与路由清理证据见 S3-06 记录 §2.3 与 T3-04。
- 运行时使用合成租户/成员数据与本地临时密钥；不是生产验证。
