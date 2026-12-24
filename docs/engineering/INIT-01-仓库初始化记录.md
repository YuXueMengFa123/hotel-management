# INIT-01 仓库初始化记录

| 项目 | 记录 |
|---|---|
| 仓库名称 | hotel-management |
| 远程地址 | https://github.com/YuXueMengFa123/hotel-management |
| 初始化范围 | 目录骨架、分支约定、上游快照来源登记 |
| 当前状态 | 本地初始化包已生成；远程连通、推送和分支保护待验证 |
| 业务实现 | 未开始 |

## 上游源码快照登记

以下 SHA-256 是当前取得 ZIP 文件的内容摘要，不是 Git commit SHA。

| 工程 | 上游仓库/分支 | 本地快照文件 | SHA-256 | Git commit |
|---|---|---|---|---|
| 后端 | https://gitee.com/y_project/RuoYi-Cloud / springboot3 | RuoYi-Cloud-springboot3.zip | `6b1c765f3568dd8c01b0c15103d66843d6f6e8533e35c7cde683c0d91a7c8116` | ZIP 不含 `.git`，待从远程核验 |
| 前端 | https://gitcode.com/yangzongzhuan/RuoYi-Cloud-Vue3 / typescript | RuoYi-Cloud-Vue3-typescript.zip | `2e2adfdb1cbe38e88ae27682864f1176d469467571a9d3d3bd30c0ab9f606b89` | ZIP 不含 `.git`，待从远程核验 |

## 静态检查结果（仅针对当前 ZIP 快照）

### 后端

- 根 POM 声明 Java 17。
- Spring Boot `3.5.16`。
- Spring Cloud `2025.0.3`。
- Spring Cloud Alibaba `2025.0.0.0`。
- 根 Maven 聚合模块：`ruoyi-auth`、`ruoyi-gateway`、`ruoyi-visual`、`ruoyi-modules`、`ruoyi-api`、`ruoyi-common`。
- 当前 ZIP 未包含 `.git`、`mvnw` 和 `.mvn/wrapper`。

### 前端

- `package.json` name/version：`ruoyi` / `3.6.9`。
- Vue `3.5.46`、Vite `6.4.6`、TypeScript `5.9.3`、Element Plus `2.14.4`、Pinia `3.0.4`。
- 当前 ZIP 未发现 `package-lock.json`、`pnpm-lock.yaml`、`yarn.lock`。
- `package.json` 未声明 `engines` 和 `packageManager`。
- 可见 scripts：`dev`、`build:prod`、`build:stage`、`preview`；未发现独立 lint/type-check script。

## 尚未执行/不得标记通过

1. GitHub 远程仓库连通性、默认分支、仓库是否为空及权限验证。
2. 上游 Git commit SHA、tag、许可证及最新依赖核验。
3. 后端 Maven 构建和各服务启动。
4. 前端依赖安装、lint/type-check/build。
5. 数据库、Redis、注册配置中心、MQ 连接验证。
6. 九个酒店业务服务骨架构建与启动。
7. CI、分支保护和跨租户专项测试。

## 当前环境限制

本次执行环境无法解析 `github.com`，因此 `git ls-remote` 未能完成；不能据此判断仓库不存在或权限不足。远程初始化和 push 必须在用户可访问 GitHub 的本地环境完成。
