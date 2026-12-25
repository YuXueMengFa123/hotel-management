# INIT-02 基线冻结记录

| 属性 | 内容 |
|---|---|
| 基线名称 | INIT-02 基础工程与服务骨架 |
| 冻结日期 | 2026-12-25 |
| 冻结依据 | 用户 2026-12-25 指令「冻结 INIT-02 基线，以 GitHub 最新提交作为后续开发起点」 |
| 冻结提交（后续开发起点） | `395419a61c477fa1579659b8f856db98edcd7dc6`（GitHub `main`，PR #1 合并提交） |
| 冻结标签 | `INIT-02-baseline`（附注标签，指向 `395419a`） |
| 前一基线 | `e5f2031a986d0b710b035cd21c0076a43cebe9d7`（交付包归档） |
| 分支策略依据 | 工程基线说明书 V1.1 §4.2：受保护主干 + 短生命周期功能分支 |
| 状态 | 已冻结；提交记录与验收证据保留在 Git 与交付资料中 |

## 1. 提交记录链（不改写、不压缩历史）

| 顺序 | Git commit | 时间（+08:00） | 类型 | 说明 |
|---:|---|---|---|---|
| 1 | `e5f2031a986d0b710b035cd21c0076a43cebe9d7` | 2026-12-25 10:22:22 | 基线 | `docs: archive project deliverables 2026-12-25`，资料交付包归档 |
| 2 | `2b494fb5439510b9c5e8673e6a898da3444828f7` | 2026-12-25 12:07:04 | 功能提交 | `feat(INIT-02): 落地九个服务启动骨架与基础配置`，父提交 `e5f2031`，30 文件 / 549 行新增 |
| 3 | `395419a61c477fa1579659b8f856db98edcd7dc6` | 2026-12-25 13:02:17 | 合并提交 | `Merge pull request #1 from YuXueMengFa123/feature/INIT-02-service-skeleton`，父提交 `e5f2031` + `2b494fb` |

分支：`main` = `395419a`，`feature/INIT-02-service-skeleton` = `2b494fb`（GitHub 均已存在）；`origin/HEAD` 指向 `origin/main`。

## 2. 冻结的工程内容

- 根工程：`backend/pom.xml` 聚合 `hotel-services`，Reactor 共 32 个模块，Java 编译目标 17，Spring Boot 3.5.16 / Spring Cloud 2025.0.3 / Spring Cloud Alibaba 2025.0.0.0 版本未变更。
- 聚合模块：`backend/hotel-services/pom.xml`（`packaging=pom`，版本 `1.0.0-SNAPSHOT`），统一声明无版本号的 `spring-boot-starter-web` 与 `spring-boot-maven-plugin`（版本由根 POM 管理）。
- 九个服务模块：各有 `pom.xml`、`@SpringBootApplication` 启动类、`bootstrap.yml`，服务名与端口按冻结映射一一对应。

| 服务 | artifactId / 服务名 | 启动类 | 端口 |
|---|---|---|---:|
| 平台 | `hotel-platform` | `HotelPlatformApplication` | 9301 |
| 商户 | `hotel-merchant` | `HotelMerchantApplication` | 9302 |
| 产品 | `hotel-product` | `HotelProductApplication` | 9303 |
| 库存 | `hotel-inventory` | `HotelInventoryApplication` | 9304 |
| 订单 | `hotel-order` | `HotelOrderApplication` | 9305 |
| 交易 | `hotel-trade` | `HotelTradeApplication` | 9306 |
| 会员 | `hotel-member` | `HotelMemberApplication` | 9307 |
| 消息 | `hotel-message` | `HotelMessageApplication` | 9308 |
| 运营 | `hotel-ops` | `HotelOpsApplication` | 9309 |

本期仅骨架：无业务接口、数据库访问、认证、TenantContext、权限与数据隔离（属 INIT-03 及后续）。

## 3. 保留的验收证据

| 证据 | 位置/内容 | 结论 |
|---|---|---|
| 第二批自测报告 | `docs/engineering/INIT-02-第二批自测报告.md`（已随 `2b494fb` 入库） | B2-001 至 B2-010 逐项自测通过 |
| 构建证据 | 报告中 Maven validate 与 clean package 摘要 | 32 模块 Reactor 全部 SUCCESS；`spring-boot:3.5.16:repackage` 对九个服务执行成功 |
| 制品证据 | 报告中九个 JAR 路径清单与 MANIFEST 检查 | 九个可执行 JAR 均生成，`Start-Class` 正确 |
| 运行证据 | 报告中九服务启动/停止结果与日志样例 | 逐个独立启动，运行时服务名 `[hotel-xxx]`、`Tomcat started on port 930X` 与规划一致，`GET /` 返回 HTTP 404，JMX `shutdown()` 退出码 0、端口释放 |
| Git 范围证据 | 报告 §6 及 `git diff --check` | 无越界修改、无构建产物或密钥入库 |
| 任务书与验收口径 | 交付包 `02_实施任务书与验收/INIT-02_第二批实施任务书_V1.0.md` | B2-001—B2-010 硬性验收项清单 |

证据以 Git 提交和上述文档形式保留，不改写为事后结论。INIT-02 第二批任务书 §10 要求的「项目负责人明确判定」未形成独立签字文件；本次冻结以用户指令与可核验自测/合并事实为依据，不虚构评审签字或 CI 记录。

## 4. 后续开发起点与分支纪律

1. 后续所有开发分支以 `395419a`（标签 `INIT-02-baseline`）为起点，或从已同步该提交的 `main` 切出短生命周期 `feature/<需求或任务号>-<简述>` 分支。
2. `main` 为可发布基线，禁止直接推送；`develop` 仅接收通过 CI 和代码评审的合并请求。
3. 提交信息包含任务/缺陷编号与变更意图；合并请求说明影响模块、接口/数据库变更、测试证据、配置变化与回滚方式。
4. 禁止提交个人临时调试代码、密钥、真实客户数据和构建产物。

## 5. 冻结时已知状态与遗留项

| 项 | 状态 |
|---|---|
| `develop` 分支 | 仍为 `e5f2031`，落后 `main` 两个提交；应按 §4.2 通过 CI + 评审的 MR 同步，不得直接推送 |
| CI 配置 | 仓库尚无 `.github/workflows` 或其他 CI 流水线文件（PRE-008 待执行） |
| 工程基线说明书 V1.1 | 交付包标注「待评审批准」；本次仅更新实施状态记录，不自动标记为已批准 |
| 批准基线缺件 | 各基线均已评审通过（含 DB V1.3、HLD V1.1），但部分已批准文件尚未归集至执行交付包，见 `06_待补齐的批准基线文件/缺件清单.md`；批准状态与执行者可访问性是两个独立问题，须在 S3-02A 核验版本、批准记录及 SHA256 |
| 待推进 | INIT-03 租户上下文与隔离专项，依据本次编制的《INIT-03 实施任务书 V1.0》 |
