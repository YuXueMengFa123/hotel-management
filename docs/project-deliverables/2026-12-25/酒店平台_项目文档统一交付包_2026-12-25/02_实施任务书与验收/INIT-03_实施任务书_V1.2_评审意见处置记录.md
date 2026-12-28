# INIT-03 实施任务书 V1.2 评审意见处置记录

| 属性 | 内容 |
|---|---|
| 评审对象 | `02_实施任务书与验收/INIT-03_实施任务书_V1.2_正式执行版.md` |
| 处置日期 | 2026-12-25 |
| 评审结论 | **修改后通过**；完成 4 项定向修订后冻结为唯一执行版本 |
| 处置结果 | 形成《INIT-03 实施任务书 V1.2.1（正式执行版）》，V1.2 及更早版本保留为历史归档 |
| 性质 | 文档评审处置与实施前条件核验记录，不是代码实施验收结果；签字栏留空待签 |

## 1. 逐章评审结果（沿用评审人结论，不再反复修改通过项）

| 模块 | 结论 | 处置 |
|---|---|---|
| §1 目标与范围、§2 九个服务及端口、§3 租户上下文与认证、§3.2 传播、§3.5 数据隔离、§4 依赖约束、§5 PROHIBIT-01—15 | 通过 | 除 §4.4 表述澄清外不改动 |
| §6 实施步骤 | 修正顺序 | S3-03A 与 S3-03 顺序调整 |
| §7 测试方法、§7.5 三层检查 | 通过 | T3-03 判定口径与 Header 名称来源同步 |
| §7.7 审计测试 | 修正字段规则 | 允许平台级/认证前事件空值 |
| §8 验收标准 | 同步修订 | B3-001、B3-003、B3-011 |
| §9 自测报告、§10 阶段完成定义 | 通过 | 不改动 |

## 2. 四项必须修正问题的处置

| 编号 | 问题 | V1.2.1 落点 | 状态 |
|---|---|---|---|
| C03-10 | S3-03 与 S3-03A 顺序颠倒（阻断项） | §6 表格顺序改为 S3-03A（设计评审，非编码任务）→ S3-03（按批准字段来源与协议编码）→ S3-04/S3-05；字段来源定义与步骤依赖同步改为 `S3-01 →（S3-02A ∥ S3-02B）→ S3-03A → S3-03 →（S3-04 ∥ S3-05）→ S3-06 → S3-07 → S3-08 → S3-09 → S3-10`；增加「S3-03A 未获批则 S3-03 及之后编码不得开始」 | 已修正 |
| C03-11 | 伪造 tenantId 判定口径不一致 | §7.2 增加统一判定口径：伪造信息不得影响可信租户上下文，网关清理或拒绝，清理后继续处理须使用认证后校验的租户 A、禁止切换为 B；B3-001 改为「伪造 tenantId 生效次数 0」而非拒绝率 100%；B3-003、T3-03、PROHIBIT-06 同步；测试 Header 名称来自 S3-03A 批准设计，`X-Tenant-Id` 仅作示例 | 已修正 |
| C03-12 | 审计字段未允许平台级/认证前特殊情况 | §7.7 字段规则表：`userId`（认证前允许空）、`tenantId`（平台级允许空）、`membershipId`（无有效 Membership 允许空）、`traceId`/操作类型/操作结果/时间（必须）；空值须注明原因或事件类型，不得填伪造值；T3-11、B3-011 改为「4 项必填 100% 齐全 + 可空字段按规则留空、伪造值 0」 | 已修正 |
| C03-13 | 批准基线缺件表述需与批准状态区分 | §4.4 明确 SRS/BPD/HLD/DB/API/UI/TEST 基线均已评审通过（DB V1.3、HLD V1.1 已确认通过），区分「批准状态」与「执行交付包归集/可访问性」；S3-02A 核验版本、批准记录及 SHA256，未归集但已批准的补齐执行者可访问文件，未取得完整内容的阻断依赖子项；不得把已批准文件描述为未批准 | 已修正 |

同步更新：§8 判定规则与三项 B3 标准、§6 步骤依赖/字段来源定义、§7.2 口径段、§7.7 规则表、§11 章节标题并新增 §11.2 修订说明。未改变 INIT-03 业务范围、九个服务、端口、技术架构与 DB V1.3，未增加任务书复杂度。

## 3. 实施前条件核验（不扩大任务书内容）

### 3.1 GitHub develop 与分支保护/CI

