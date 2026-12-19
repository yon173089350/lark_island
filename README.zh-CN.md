# Lark Island

[English](README.md) | **简体中文**

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=yon173089350_lark_island&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=yon173089350_lark_island)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=yon173089350_lark_island&metric=coverage)](https://sonarcloud.io/summary/new_code?id=yon173089350_lark_island)

基于 **Quarkus 4.0.2 / Java 25** 的多模块服务：

- `monitor`：按数据库中的 Cron 配置调度监控任务（Quarkus Scheduler + MyBatis + PostgreSQL）。
- `api`：提供 `POST /api/{reqId}` 统一接入端点，按 `reqId` 路由到对应的请求处理器。

项目按 **DDD（领域驱动设计）** 分层组织：领域模型与用例不依赖框架；持久化、调度等技术细节通过端口（接口）由基础设施层实现，并由 CDI 完成装配。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / 构建 | Java 25、Maven 多模块、Maven Wrapper（`mvnw`） |
| 框架 | Quarkus 4.0.2（`quarkus-rest-jsonb`、`quarkus-quartz`、`quarkus-config-yaml`） |
| 持久化 | MyBatis 3.6.0、HikariCP 7.0.2、PostgreSQL 42.7.15（测试用 H2） |
| 日志 | Log4j2（`log4j-api` 2.26.1 + `log4j2-jboss-logmanager`，Lombok `@Log4j2`） |
| 工具 | Lombok 1.18.46、Gson |
| 测试 | JUnit 6（`quarkus-junit`）、Mockito 5.24.0、JaCoCo 0.8.14 |
| 代码质量 | SonarCloud（`sonar-maven-plugin` 5.9.0.7382）、Qodana（`qodana.yaml`） |

## 模块与限界上下文

| 模块 | 限界上下文 / 角色 | 内容 |
| --- | --- | --- |
| `api` | 边缘接入上下文（入站适配器） | REST 资源、请求分发应用服务、请求处理器端口与实现 |
| `monitor` | 监控调度上下文（核心域） | 任务聚合与值对象、仓储/调度端口、触发与注册用例、MyBatis/Quarkus 适配器 |
| `database` | 持久化基础设施（共享） | `monitor_job` 表行记录 `MonitorJobRecord`、MyBatis Mapper 接口与 XML、`DatastoreFactory` |
| `util` | 共享内核 | `TimeZoneEnum`（国家/地区代码 → 时区） |
| `database_generator` | 开发期工具 | MyBatis Generator 配置，默认不参与构建，由 `database-generator` profile 启用 |

## DDD 分层与依赖规则

```
interfaces (REST / 启动入口)
      │
      ▼
application (用例、端口) ──────▶ domain (聚合、值对象、仓储端口)
      ▲                                   ▲
      │                                   │ 实现端口（依赖倒置）
infrastructure (MyBatis、Quarkus Scheduler、配置、启动装配)
```

- `domain`：纯 Java，只依赖 JDK 与共享内核 `util`，不依赖 Quarkus/MyBatis/Lombok。
- `application`：编排用例，依赖 `domain` 的模型与端口接口，不关心具体技术实现。
- `infrastructure`：实现 `domain`/`application` 定义的端口，承载框架细节（MyBatis、Quarkus Scheduler、MicroProfile Config）。
- `interfaces`：最外层入口，只做协议转换（HTTP、启动事件），调用 `application` 服务。

## 目录结构（核心）

```
monitor/src/main/java/lark/island/monitor
├── domain
│   ├── model              MonitorJob（聚合根）、JobId、CronSchedule、OncePerDuration
│   └── repository         MonitorJobRepository（仓储端口）
├── application
│   ├── JobRegistrationService   启动时注册全部 Cron 调度
│   ├── JobTriggerService        在行锁保护下触发一次任务
│   └── port/JobScheduler       调度器端口
└── infrastructure
    ├── persistence        MyBatisMonitorJobRepository、MonitorJobTranslator
    ├── scheduling         QuarkusJobScheduler
    ├── config             DatasourceSettings
    └── startup            MonitorStartupListener

api/src/main/java/lark/island/api
├── application
│   ├── ApiRequestDispatcher     按 reqId 路由
│   ├── handler                  DashboardRequestHandler（@Named("dashboardService")）
│   └── port/RequestHandler      请求处理器端口
└── interfaces/rest              ApiResource（POST /api/{reqId}）、dto/ApiResp

database/src/main/java/lark/island/database
├── record/MonitorJobRecord      表行记录（持久化模型）
├── mapper/MonitorJobMapper       MyBatis Mapper（XML 在 resources/lark/island/database/mapper）
└── util/DatastoreFactory        SqlSessionFactory / 连接池引导
```

## monitor：监控调度上下文

### 领域模型

- **`MonitorJob`（聚合根）**：持有 `JobId`、`CronSchedule`、`OncePerDuration`、`holdStartTime`/`holdEndTime`、`lastTrigTime`。
  - `claim(now)`：尝试占用当前周期——本周期内尚未触发则记录 `lastTrigTime = now` 并返回 `true`，否则返回 `false`。
  - `isDueAt(now)`：`lastTrigTime` 为空，或 `lastTrigTime` 不晚于 `now` 在任务时区内按周期截断后的起点（即本周期尚未触发）。
  - `zoneId()`：由 `countryRegionCode` 经 `TimeZoneEnum` 解析时区，未知代码直接抛异常。
- **`JobId`（值对象）**：`jobId + countryRegionCode`，提供日志标签 `jobA-HK` 与调度器任务名 `jobA_HK_0`。
- **`CronSchedule`（值对象）**：非空、非空白 Cron 表达式列表（持久化为 JSON 数组）。
- **`OncePerDuration`（值对象）**：周期单位（`MINUTES`/`HOURS`/`DAYS` 等 `ChronoUnit`），提供当前周期起点计算。

### 端口与适配器

| 端口（定义于内层） | 适配器（基础设施层） | 说明 |
| --- | --- | --- |
| `domain.repository.MonitorJobRepository` | `MyBatisMonitorJobRepository` | `findAll()`；`executeLocked(jobId, work)` 在单个事务中执行 `SELECT ... FOR UPDATE SKIP LOCKED`，`work` 返回 `true` 时写回并提交，否则回滚释放行锁；未找到返回 `Optional.empty()` |
| `application.port.JobScheduler` | `QuarkusJobScheduler` | 把任务注册到 Quarkus `Scheduler`，并暴露已注册任务描述 |

`MonitorJobTranslator` 负责 MyBatis 行记录 `MonitorJobRecord` 与领域聚合 `MonitorJob` 的双向转换（包括 `cron_json` ↔ `CronSchedule` 的 Gson 解析/序列化）。领域模型不认识 MyBatis 生成的类，行记录也不会外泄到用例层。

### 应用服务

- **`JobRegistrationService.registerAll()`**：读取全部任务，为每个 Cron 表达式注册一个调度任务（命名 `jobId_countryRegionCode_index`），到期时调用 `JobTriggerService.trigger(jobId)`。
- **`JobTriggerService.trigger(jobId)`**：在 `repository.executeLocked` 行锁保护下调用 `job.claim(now)`；多实例部署时，同一周期只有一个实例能成功占用并写回 `last_trig_time`。时间源通过构造器注入 `Clock`，便于测试固定时间。

### 启动装配

`MonitorStartupListener` 监听 `StartupEvent`：先通过 `DatasourceSettings.load()` 读取数据源配置并调用 `DatastoreFactory.init(...)`，再执行 `JobRegistrationService.registerAll()`。`application.yaml` 中设置 `quarkus.scheduler.start-mode: FORCED`，保证调度器在启动事件时已就绪。

### 数据库表 `monitor_job`

```sql
CREATE TABLE monitor_job
(
    job_id              CHARACTER VARYING,
    country_region_code CHARACTER VARYING,
    cron_json           CHARACTER VARYING,
    once_per_duration   CHARACTER VARYING,
    hold_start_time     TIMESTAMP WITH TIME ZONE,
    hold_end_time       TIMESTAMP WITH TIME ZONE,
    last_trig_time      TIMESTAMP WITH TIME ZONE
);
```

## api：边缘接入上下文

- 端点：`POST /api/{reqId}`（`ApiResource`）。请求头转为单值 Map 后交给 `ApiRequestDispatcher`。
- 路由约定：`ApiRequestDispatcher` 按 `<reqId>Service` 的 CDI bean 名查找 `RequestHandler` 实现：
  - `POST /api/dashboard` → `@Named("dashboardService") DashboardRequestHandler`（当前为占位实现，返回 `null`）。
- 响应体 `ApiResp`：`{ "timestamp": ..., "error": ..., "context": ... }`；处理器抛出的任何异常会被记录日志并以 `400 Bad Request` 返回，`error` 为异常消息。
- 新增处理器：在 `api/application/handler` 下实现 `RequestHandler`，标注 `@ApplicationScoped` 与 `@Named("<reqId>Service")` 即可，无需修改 `ApiResource`。

## database / util / database_generator

- `database`：持久化基础设施。`MonitorJobRecord` 是 `monitor_job` 的行记录（`@Data @Builder`），`MonitorJobMapper` 提供 `selectByPrimaryKey`、`selectByPrimaryKeySkipLocked`、`selectAll`、`updateByPrimaryKey`。`DatastoreFactory` 负责 HikariCP 连接池与 MyBatis `SqlSessionFactory` 初始化（`init(url, user, pwd, driver)`，并提供读取系统属性的无参 `init()` 供测试使用）。
- `util`：共享内核，仅含 `TimeZoneEnum`（`HK → Asia/Hong_Kong`、`UK → Europe/London`）。
- `database_generator`：MyBatis Generator 2.0.0（`MyBatis3Simple` + Lombok 插件）。配置使用 2.0.0 的新元素名 `modelGenerator` / `clientGenerator`，指向 `lark.island.database.record` 包与 `domainObjectName="MonitorJobRecord"`，生成结果与仓库中的行记录/Mapper 保持一致。重新生成后请检查生成的 Mapper 方法是否仍覆盖 `skip locked` 查询（该语句为手工维护，生成后需补回/保留）。

## 配置

### monitor 数据源

读取优先级：**`lark.datasource.*`（Quarkus 配置 / 环境变量）> JVM 系统属性**。`application.yaml` 提供默认值：

```yaml
lark:
  datasource:
    connection-url: ${LARK_DB_URL:jdbc:postgresql://127.0.0.1:5432/lark}
    user-id: ${LARK_DB_USER:lark}
    password: ${LARK_DB_PASSWORD:}
    driver-class: ${LARK_DB_DRIVER:org.postgresql.Driver}
```

| 环境变量 | 配置键 | 说明 |
| --- | --- | --- |
| `LARK_DB_URL` | `lark.datasource.connection-url` | JDBC URL |
| `LARK_DB_USER` | `lark.datasource.user-id` | 用户名 |
| `LARK_DB_PASSWORD` | `lark.datasource.password` | 密码（默认空） |
| `LARK_DB_DRIVER` | `lark.datasource.driver-class` | JDBC 驱动类 |

仅当上述配置缺失或为空时，才回退到 JVM 系统属性（例如本地测试或未加载 `application.yaml` 时）：

```properties
connectionURL=jdbc:h2:mem:test
userId=sa
password=sa
driverClass=org.h2.Driver
```

## 构建与运行

前置：JDK 25、Maven 3.9+（或使用仓库自带的 `mvnw` / `mvnw.cmd`）。

```bash
# 全量构建 + 单元测试 + JaCoCo 覆盖率报告（verify 阶段生成 target/site/jacoco/index.html）
mvn -B clean verify
mvn -o -B clean verify          # 离线模式

# 可选：构建完成后执行 SonarCloud 扫描（需在 SONAR_TOKEN 中提供 SonarCloud token，或用 -Dsonar.token=...）
mvn -B clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar

# 本地开发运行（先安装依赖模块到本地仓库，再进入 dev 模式）
mvn -B install -DskipTests
mvn -pl api quarkus:dev
mvn -pl monitor quarkus:dev

# 运行构建产物
java -jar api/target/api-1.0.0-runner.jar
java -jar monitor/target/monitor-1.0.0-runner.jar
```

### 本地 SonarCloud 扫描（commit 前）

扫描沿用 CI 的同一次 Maven 调用，因此编译、测试（生成 JaCoCo XML）与上传在一次 reactor 构建内完成。一次性配置：

1. 在 SonarCloud 的 **My account > Access Tokens > Personal Tokens** 生成 token（或使用项目 token），并存为本机的*用户级*环境变量——token 不会写入仓库：

   ```powershell
   [Environment]::SetEnvironmentVariable('SONAR_TOKEN', '<token>', 'User')   # 设置后需重新打开终端
   ```

2. 在项目的 **Administration > Analysis Method** 中关闭 **Automatic Analysis**。自动分析与 CI 扫描（scanner 上传）互斥；开启时本地与 CI 的扫描上传都会失败。

3. 通过 pre-commit hook 自动检查，或手动执行扫描：

   ```powershell
   git config core.hooksPath .githooks   # 每个克隆执行一次，启用 .githooks/pre-commit

   # 手动执行（等价于 hook 与 CI 步骤）
   mvn -B --no-transfer-progress clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar -Dsonar.qualitygate.wait=true
   ```

`.githooks/pre-commit` 在 `SONAR_TOKEN` 为空时直接退出 0（不影响其他贡献者与 fork），单次提交可用 `SKIP_SONAR=1 git commit ...` 跳过。它通过 Git 自带的 POSIX shell（Windows 上为 Git Bash）调用 `mvn`（找不到时退回 `./mvnw`）。带上 `-Dsonar.qualitygate.wait=true` 后 Quality Gate 不通过会导致构建失败并阻止本次提交——这正是提前扫描的目的。

需要了解：

- 免费计划只分析 `main` 分支：本地扫描未提交代码会成为 `main` 的最新分析结果，下一次 CI 在 `main` 上的运行会覆盖它。除了环境变量，也可以用 `-Dsonar.token=<token>` 传 token，但会留在命令历史中。
- 想在不影响正式项目 `main` 分析的情况下查看未提交代码的结果：在同一组织下再建一个 public 项目（如 `yon173089350_lark_island_scratch`），同样关闭它的 Automatic Analysis，然后用 `SONAR_PROJECT_KEY=yon173089350_lark_island_scratch` 运行 hook 或扫描（会作为 `-Dsonar.projectKey=...` 传入）。这样正式项目只在最终扫描或 CI 时才更新。也可以安装 **SonarQube for VS Code** 扩展并用 Connected Mode 绑定 SonarCloud 项目（免费计划支持；本地问题不会上传云端）以便编码时即时看到问题——覆盖率和 Quality Gate 仍需真实扫描才能得出。
- 扫描结果可在 SonarCloud 页面查看，也可匿名访问 `https://sonarcloud.io/api/issues/search?componentKeys=yon173089350_lark_island&resolved=false`。修复报告的问题后重新运行 hook 或手动扫描，直到 Quality Gate 通过，再 commit 并 push；CI 会在推送的提交上再跑一次相同扫描。

### 数据库代码生成

`database_generator` 默认不参与构建，需通过 `database-generator` profile 启用，并依赖本地 PostgreSQL（库名 `lark`）：

```bash
cp database_generator/src/main/resources/jdbc.properties.example database_generator/src/main/resources/jdbc.properties
# 编辑 jdbc.properties 填入真实密码（该文件已被 .gitignore 忽略，不要提交）

mvn -Pdatabase-generator -f database_generator/pom.xml mybatis-generator:generate
```

生成模型输出到 `database/src/main/java/lark/island/database/record`（类名 `MonitorJobRecord`），Mapper 输出到 `lark.island.database.mapper`。`selectByPrimaryKeySkipLocked`（`FOR UPDATE SKIP LOCKED`）需在生成后保留/核对。

## 测试

| 模块 | 测试类 | 覆盖内容 |
| --- | --- | --- |
| `database` | `DatastoreFactoryTest` | H2 建表 + Mapper 查询/更新/SkipLocked 语句 |
| `monitor` | `MonitorJobTest`（8） | 聚合 `claim`/`isDueAt` 周期规则、值对象校验与命名 |
| `monitor` | `JobTriggerServiceTest`（3） | 固定 `Clock` 下首次触发、同周期跳过、任务不存在 |
| `monitor` | `JobRegistrationServiceTest`（3） | 每个 Cron 注册一个任务、任务回调经 `JobTriggerService` 触发 |
| `monitor` | `MyBatisMonitorJobRepositoryTest`（4） | H2 集成：行记录 ↔ 聚合映射、`executeLocked` 提交/回滚/未找到 |
| `api` | `ApiResourceTest`（2） | 成功返回 200 + `ApiResp`；异常返回 400 + `error` |
| `api` | `ApiRequestDispatcherTest`（1） | 按 `<reqId>Service` 选择处理器并委派 |
| `api` | `DashboardRequestHandlerTest`（5） | 占位处理器各种入参返回 `null` |

共 27 个测试，`mvn -B clean verify` 全部通过。Mockito 通过 `api/pom.xml` 中 surefire 的 `-javaagent` 运行（只有该模块的测试使用 Mockito），JaCoCo 通过 `@{argLine}` 注入，二者共存。

## CI 与代码质量

- `.github/workflows/ci.yml`：push `main` / PR 时在 JDK 25（temurin）上以完整 Git 历史（`fetch-depth: 0`）执行 `mvn -B --no-transfer-progress clean verify`。若存在 `SONAR_TOKEN` 仓库 secret，则同一步改为执行 `clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar`，让扫描与构建处于同一次 Maven 调用中（reactor 内模块可直接从刚构建的 `target/classes` 解析；单独执行 `mvn sonar:sonar` 需先 `mvn install`）。`SONAR_TOKEN` 只映射在该构建步骤上，checkout 与 JDK 安装步骤看不到它；来自 fork 的 PR 拿不到 secret，会退回普通构建。工作流声明 `permissions: contents: read`（作业所需的最小权限）。
- SonarCloud：项目 `yon173089350_lark_island`、组织 `larkworld`（组织 *key*；`yon173089350` 只是显示名，填成它会被 scanner 拒绝）、服务地址 `https://sonarcloud.io`；全部通过根 `pom.xml` 的 `sonar.*` 属性配置，token 只经 `SONAR_TOKEN` / `-Dsonar.token` 传入（不入库）。插件版本在 `pluginManagement` 中钉住，目标未绑定到任何生命周期阶段。覆盖率按模块读取 `verify` 阶段生成的 JaCoCo XML（`target/site/jacoco/jacoco.xml`）；MyBatis Generator 生成的 `lark/island/database/record` 与 `lark/island/database/mapper` 不参与覆盖率与重复代码检测。
- `qodana.yaml`：静态检查使用 JDK 25。
- `docs/env-check.md`：环境审计与修复记录（P0–P3 问题、验证结果）。

## 约定与注意事项

- **依赖方向**：`domain` 不得引入 Quarkus/MyBatis/Lombok；`application` 只依赖 `domain` 与端口；框架相关代码放 `infrastructure`；HTTP/启动入口放 `interfaces` 或对应 `startup` 包。
- **行记录 vs 领域模型**：不要把 `database.record.*` 直接传入用例层，统一经 `MonitorJobTranslator` 转换。
- **surefire `argLine`**：Mockito 的 `-javaagent` 只放在 `api/pom.xml`，因为放在根 POM 会对所有模块生效，而像 `database` 这样未声明 `mockito-core` 的模块在测试时该 jar 可能还未下载。该项中必须保留 `@{argLine}` 以承接 JaCoCo 注入，否则覆盖率数据与 Mockito agent 会失效。
- **版本属性**：根 `pom.xml` 中 `log4j.version` 与 `mockito.version` 均与 `quarkus-bom` 托管版本对齐（4.0.2：log4j-api 2.26.1、mockito-core 5.24.0）；`mockito.version` 仍需显式保留，因为 surefire `-javaagent` 路径引用了它。升级 Quarkus 时需同步评估。
- **凭据安全**：`jdbc.properties` 已从版本库移除并加入 `.gitignore`；生产环境使用 `LARK_DB_*` 环境变量注入密码。若真实密码曾进入 Git 历史，请立即轮换。
- **模型字段**：`holdStartTime`/`holdEndTime` 已保留在聚合与行记录中，当前触发规则仅使用 `oncePerDuration` 与 `lastTrigTime`。
- **未覆盖项**：monitor 数据源启动装配尚无 `@QuarkusTest`；`DashboardRequestHandler` 为占位实现，后续接入真实查询用例。



