# INIT-02 第二批自测报告

| 属性 | 内容 |
|---|---|
| 阶段/批次 | INIT-02 第二批：九个服务启动类与基础配置 |
| 依据 | 《INIT-02 第二批实施任务书 V1.0》；工程基线说明书 V1.1（待评审） |
| 执行日期 | 2026-12-25 |
| 执行环境 | Windows 11 Pro、Java 21.0.7 LTS、Apache Maven 3.9.9；后端编译目标 Java 17（未变更） |
| 自测结论 | B2-001 至 B2-010 全部自测通过；**未提交/推送 Git，等待项目负责人验收判定** |

## 1. 最小启动依赖核验（任务书 §4）

1. 根 POM（`backend/pom.xml`）已通过 `spring-boot-dependencies:3.5.16` 管理 Spring Boot 版本，并在 `<dependencies>` 中全局引入 `spring-cloud-starter-bootstrap:4.3.3`，因此 `bootstrap.yml` 具备实际加载条件；未修改任何已锁定版本。
2. `mvn -f backend/hotel-services/hotel-platform/pom.xml dependency:tree` 显示初始依赖仅有 `spring-cloud-starter-bootstrap → spring-cloud-starter → spring-boot-starter`（含 `spring-boot-autoconfigure`、日志），**不含 Web Server**；同时九个服务未声明 `spring-boot-maven-plugin`，首轮 `clean package` 产出的普通 JAR 直接启动报错：`backend/hotel-services/hotel-platform/target/hotel-platform-1.0.0-SNAPSHOT.jar中没有主清单属性`。
3. 最小引入方式：仅在九个服务的共同父 POM `backend/hotel-services/pom.xml` 增加两项**无版本号**声明，版本全部继承根 POM 的 `dependencyManagement` / `pluginManagement`：
   - `org.springframework.boot:spring-boot-starter-web`（仅提供内嵌 Tomcat Web Server，不含 MySQL/Redis/Nacos/Seata/MQ 等基础设施依赖）；
   - `org.springframework.boot:spring-boot-maven-plugin`（执行 `repackage`，生成可执行服务 JAR）。
4. 九个服务 POM 的 `groupId`、`artifactId`、版本继承关系、服务名与端口均未修改；根 POM 与第一批其余内容未修改；未复制 `ruoyi-system` 依赖。

## 2. 硬性验收项逐项自测（B2-001 至 B2-010）

| 编号 | 验收项 | 执行命令/检查方法 | 实际结果 | 结论 |
|---|---|---|---|---|
| B2-001 | 九个启动类 | `find backend/hotel-services -name "*Application.java" -not -path "*/target/*"` 及源码 import 检查 | 9 个齐全，包名/类名与冻结映射一致；仅含 `@SpringBootApplication` 与 `SpringApplication.run()`，无业务注解/导入；`clean package` 全部编译通过 | 通过 |
| B2-002 | 九个配置文件 | `find backend/hotel-services -name bootstrap.yml -not -path "*/target/*"`；检查 JAR 内 `BOOT-INF/classes/bootstrap.yml` | 9 个齐全，均已打包进对应 JAR | 通过 |
| B2-003 | 服务名 | 静态核对 YAML + 运行时日志 `--- [hotel-xxx]`（Spring Boot 日志应用名） | 9 个运行时服务名与 artifactId 一一一致（见 §5） | 通过 |
| B2-004 | 端口 | 静态核对 YAML + 运行时 `Tomcat initialized/started with port XXXX` + TCP 连接 | 9301—9309 一一对应，无重复/错误（见 §5） | 通过 |
| B2-005 | Maven validate | `mvn -f backend/pom.xml -DskipTests validate` | 32 模块 Reactor 全部 SUCCESS，BUILD SUCCESS（0.974 s） | 通过 |
| B2-006 | Maven package | `mvn -f backend/pom.xml -DskipTests clean package` | 32 模块 Reactor 全部 SUCCESS，BUILD SUCCESS（47.432 s）；`spring-boot:3.5.16:repackage` 对九个服务均执行成功 | 通过 |
| B2-007 | 制品 | 检查九个 `target/hotel-<svc>-1.0.0-SNAPSHOT.jar` 的 MANIFEST.MF | 九个 JAR 均存在（各约 30.36 MB），`Main-Class: org.springframework.boot.loader.launch.JarLauncher`、`Start-Class: com.ruoyi.hotel.<svc>.Hotel<Xxx>Application` 正确 | 通过 |
| B2-008 | 独立启动 | 逐个执行 `java -jar <jar>`，不依赖外部数据库/中间件 | 九个服务逐个启动，`Root WebApplicationContext: initialization completed` 与 `Started Hotel<Xxx>Application` 均出现 | 通过 |
| B2-009 | 配置/端口生效 | 运行时日志 `[hotel-xxx]`、`Tomcat started on port XXXX`、TCP 连接与 `GET /` HTTP 响应；通过 Spring Boot Admin MBean 优雅停机 | 九个服务运行时服务名/端口与规划一致，均返回 HTTP 404（Tomcat 默认 Whitelabel，证明 Web 服务实际响应），停机后端口均释放 | 通过 |
| B2-010 | Git 范围 | `git status --short`、`git diff --check`、`git diff --stat`、`git diff -- backend/pom.xml backend/hotel-services` | 仅 `M backend/pom.xml` 与 `?? backend/hotel-services/`（第一批差异 + 本批 18 个新文件 + 父 POM 最小依赖）；`git diff --check` 无错误；未提交、未推送 | 通过 |

