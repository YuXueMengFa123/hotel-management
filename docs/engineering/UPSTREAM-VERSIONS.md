# 上游源码版本锁定记录

版本：V1.0
锁定日期：2026-12-24
状态：已核验

## 1. 后端

- 项目：RuoYi-Cloud
- 上游仓库：https://gitee.com/y_project/RuoYi-Cloud.git
- 分支：springboot3
- 锁定 Commit：19a1070257d5af7d888d85585c955d2f0d5456d2
- 本地目录：backend/

## 2. 前端

- 项目：RuoYi-Cloud-Vue3-TypeScript
- 上游仓库：https://gitcode.com/yangzongzhuan/RuoYi-Cloud-Vue3.git
- 分支：typescript
- 锁定 Commit：87d91d26fcc90e3ede17e9cb668fe1b6cf2e05ed
- 本地目录：frontend/

## 3. 纳管规则

1. backend/ 和 frontend/ 纳入本项目 Git 管理。
2. 不复制上游仓库的 .git 目录。
3. _upstream/ 仅用于本地源码追溯，不纳入项目 Git。
4. 未经评审，不直接升级上游版本。
5. 上游升级必须记录 Commit 差异并进行回归验证。
6. 上游 LICENSE、README.md 和必要配置文件予以保留。
