# INIT-03 T3-01 构建、测试与打包

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2.1（三条 Maven 命令、32 模块、单测 100%）
- 结论：**PASS（validate / clean package / test 三条命令均 BUILD SUCCESS；185 个测试全部通过）**

## 命令与结果

| 命令 | 结果 | 证据 |
|---|---|---|
| `mvn -B -f backend/pom.xml validate` | BUILD SUCCESS | `validate.log`（历史快照）、`s3-09-validate.log`（最新） |
| `mvn -B -f backend/pom.xml clean package` | BUILD SUCCESS，含测试与 9 个酒店服务可执行 JAR | `clean-package.log`、`s3-09-clean-package.log`（最新） |
| `mvn -B -f backend/pom.xml test` | BUILD SUCCESS，32 模块，最新 185 tests（Failures 0 / Errors 0 / Skipped 0） | `unit-tests.log`、`mvn-clean-test-final.log`（历史 145）、`s3-09-test.log`（最新 185） |

S3-10 独立评审修复后，`validate` / `clean package` / `test` 三条独立命令分别重跑并 exit 0（按任务书 V1.2.1 §7.2.1），摘要见 `s3-09-commands-summary.txt`。

最新模块测试分布：core 89、redis 3、security 2、auth 34、gateway 12、platform 26、merchant 9、ops 10（合计 185）。历史 S3-09 快照为 145；后续评审修复新增 Guard/Interceptor 边界测试、审计/网关/认证/商户范围自动化测试。

clean package 的可执行 JAR 含 `ruoyi-auth`、`ruoyi-gateway`、`ruoyi-modules-system` 与 9 个酒店服务（platform/merchant/product/inventory/order/trade/member/message/ops）；日志同时产生 common/api 依赖 JAR。

## 证据文件

- `command.txt` — 三条命令清单。
- `s3-09-validate.log`、`s3-09-clean-package.log`、`s3-09-test.log` — 评审修复后的三条独立命令最新日志（185 tests）。
- `validate.log`、`unit-tests.log`、`mvn-clean-test-final.log`、`clean-package.log` — 早先快照（145 tests），保留为历史。
- `s3-09-commands-summary.txt` — 三条命令结果摘要。

## 限制

- 本地 Maven 运行在 Windows + Java 21.0.7 + Maven 3.9.9；CI（`.github/workflows/backend-ci.yml`）记录见 [T3-09 README](../INIT-03-T3-09/README.md)。S3-09 的 `f58e920` CI 已成功；评审修复提交 `1f9d653`（本地等价 `b502401`）的 push/PR CI `52445794275`/`52445799221` 均成功，后续仅文档收尾提交以 PR #7 Checks 为准。
- 骨架服务无业务接口与自动化测试；185 个测试覆盖现有上下文/平台/商户/认证/网关/审计与通用模块。
