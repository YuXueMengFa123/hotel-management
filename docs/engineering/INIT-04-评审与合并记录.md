# INIT-04 评审与合并记录

- 日期：2026-12-29
- 分支：`feature/init-04-infrastructure-base`
- 目标分支：`develop`（基线 `04e1036`）
- 状态：已提交、已创建 PR、代码提交 CI 通过、待独立评审与负责人验收

## 1. 合并请求

- PR：[#10](https://github.com/YuXueMengFa123/hotel-management/pull/10)（提交 `b6bbdaf`）
- 关联任务：INIT-04（S4-01—S4-14 / B4-001—B4-018）
- 评审通过前不合并；最终由项目负责人确认。

## 2. 五要素

1. **影响模块**：`ruoyi-common-core`、`ruoyi-common-redis`、`hotel-platform`、`hotel-ops`、`hotel-services` 父 POM 及 9 个酒店服务 bootstrap；部署编排/Nacos 配置/MySQL 初始化脚本；未新增 Maven 模块、未改 9 个服务端口。
2. **接口/数据库变更**：无业务 API 契约变更；未修改业务表结构；新增数据库账号初始化脚本与 Nacos 9 服务配置文件；审计表可空迁移沿用 INIT-03。
3. **测试证据**：`mvn clean package` 203 tests 通过、九服务健康、DB 最小权限、fresh-volume 初始化/重复启动、OSV 相对 `e056b33` 新增 HIGH/CRITICAL=0、密钥扫描通过。
4. **配置变化**：服务专用 DB 账号与非敏感配置集中；Nacos 鉴权继续关闭（本地残余风险，生产前必须开启）；Outbox/MQ/Redis 新属性均有默认值。
5. **回滚方式**：回退本次代码提交；回退 Nacos/Compose 配置；专用账号可移除或临时切回既有账号；不删除业务卷/不修改表结构。

## 3. CI 与评审记录

- 本地验证：已完成（见测试与安全报告）。
- CI：代码提交 `b6bbdaf` 的 pull_request run `52485375936` 与 push run `52485327060` 均 completed / success。后续仅文档更新提交以 PR #10 最新 checks 为准。
- 独立评审：待评审；已知边界（Nacos 鉴权关闭、六骨架服务 T3-06 后补、DLQ 人工处置）需评审确认。
- 合并：未合并；待 CI + 独立评审 + 项目负责人确认。
