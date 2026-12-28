# 多商户酒店管理与预订平台
# INIT-02 第二批实施任务书 V1.0

| 属性 | 内容 |
|---|---|
| 阶段 | INIT-02 基础工程与服务骨架 |
| 批次 | 第二批：九个服务启动类与基础配置 |
| 版本 | V1.0 |
| 状态 | 已制定，待执行；不是验收通过证明 |
| 前置 | INIT-02 第一批 Maven 模块骨架已验收通过 |
| 基线 | 工程基线说明书 V1.1（待批准）；已冻结的服务命名与端口决策 |

## 1. 目标

为九个酒店服务创建最小 Spring Boot 启动骨架和基础配置，验证 Maven 构建、配置读取、独立启动及端口监听。只做骨架，不实现业务功能。

## 2. 冻结服务映射

| 服务 | artifactId/服务名 | 启动类包名 | 启动类 | 端口 |
|---|---|---|---|---:|
| 平台 | hotel-platform | `com.ruoyi.hotel.platform` | `HotelPlatformApplication` | 9301 |
| 商户 | hotel-merchant | `com.ruoyi.hotel.merchant` | `HotelMerchantApplication` | 9302 |
| 产品 | hotel-product | `com.ruoyi.hotel.product` | `HotelProductApplication` | 9303 |
| 库存 | hotel-inventory | `com.ruoyi.hotel.inventory` | `HotelInventoryApplication` | 9304 |
| 订单 | hotel-order | `com.ruoyi.hotel.order` | `HotelOrderApplication` | 9305 |
| 交易 | hotel-trade | `com.ruoyi.hotel.trade` | `HotelTradeApplication` | 9306 |
| 会员 | hotel-member | `com.ruoyi.hotel.member` | `HotelMemberApplication` | 9307 |
| 消息 | hotel-message | `com.ruoyi.hotel.message` | `HotelMessageApplication` | 9308 |
| 运营 | hotel-ops | `com.ruoyi.hotel.ops` | `HotelOpsApplication` | 9309 |

## 3. 实施范围

每个服务仅增加：

- `src/main/java/com/ruoyi/hotel/<service>/<ApplicationClass>.java`
- `src/main/resources/bootstrap.yml`

启动类使用 `@SpringBootApplication`，`main` 方法通过 `SpringApplication.run()` 启动。

配置示例（平台服务）：

```yaml
server:
  port: 9301
spring:
  application:
    name: hotel-platform
```

其他服务按表中服务名和端口替换。`bootstrap.yml` 是本批配置文件约定；执行者必须验证当前依赖体系下该文件是否实际被读取，不能仅凭文件存在判定通过。

## 4. 依赖约束

1. 先检查根 POM、聚合 POM、子模块 POM 的依赖管理，确认 Spring Boot 启动依赖的最小引入方式。
2. 不修改根 POM 已锁定的 Java、Spring Boot、Spring Cloud、Spring Cloud Alibaba 等版本。
3. 不复制 `ruoyi-system` 的全部依赖。
4. 不引入 MySQL、Redis、Nacos、Seata、MQ 等基础设施依赖。
5. 若现有父 POM/依赖管理无法支持最小启动，停止该部分实施并提交问题报告；不得擅自调整版本管理或基线。

## 5. 禁止事项

- 不修改原若依模块及其业务代码。
- 不修改已批准的 SRS/BPD/HLD/API/UI/TEST/DB 设计。
- 不修改九个服务名称、端口、groupId、artifactId、版本继承关系。
- 不实现业务接口、数据库访问、认证、TenantContext、Membership、权限和数据隔离。
- 不修改 Docker、Nacos、MySQL 配置。
- 不提交或推送 Git，除非项目负责人另行明确授权。
- 不删除、覆盖或格式化与本批无关的文件。

## 6. 实施步骤

1. 检查当前 Git 工作区，确认第一批差异仍在且无其他未授权变更。
2. 检查根 POM、hotel-services POM 和九个服务 POM 的依赖管理。
3. 选定最小 Spring Boot 启动依赖方案；不得升级技术版本。
4. 创建九个启动类，核对包名、类名和注解。
5. 创建九个 `bootstrap.yml`，核对服务名和端口。
6. 执行静态检查，确认无业务代码及额外基础设施依赖。
7. 执行根工程 Maven validate。
8. 执行根工程 Maven clean package。
9. 检查九个服务 JAR 均已生成。
10. 逐个独立启动九个服务，验证 ApplicationContext、配置值和端口监听；每次启动后正常终止进程。
11. 检查 Git diff、`git diff --check` 和工作区状态。
12. 输出逐项自测报告及完整命令/日志摘要，不提交 Git。

## 7. 验收命令

在项目根目录执行：

```powershell
mvn -f .\backend\pom.xml -DskipTests validate
mvn -f .\backend\pom.xml -DskipTests clean package
```

随后检查九个服务 JAR；逐个启动验证，确认端口 9301—9309 与服务名匹配。启动测试必须证明配置实际生效，而不是只检查 YAML 文本。

Git 检查：

```powershell
git status --short
git diff --check
git diff --stat
git diff -- backend/pom.xml backend/hotel-services
```

对新增文件还应提供文件清单或 `git diff --no-index`/源码检查证据，证明修改范围仅限本批授权文件。

## 8. 硬性验收标准

| 编号 | 验收项 | 通过标准 |
|---|---|---|
| B2-001 | 九个启动类 | 九个类齐全，包名/类名正确，均可编译 |
| B2-002 | 九个配置文件 | 九个 `bootstrap.yml` 齐全 |
| B2-003 | 服务名 | `spring.application.name` 与 artifactId 一致 |
| B2-004 | 端口 | 9301—9309 一一对应，无重复/错误 |
| B2-005 | Maven validate | 根工程 32 模块 Reactor 全部 SUCCESS |
| B2-006 | Maven package | 根工程 `clean package` BUILD SUCCESS |
| B2-007 | 制品 | 九个服务 JAR 均存在 |
| B2-008 | 独立启动 | 九个服务逐个启动，ApplicationContext 初始化成功 |
| B2-009 | 配置/端口生效 | 运行时服务名、端口与规划一致，端口监听成功 |
| B2-010 | Git 范围 | 无越界修改，`git diff --check` 无错误，不提交 |

所有硬性验收项必须通过；任何一项失败，第二批即判定不通过，不允许有条件通过。

## 9. 自测报告交付格式

执行者必须逐项填写 B2-001 至 B2-010 的：执行命令/检查方法、实际结果、日志或截图/文本证据、结论。另附：

- Maven validate 完整摘要；
- Maven clean package 完整摘要；
- 九个 JAR 路径清单；
- 九个服务逐个启动与停止结果；
- 服务名/端口运行时验证结果；
- Git status、diff stat、diff check 结果；
- 未解决问题及是否影响验收。

## 10. 批次完成定义

只有项目负责人依据本任务书核验所有证据并明确判定通过，第二批才算完成。执行者自测通过不等于项目验收通过。第二批通过后，INIT-02 才具备整体验收条件；未通过前不得进入 INIT-03。