## 3. Maven validate 摘要（32 模块）

```text
[INFO] Reactor Summary:
[INFO] ruoyi 3.6.9 ... SUCCESS       [INFO] ruoyi-common 3.6.9 ... SUCCESS
...（共 32 个模块，含 hotel-services 与 hotel-platform、hotel-merchant、
 hotel-product、hotel-inventory、hotel-order、hotel-trade、
 hotel-member、hotel-message、hotel-ops，全部 SUCCESS）
[INFO] BUILD SUCCESS
[INFO] Total time:  0.974 s
```

## 4. Maven clean package 摘要与九个 JAR 清单

```text
[INFO] --- spring-boot:3.5.16:repackage (default) @ hotel-<svc> ---
[INFO] Replacing main artifact ...\hotel-<svc>-1.0.0-SNAPSHOT.jar with repackaged archive, adding nested dependencies in BOOT-INF/.
[INFO] 32 个模块全部 SUCCESS
[INFO] BUILD SUCCESS
[INFO] Total time:  47.432 s
```

| 服务 | JAR 路径（相对仓库根） | 大小(B) |
|---|---|---:|
| platform | `backend/hotel-services/hotel-platform/target/hotel-platform-1.0.0-SNAPSHOT.jar` | 30362921 |
| merchant | `backend/hotel-services/hotel-merchant/target/hotel-merchant-1.0.0-SNAPSHOT.jar` | 30362921 |
| product | `backend/hotel-services/hotel-product/target/hotel-product-1.0.0-SNAPSHOT.jar` | 30362906 |
| inventory | `backend/hotel-services/hotel-inventory/target/hotel-inventory-1.0.0-SNAPSHOT.jar` | 30362942 |
| order | `backend/hotel-services/hotel-order/target/hotel-order-1.0.0-SNAPSHOT.jar` | 30362871 |
| trade | `backend/hotel-services/hotel-trade/target/hotel-trade-1.0.0-SNAPSHOT.jar` | 30362872 |
| member | `backend/hotel-services/hotel-member/target/hotel-member-1.0.0-SNAPSHOT.jar` | 30362889 |
| message | `backend/hotel-services/hotel-message/target/hotel-message-1.0.0-SNAPSHOT.jar` | 30362903 |
| ops | `backend/hotel-services/hotel-ops/target/hotel-ops-1.0.0-SNAPSHOT.jar` | 30362843 |

## 5. 九个服务逐个启动、运行时验证与停止结果

启动命令（逐个，串行）：

```powershell
java -Dspring.application.admin.enabled=true -Dcom.sun.management.jmxremote `
  -Dcom.sun.management.jmxremote.port=9920 -Dcom.sun.management.jmxremote.authenticate=false `
  -Dcom.sun.management.jmxremote.ssl=false `
  -jar backend/hotel-services/hotel-platform/target/hotel-platform-1.0.0-SNAPSHOT.jar