| 核验项 | 本次可核验结果 |
|---|---|
| `develop` 分支是否存在 | 存在，`e5f2031` |
| `main` 当前提交 | `48a6251`（PR #2 合并，含交付包与 V1.1 评审文档）；`develop` 落后 `main` |
| `main` 是否禁止直接推送、`develop` 是否要求 PR/MR | 需 GitHub 仓库设置侧核验，未认证 API 不可读取保护规则；**待 DevOps/项目负责人在 S3-02B 实际确认并留证** |
| CI 是否真正运行、未通过 CI 是否禁止合并 | 当前工作区 `git ls-files` 中无 `.github/workflows` 等 CI 配置；**PRE-008 未完成** |

结论：不能只提交一份 GitHub Actions YAML 就认定 PRE-008 完成；须在 S3-02B 提供保护分支规则、PR 要求、CI 实际运行日志与「未通过 CI 禁止合并」的配置/运行证据。`develop` 与 `main` 的差距需按 §4.2 由 MR 同步。

### 3.2 DB V1.3 的 65 张租户表白名单

使用正式批准的 `03_数据库基线_DB_V1.3/酒店平台_DB_V1.3_全量建表DDL.sql` 逐表核对，文件 SHA-256：`d52c82418c88836715662ad43b053b7a88af0c40b3bb4977160e2e3e4ed865a2`（与交付包 `SHA256SUMS.txt` 一致）。

- DDL 中含 `tenant_id` 的物理表共 78 张 = 65 张租户业务表 + 4 张租户模型表（`ht_tenant_membership`、`ht_tenant_role`、`ht_tenant_role_permission`、`ht_tenant_membership_role`）+ 9 张本地 `ht_event_outbox`。
- 65 张租户业务表即 §7.5 的租户表白名单基准；三张全局表 `ht_platform_config`、`ht_city`、`ht_room_facility` 与 `ht_message_template.tenant_id=0` 平台共享模板单独按白名单口径处理。
- 本清单由已批准 DDL 直接解析生成并附 SHA-256，不是执行者自行整理的未核验名单；S3-07/§7.5 提交白名单时应复用该核对方式与 DDL 摘要。

65 张租户业务表清单（按 DDL 出现顺序）：

```text
ht_merchant, ht_store, ht_store_business_config, ht_merchant_user, ht_store_user,
ht_room_type, ht_physical_room, ht_room_type_facility, ht_room_image, ht_room_price_rule,
ht_hourly_package, ht_hourly_price_rule, ht_long_rent_plan, ht_room_type_sale_config, ht_room_type_day_inventory,
ht_room_type_time_inventory, ht_inventory_lock, ht_inventory_lock_item, ht_inventory_change_log, ht_room_resource_lock,
ht_room_occupancy, ht_inventory_reconcile_record, ht_order, ht_order_item, ht_order_room,
ht_guest, ht_order_room_guest, ht_order_status_log, ht_order_cancel, ht_order_checkin,
ht_order_checkout, ht_order_room_change, ht_long_rent_order, ht_long_rent_bill, ht_long_rent_bill_detail,
ht_long_rent_renewal, ht_long_rent_termination, ht_payment_order, ht_payment_transaction, ht_refund_order,
ht_callback_record, ht_merchant_account, ht_account_ledger, ht_commission_rule, ht_commission_detail,
ht_settlement_order, ht_settlement_detail, ht_withdrawal_order, ht_trade_reconcile_record, ht_member,
ht_member_level, ht_member_level_rule, ht_coupon_template, ht_member_coupon, ht_coupon_receive_record,
ht_coupon_use_record, ht_order_discount_allocation, ht_message_template, ht_message_send_record, ht_message_subscription,
ht_message_consume_record, ht_message_task, ht_business_audit_log, ht_business_task, ht_data_export_record
```

## 4. 下一步

V1.2.1 冻结为唯一执行版本后，执行者应先做 **S3-01（基线与分支核验）** 与 **S3-02A / S3-02B（批准基线核验、CI 与保护分支落实）**，把每步代码、测试与证据交回；不得直接开始编写 `TenantContext`。S3-03A 设计说明获批后方可进入 S3-03 编码。

## 5. 评审签字栏

处置结论：□ 同意冻结 V1.2.1 并进入 S3-01/S3-02　□ 需进一步修订　□ 不同意

评审意见：________________________________________________

评审人：________________　项目负责人：________________　日期：________________
