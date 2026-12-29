# INIT-03 T3-01 构建、测试与打包

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2.1（三条 Maven 命令、32 模块、单测 100%）
- 结论：**PASS（validate / clean test / clean package 三条命令均 BUILD SUCCESS；145 个测试全部通过）**

## 命令与结果

| 命令 | 结果 | 证据 |
|---|---|---|
| `mvn -B -f backend/pom.xml validate` | BUILD SUCCESS | `validate.log` |
| `mvn -B -f backend/pom.xml clean test` | BUILD SUCCESS，32 模块，145 tests（Failures 0 / Errors 0 / Skipped 0） | `unit-tests.log`、`mvn-clean-test-final.log` |
| `mvn -B -f backend/pom.xml clean package` | BUILD SUCCESS，含测试与 9 个酒店服务可执行 JAR | `clean-package.log` |
| S3-09 依赖治理后独立重跑（按任务书 V1.2.1 §7.2.1） | `validate` / `clean package` / `test` 三条命令分别 exit 0、BUILD SUCCESS；145 tests、0 failures/errors/skipped；9 个酒店服务 JAR | `s3-09-commands-summary.txt`、`s3-09-validate.log`、`s3-09-clean-package.log`、`s3-09-test.log` |

模块测试分布：core 76、redis 3、security 2、auth 27、gateway 12、platform 20、merchant 5（合计 145）。

clean package 的可执行 JAR 含 `ruoyi-auth`、`ruoyi-gateway`、`ruoyi-modules-system` 与 9 个酒店服务（platform/merchant/product/inventory/order/trade/member/message/ops）；日志同时产生 common/api 依赖 JAR。

## 证据文件

- `command.txt` — 三条命令清单。
- `validate.log`、`unit-tests.log`、`mvn-clean-test-final.log`、`clean-package.log` — 原始 Maven 输出；`mvn-clean-test-final.log` 是提交前最终复跑（同样 145 tests、0 failures）。

## 限制

- 本地 Maven 运行在 Windows + Java 21.0.7 + Maven 3.9.9；CI（`.github/workflows/backend-ci.yml`）单独保留运行记录，S3-08 本轮未重新触发远端 CI。
- 骨架服务无业务接口与自动化测试；测试 145 个覆盖现有上下文/平台/商户/认证/网关与通用模块。