```

验证方式：等待端口监听 → 读取启动日志中的 `--- [hotel-xxx]`（证明 `spring.application.name` 生效）、`Tomcat initialized/started with port XXXX`（证明 `server.port` 生效）、`Root WebApplicationContext: initialization completed`（证明 ApplicationContext 初始化）、`Started Hotel<Xxx>Application` → TCP 连接与 `GET /` HTTP 状态 → 调用 `org.springframework.boot:type=Admin,name=SpringApplication` 的 `shutdown()` 触发优雅停机 → 确认 `Graceful shutdown complete`、进程退出码 0、端口释放。JMX 参数仅用于本次验证的停机触发，未写入工程配置或代码。

| 服务 | 端口 | 运行时服务名 | 启动类 | Context 初始化(ms) | HTTP `/` | 停机退出码 | 端口释放 |
|---|---:|---|---|---:|---:|---:|---|
| hotel-platform | 9301 | `hotel-platform` | HotelPlatformApplication | 861 | 404 | 0 | 是 |
| hotel-merchant | 9302 | `hotel-merchant` | HotelMerchantApplication | 840 | 404 | 0 | 是 |
| hotel-product | 9303 | `hotel-product` | HotelProductApplication | 841 | 404 | 0 | 是 |
| hotel-inventory | 9304 | `hotel-inventory` | HotelInventoryApplication | 872 | 404 | 0 | 是 |
| hotel-order | 9305 | `hotel-order` | HotelOrderApplication | 724 | 404 | 0 | 是 |
| hotel-trade | 9306 | `hotel-trade` | HotelTradeApplication | 1025 | 404 | 0 | 是 |
| hotel-member | 9307 | `hotel-member` | HotelMemberApplication | 847 | 404 | 0 | 是 |
| hotel-message | 9308 | `hotel-message` | HotelMessageApplication | 713 | 404 | 0 | 是 |
| hotel-ops | 9309 | `hotel-ops` | HotelOpsApplication | 673 | 404 | 0 | 是 |

启动日志样例（hotel-platform）：

```text
2026-12-25T10:50:04.436+08:00  INFO ... --- [hotel-platform] [ main] c.r.h.platform.HotelPlatformApplication : No active profile set, falling back to 1 default profile: "default"
2026-12-25T10:50:05.589+08:00  INFO ... --- [hotel-platform] [ main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat initialized with port 9301 (http)
2026-12-25T10:50:05.698+08:00  INFO ... --- [hotel-platform] [ main] w.s.c.ServletWebServerApplicationContext : Root WebApplicationContext: initialization completed in 1236 ms
2026-12-25T10:50:07.335+08:00  INFO ... --- [hotel-platform] [ main] o.s.b.w.embedded.tomcat.TomcatWebServer  : Tomcat started on port 9301 (http) with context path '/'
2026-12-25T10:50:08.362+08:00  INFO ... --- [hotel-platform] [ main] c.r.h.platform.HotelPlatformApplication : Started HotelPlatformApplication in 7.234 seconds
```

## 6. Git 检查结果

```text
$ git status --short
 M backend/pom.xml
?? backend/hotel-services/

$ git diff --check
（无输出，无错误）

$ git diff --stat
 backend/pom.xml | 1 +
 1 file changed, 1 insertion(+)

$ git diff -- backend/pom.xml backend/hotel-services
（仅 backend/pom.xml 新增 <module>hotel-services</module> 一行；backend/hotel-services 为第一批未跟踪新增目录）
```

本批新增/修改文件范围：`backend/hotel-services/pom.xml`（最小启动依赖与 repackage 插件）、九个 `src/main/java/com/ruoyi/hotel/<svc>/Hotel<Xxx>Application.java`、九个 `src/main/resources/bootstrap.yml`、本报告。未修改原若依模块、设计基线、Docker/Nacos/MySQL 配置；未提交或推送 Git。

## 7. 未解决问题与验收边界

1. 工程基线说明书 V1.1 在交付包中标记为「待评审批准」，本批按其中 V1.1-4/V1.1-6 冻结约束执行；V1.1 的正式批准状态仍由项目负责人确认。
2. 自检通过不等于项目验收通过：INIT-02 第二批需项目负责人依据本报告核验并明确判定；INIT-02 整体在第一批与第二批均通过后方可宣布通过，此前不得进入 INIT-03。
3. 九个服务当前为最小骨架，无业务接口、健康检查端点、注册中心注册、认证、TenantContext、数据隔离与数据库访问（符合本批禁止事项）。
4. 启动日志中 Spring Cloud `InetUtils: Cannot determine local hostname` 为本机主机名解析提示，不影响启动、端口监听或优雅停机。
