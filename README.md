# hotel-management

多商户酒店管理与预订平台。当前处于 INIT-03 实施阶段（S3-03 编码与 T3-02 本地自测完成，待负责人验收；S3-04/S3-05 实现与本地自测完成，待负责人验收；S3-06 实现与本地自测完成，待独立评审与负责人验收），尚未实现酒店业务功能。

## 目录约定

- `backend/`：后端工程。导入经核验的 RuoYi-Cloud Spring Boot 3 上游快照后，在此目录维护。
- `frontend/`：前端工程。导入经核验的 RuoYi-Cloud-Vue3-TypeScript 上游快照后，在此目录维护。
- `deploy/`：各环境部署配置；严禁提交密钥、Token 和生产凭据。
- `database/baseline/`：已批准的 DB V1.3 全量部署基线。
- `database/migrations/`：后续经评审的增量迁移脚本。
- `database/verify/`：结构、索引和初始化数据核验脚本。
- `docs/baselines/`：已批准并冻结的设计基线。
- `docs/engineering/`：工程初始化、环境和服务清单。
- `docs/decisions/`：经批准的技术决策记录。
- `docs/runbooks/`：本地启动、部署、备份和故障处置手册。

## 分支策略

- `main`：稳定基线，禁止直接推送。
- `develop`：集成分支。
- `feature/<module>-<item>`：功能分支。
- `fix/<module>-<item>`：缺陷修复分支。
- `release/<version>`：发布准备分支。
- `hotfix/<item>`：生产紧急修复分支。

## 业务服务边界（冻结）

`platform`、`merchant`、`product`、`inventory`、`order`、`trade`、`member`、`message`、`ops`。不新增独立 Tenant 微服务。服务与 Schema 对应关系以 HLD V1.1、DB V1.3 为准。

## 当前状态

INIT-01、INIT-02 已完成/冻结；INIT-03 多租户底座进行中（S3-03 上下文建立编码、单元测试与 T3-02 本地端到端自测完成，待项目负责人验收；S3-04/S3-05 实现与本地自测证据已补齐，待项目负责人验收；S3-06 认证集成、前端租户切换与 npm 锁文件实现及本地自测完成，待独立评审与负责人验收；S3-07—S3-10 未开始）。最新状态与下一步见 [INIT-03 实施状态与下一步-2026-12-28](docs/engineering/INIT-03-实施状态与下一步-2026-12-28.md)；S3-03 实现细节见 [S3-03 上下文建立实现与验证记录](docs/engineering/INIT-03-S3-03-上下文建立实现与验证记录.md)，本轮 S3-04/S3-05 见 [传播与清理实现记录](docs/engineering/INIT-03-S3-04-S3-05-传播与清理实现记录.md)，S3-06 见 [认证集成与前端租户切换实现记录](docs/engineering/INIT-03-S3-06-认证集成与前端租户切换实现记录.md) 与 [评审记录](docs/engineering/INIT-03-S3-06-评审记录.md)。

INIT-01 初始化历史见 [INIT-01-仓库初始化记录](docs/engineering/INIT-01-仓库初始化记录.md)。DB V1.3 已归集到 `database/baseline/` 并在本机空库执行；当前已验证网关、认证、系统、平台四个服务及前端的本地 Docker 运行链路，九服务端到端运行尚未完成验证。本地 Docker Desktop 运行栈见 [deploy/local/README.md](deploy/local/README.md)。
