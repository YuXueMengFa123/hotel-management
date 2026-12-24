# hotel-management

多商户酒店管理与预订平台。当前目录为 INIT-01 仓库初始化骨架，不包含酒店业务实现。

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

## 初始化状态

见 `docs/engineering/INIT-01-仓库初始化记录.md`。当前骨架不代表远程 GitHub 仓库已被写入，也不代表构建、启动或数据库部署已验证。
