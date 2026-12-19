# 环境与依赖审计报告（只读）

- 日期：2026-12-20
- 范围：`c:\projects\lark_island`（Maven 多模块：`island` / `database` / `util` / `monitor` / `api`；Quarkus 3.36.0；Java 25）
- 性质：只读审计 + 真实构建验证。本报告是本次审计唯一新增的文件，未修改任何源码或 POM。
- 事实来源：各模块 `pom.xml`、`C:\Users\Yon\.m2\repository\io\quarkus\quarkus-bom\3.36.0\quarkus-bom-3.36.0.pom`、Maven 构建日志（`mvn -B clean test` / `mvn -B clean package` / `mvn -o -B test`）。

---

## A. 环境与构建验证

### A.1 工具链（三者均不在 PATH，需显式指定）

| 工具 | 路径 | 版本 |
|---|---|---|
| JDK | `C:\openjdk\jdk-25` | 25.0.1 |
| Maven | `C:\tools\apache-maven-3.9.12` | 3.9.12 |
| Git | `C:\PortableGit\cmd\git.exe` | 2.50.0 |

典型构建环境（CMD 语法，PowerShell 等价）：

```bat
set JAVA_HOME=C:\openjdk\jdk-25
set MAVEN_HOME=C:\tools\apache-maven-3.9.12
set PATH=C:\openjdk\jdk-25\bin;C:\tools\apache-maven-3.9.12\bin;C:\PortableGit\cmd;%PATH%
rem 联网构建时需要代理（本机直连 Central 约 30 kB/s，基本不可用）
set MAVEN_OPTS=-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=1080 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=1080
```

注意事项：
- `MAVEN_OPTS` 中**不能出现 `|`**（cmd 会解析为管道，报 `'127.0.0.1' is not recognized`）。
- 离线构建（`-o`）只有在本地仓库暖了之后才可用，见 A.2。

### A.2 构建命令与结果（按执行顺序）

| 命令 | 结果 | 说明 |
|---|---|---|
| `mvn -o -B test`（冷缓存首次） | **FAILED** | 本地仓库缺插件的**传递**依赖（plexus-utils 3.5.1、maven-filtering 3.3.1、commons-io 2.11.0 等），需先联网下载 |
| `mvn -B test`（直连 Central） | 放弃 | 约 30 kB/s，超时后终止 |
| `mvn -B test`（走代理，暖缓存） | SUCCESS（**无效验证**） | 所有模块 `Nothing to compile - all classes are up to date`，用的是旧 Quarkus 3.35.1 的 `target/` |
| `mvn -B clean test`（走代理） | **SUCCESS** | 5 模块，`javac target 25`，8 个测试 0 失败 |
| `mvn -o -B test`（离线，缓存已暖） | **SUCCESS** | 5 模块，测试 1（database）+ 2 + 5（api）= 8，0 失败 |
| `mvn -B clean package`（走代理） | **SUCCESS，28.872 s** | 完整构建：编译 + 测试 + jar + `quarkus:build`（uber jar） |

`mvn -B clean package` 的 Reactor 结果与产物：

| 模块 | 耗时 | 结果 | 编译 | 测试 | 产物 |
|---|---|---|---|---|---|
| island（pom） | 0.115 s | SUCCESS | — | — | 无 |
| database | 21.060 s | SUCCESS | 3 源文件 / 1 测试 | 1 通过 | `database\target\database-1.0.0.jar` |
| util | 0.282 s | SUCCESS | 1 源文件 / 无测试 | — | `util\target\util-1.0.0.jar` |
| monitor | 2.529 s | SUCCESS | 3 源文件 / 无测试 | — | `monitor\target\monitor-1.0.0.jar`、`monitor-1.0.0-runner.jar`（uber jar） |
| api | 4.290 s | SUCCESS | 4 源文件 / 2 测试文件 | 2 + 5 = 7 通过 | `api\target\api-1.0.0.jar`、`api-1.0.0-runner.jar`（uber jar） |

database 的 21 s 主要花在首次下载 `jar` 插件依赖（zstd-jni 6.8 MB、commons-compress 1.1 MB、commons-io 0.5 MB 等），非编译耗时。

构建日志里**实际解析到**的插件版本：
`clean 3.2.0`、`resources 3.3.1`、`compiler 3.15.0`、`jar 3.4.1`、`quarkus 3.36.0`、`jacoco 0.8.14`、`surefire 3.2.5（database/util）` 与 `surefire 3.5.6（monitor/api）` —— 见 C.2。

构建警告（非失败，但值得处理）：

- `io.quarkus:quarkus-junit5:3.36.0 has been relocated to io.quarkus:quarkus-junit:3.36.0 ... Update the artifactId`（monitor、api 各一次）。
- Mockito 5.23：`Mockito is currently self-attaching to enable the inline-mock-maker`；JDK 25 发出 `WARNING: A Java agent has been loaded dynamically (byte-buddy-agent-1.18.8.jar)` / `Dynamic loading of agents will be disallowed by default in a future release`。
- Lombok（database 编译）：`WARNING: A terminally deprecated method in sun.misc.Unsafe has been called` / `sun.misc.Unsafe::objectFieldOffset has been called by lombok.permit.Permit`。
- api 测试编译：`ApiResourceTest.java` 存在"未经检查或不安全的操作"提示（控制台为 GBK 乱码），建议补 `-Xlint:unchecked` 查看。
- database 测试：`SLF4J(W): No SLF4J providers were found.` → 见 C.5。
- `ERROR [lark.island.api.ApiResource] Service not found` 是 `ApiResourceTest.reqHandle_invalidRequest_returnsBadRequestResponse` 断言路径的预期日志输出，测试通过，不是构建错误。

### A.3 Git 能力边界

- 工作树干净，`HEAD == origin/main == a5811f1`；`fetch` / `ls-remote` 正常；本地 commit 流程已在临时 clone 中验证成功（真实仓库未改动）。
- **push 不可用**：`credential.helper=helper-selector`，无已存凭据，无 GCM / `gh`，报 `fatal: could not read Username for 'https://github.com'`。需先配置凭据（`git config --global credential.helper manager` 或 SSH key）后才能推送。
- Maven Wrapper：`.mvn/`、`mvnw`、`mvnw.cmd` 为**未跟踪**文件（`.gitignore` 未忽略）。`maven-wrapper.properties` 的 `distributionUrl` 原为 `.../apache-maven/3/apache-maven-3-bin.zip`（Central 无 `3` 版本目录，实际 404），已修正为 `.../3.9.12/apache-maven-3.9.12-bin.zip`；`wrapperVersion=3.3.4`、`distributionType=only-script`。`mvnw` 的端到端下载未实测（本次构建直接用 `C:\tools\apache-maven-3.9.12\bin\mvn.cmd`）。

---

## B. 依赖版本漂移（对照 quarkus-bom-3.36.0.pom）

证据来源：`C:\Users\Yon\.m2\repository\io\quarkus\quarkus-bom\3.36.0\quarkus-bom-3.36.0.pom`（共 2146 条 `dependencyManagement` 条目，**未 import 其它 BOM**，因此 log4j / junit-pioneer 等不在其中）。

| 坐标 | 项目取值 | BOM 3.36.0 托管值 | 结论 |
|---|---|---|---|
| `org.apache.logging.log4j:log4j-to-slf4j` | **2.26.0（硬编码在 root pom）** | **不受 BOM 管理** | **漂移风险（B.1）** |
| `org.apache.logging.log4j:log4j-api` | 未显式（由 BOM 决定） | 2.25.4 | 受 BOM 管理，但与上面硬编码的 2.26.0 桥接件不同版本（B.1） |
| `org.mockito:mockito-core` | **5.23.0（项目显式）** | 5.21.0 | 项目**高于** BOM（+2 个 patch），会覆盖 BOM 版本，属"绕过 BOM"（B.2） |
| `org.junit.pioneer:junit-pioneer` | 项目显式版本 | **不受 BOM 管理** | 需要自行跟踪版本（可引入 `junit-pioneer-bom`） |
| `org.junit.jupiter:junit-jupiter` | 由 BOM | 6.0.3 | 一致；实测 JUnit Platform 6.0.3 与 surefire 3.2.5 / 3.5.6 均兼容（B.3） |
| `com.h2database:h2` | 由 BOM（root 中声明为依赖，未写版本） | 2.4.240 | 一致（C.3 关注其 scope/位置而非版本） |
| `org.postgresql:postgresql` | 由 BOM | 42.7.11 | 一致 |
| `com.google.code.gson:gson` | 由 BOM | 2.14.0 | 一致 |
| `org.jboss.logmanager:log4j2-jboss-logmanager` | 由 BOM | 2.0.1.Final | 版本一致，但 database 模块测试期没有任何 SLF4J provider（C.5） |
| `io.quarkus:quarkus-junit5` | 3.36.0 | 3.36.0（**已 relocation 到 `quarkus-junit`**） | 版本一致，坐标已过时（C.6） |

**B.1 log4j 版本不一致**
root `pom.xml` 把 `log4j-to-slf4j` 写死为 `2.26.0`，而 Quarkus BOM 只托管 `log4j-api`（2.25.4）等 core 构件，既不托管 `log4j-to-slf4j`，项目也没有 import `log4j-bom`。结果：桥接件 2.26.0 与 API 2.25.4 混用，且以后升级 Quarkus 时两者不会同步。建议二选一：import `org.apache.logging.log4j:log4j-bom`（版本与 BOM 的 log4j-api 对齐）统一管理全部 log4j 构件；或者去掉 `log4j-to-slf4j`（Quarkus 自带 `log4j2-jboss-logmanager` 作为 log4j2 实现，桥接件通常只在"把 log4j2 输出转到 slf4j"时才需要）。

**B.2 mockito-core**
项目显式 `5.23.0` 覆盖了 BOM 的 `5.21.0`。不属于冲突（目前测试全绿），但属于"版本偏离 BOM"，需要人工跟进。若坚持 5.23.0，应加注释说明原因；否则直接删掉 `<version>` 让 BOM 接管。注意 5.x 的 inline mock-maker 在 JDK 25 上已产生动态 agent 警告（C.8）。

**B.3 版本组合实测结论**
`mvn -B clean package` 在 `surefire 3.2.5`（database/util）+ `surefire 3.5.6`（monitor/api）+ `JUnit Platform 6.0.3` + `JDK 25` 的组合下全部通过，说明当前不存在"JUnit 6 与 surefire 不兼容"的硬阻塞；问题只在于版本没有被锁定（C.2）。

---

## C. POM 结构缺陷

### C.1 `maven-failsafe-plugin` 被当成 `<dependency>` 声明（root pom）
`maven-failsafe-plugin` 是 Maven 插件，不是库。它出现在 root `pom.xml` 的 `<dependencies>` 中，会被当作普通 jar 依赖解析并进入依赖树/传递依赖，属于明确的配置错误；同时"真正的"failsafe 集成测试执行能力并没有被配置（`build/plugins` 里没有）。修正方式：从 `<dependencies>` 删除，改为在 `<build><pluginManagement>` / `<build><plugins>` 中按生命周期（`integration-test` / `verify`）声明。

### C.2 缺少 `<pluginManagement>`，插件版本未锁定
root `pom.xml` 没有 `<pluginManagement>`，导致：
- **surefire 版本在同一构建里出现两个**：`database` 与 `util` 走 Maven 3.9.12 的默认生命周期绑定 → **3.2.5**；`monitor` 与 `api` 因为引入了 `quarkus-maven-plugin`，间接继承了 `quarkus-bom` 里的 pluginManagement → **3.5.6**。同一项目、同一次构建两个 surefire 版本，行为差异不可控。
- `maven-failsafe-plugin`（集成测试）、`maven-jar-plugin`（实际解析到 3.4.1）同样未锁定。
建议：在 root `<pluginManagement>` 中显式锁定 `maven-surefire-plugin`、`maven-failsafe-plugin`、`maven-jar-plugin`、`maven-compiler-plugin`、`maven-resources-plugin`、`maven-clean-plugin` 的版本（surefire/failsafe 至少对齐到 3.5.6）。

### C.3 测试依赖上浮到 root `<dependencies>`
`h2`、`mockito-core`、`junit-pioneer`、`log4j-to-slf4j` 写在 root `pom.xml` 的 `<dependencies>` 里，因此 **5 个模块（含 `util`、`database` 这样的纯库模块）全部继承**，并会随这些库的 POM 传递给下游使用方。修正方式：移到 `<dependencyManagement>`，由真正需要的模块（`api`、`database` 的测试）显式声明 `<scope>test</scope>`；`log4j-to-slf4j` 这样的日志桥接件应明确归属模块与 scope。

### C.4 JaCoCo `report` 绑定在 `test` 阶段
`jacoco:report` 绑在 `test` 阶段（更合适的阶段是 `verify` 或 `prepare-package`）。实测行为：
- `database`、`api`（有测试）：`report` 在 `surefire:test` 之后执行并成功 → `Loading execution data file ...\target\jacoco.exec`、`Analyzed bundle 'database' with 1 classes`、`Analyzed bundle 'api' with 2 classes`。
- `island`（pom 打包）、`util`、`monitor`（无测试）：每次都输出 `Skipping JaCoCo execution due to missing execution data file.`，属噪音。
结论：不是错误，但会产生无意义的跳过日志，且 `-DskipTests` 时报告会静默跳过。建议移到 `verify`（或在无测试模块跳过）。

### C.5 日志依赖配置与运行时不匹配（database）
`database` 模块在运行时代码里使用 Log4j2 实现（`Log4j2Impl`），但 `log4j-api` 在该模块只是 `test` scope。构建日志中 `database` 测试输出：

```
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
```

即测试/运行期实际退化为 **NOP logger**（slf4j-api 在 classpath 上，但没有绑定任何 provider）。这与 C.3 的依赖上浮、B.1 的 `log4j-to-slf4j` 混用是同一根源。建议：明确 `database` 生产/运行时的日志实现依赖与 scope（`log4j-api` 至少 `compile`/`runtime`，实现用 `log4j2-jboss-logmanager` 或 `log4j-slf4j2-impl`，不要只放一个 bridge）。

### C.6 `quarkus-junit5` 坐标已更名
构建日志（`monitor`、`api` 各一次）：
`The artifact io.quarkus:quarkus-junit5:jar:3.36.0 has been relocated to io.quarkus:quarkus-junit:jar:3.36.0: Update the artifactId in your project build file.`
修正：把 test 依赖的 `quarkus-junit5` 改名为 `quarkus-junit`。

### C.7 `database_generator` 模块未纳入 reactor 且属性名错配
- `database_generator\pom.xml` 中的属性 `mybatis-generator-lombok-plugin.version` 实际控制的是 `mybatis-generator-maven-plugin` 的版本（名称与用途不符）。
- `database_generator` 不在 root `<modules>` 中，因此 `mvn clean package` 完全没有覆盖它（生成器插件、`generatorConfig.xml` 都未经构建验证）。
决策建议：要么加入 `<modules>`（或独立 profile）并修正属性名，要么从仓库移除/明确标注为离线工具。

### C.8 Mockito 需要以 javaagent 方式加载（JDK 25）
构建日志：
`Mockito is currently self-attaching to enable the inline-mock-maker. This will no longer work in future releases of the JDK.`
`WARNING: A Java agent has been loaded dynamically (byte-buddy-agent-1.18.8.jar)`
`WARNING: Dynamic loading of agents will be disallowed by default in a future release`
修正：在 surefire 配置里通过 `argLine` 显式挂载 mockito agent（`-javaagent:...mockito-core-<ver>.jar`），并注意与 `jacoco:prepare-agent` 注入的 `argLine` 合并（不要在 POM 里写死 `argLine` 覆盖 jacoco 的值，应使用 `@{argLine}` 或属性占位）。

### C.9 其它编译期告警
- Lombok 触发 `sun.misc.Unsafe::objectFieldOffset`（`database` 编译期，JDK 25 标记为 terminally deprecated）→ 需关注 Lombok 版本对 JDK 25 的支持。
- `api` 测试编译出现未检查/不安全操作提示（GBK 乱码），建议加 `-Xlint:unchecked` 复核 `ApiResourceTest`。

---

## D. 其他配置问题

**D.1 `qodana.yaml` 的 JDK 版本与 POM 不一致**
`qodana.yaml` 中 `projectJDK: "23"`，而 POM 编译目标是 **25**（构建日志 `javac [debug target 25]`）。静态检查会按 JDK 23 语言级别/API 分析，可能漏报或误报 JDK 25 相关用法。建议改为 25（或与 CI 使用的 JDK 对齐）。

**D.2 `monitor` 模块缺少数据源配置**
`monitor\src\main\resources\application.yaml` 中没有 `connectionURL`、`userId`、`password`、`driverClass` 这些键，而 `DatastoreFactory.init()` 是通过 `System.getProperty(...)` 读取它们的。也就是说 `monitor` 运行时必须外部提供 `-DconnectionURL=... -DuserId=... -Dpassword=... -DdriverClass=...`，否则初始化拿不到配置。建议：在 `application.yaml` 中补齐（配合环境变量/占位符），或改用 Quarkus 配置注入，避免隐式依赖 JVM 系统属性。

**D.3 `.gitignore` 与 `.gitattributes`**
- `.gitignore` **未忽略** `.mvn/`、`mvnw`、`mvnw.cmd` → 当前 `git status --porcelain` 有 3 条未跟踪记录（`.mvn/wrapper/maven-wrapper.properties`、`mvnw`、`mvnw.cmd`）。
- 仓库**没有 `.gitattributes`**：本次构建中 `javac` 输出的中文提示在控制台显示为 GBK 乱码，说明文件编码/换行在不同工具间不统一；建议加 `.gitattributes`（如 `* text=auto`、`*.sh text eol=lf`、`mvnw text eol=lf`、`mvnw.cmd text eol=crlf`、`*.java text eol=lf`）。
- `docs/env-check.md`（本报告）所在 `docs/` 目录此前不存在，创建后需确认是否纳入版本库。

**D.4 明文数据库凭据（已脱敏）**
`database_generator\src\main\resources\jdbc.properties` 中含硬编码凭据：

```properties
jdbc.username=****
jdbc.password=****   # 明文，已脱敏
```

该文件随仓库提交，虽然 `database_generator` 不在构建 reactor 中，但凭据已进入版本历史。建议：改为环境变量/外部文件（或 `-Djdbc.password=...` 传入）、把该文件加入 `.gitignore` 并提供 `jdbc.properties.example`，同时**轮换已泄露的密码**（历史提交中的值仍然有效则必须更换）。

**D.5 缺少 CI 与 IDE 辅助**
- 仓库无 `.github/workflows`，没有自动化流水线（构建/测试/检查全部依赖本地手工命令）。
- 本机 VS Code 未安装 Java / Maven 扩展；`.iml` 文件（`api\api.iml`、`monitor\monitor.iml`）来自 IntelliJ，但此前产出旧 `target/` 的 `C:\idea` 目录已不存在，这些 `.iml` 目前是过期残留，建议清理或明确其归属。

**D.6 控制台编码**
Windows 下 `javac` 的中文告警输出为 GBK，与 UTF-8 终端混用会出现乱码。可在 `MAVEN_OPTS` 追加 `-Dfile.encoding=UTF-8 -Duser.language=en`，或在 surefire/compiler 配置中统一编码。

---

## E. 待处理事项（按优先级）

**P0 —— 需要先做决定 / 有安全影响**
1. **Maven Wrapper 去留**：`.mvn/` + `mvnw` + `mvnw.cmd` 目前未跟踪。`distributionUrl` 已修正为 `apache-maven-3.9.12-bin.zip`（原 `apache-maven-3-bin.zip` 是 404）。二选一：`git add` 三者并提交（并实测 `mvnw -v`）；或删除这三个文件。不要保留半成品。
2. **明文密码处理**：`database_generator\src\main\resources\jdbc.properties` 脱敏 → 外部化 + 加入 `.gitignore` + 提供 `.example` + **轮换密码**（D.4）。

**P1 —— POM 正确性（影响所有模块）**
3. 删除 root `pom.xml` `<dependencies>` 中误写的 `maven-failsafe-plugin`（C.1）。
4. 新增 `<pluginManagement>`，锁定 surefire（database/util 3.2.5 vs monitor/api 3.5.6）、failsafe、jar、compiler、resources、clean 的版本（C.2）。
5. `quarkus-junit5` → `quarkus-junit`（C.6）。
6. log4j 版本统一：import `log4j-bom` 或移除 `log4j-to-slf4j` 的 2.26.0 硬编码（B.1）；同时决定 `mockito-core` 5.23.0 保留还是交回 BOM 的 5.21.0（B.2）。
7. 测试依赖（h2 / mockito-core / junit-pioneer / log4j-to-slf4j）从 root `<dependencies>` 下沉到 `dependencyManagement` + 模块显式引用（C.3）；修正 `database` 的日志依赖 scope（C.5）。

**P2 —— 质量与一致性**
8. `jacoco:report` 从 `test` 移到 `verify`（或对无测试模块跳过）（C.4）。
9. surefire 配置 mockito 为 `-javaagent`，避免 JDK 25 动态加载 agent 警告（C.8）。
10. `database_generator`：修正属性名 `mybatis-generator-lombok-plugin.version` → 与插件一致的命名，并决定是否纳入 `<modules>`（C.7）。
11. `qodana.yaml` 的 `projectJDK` 改为 25（D.1）；`monitor` 的 `application.yaml` 补齐 datasource 配置（D.2）。
12. 新增 `.gitattributes`，并在 `.gitignore` 中明确 `.mvn/`、`mvnw`、`mvnw.cmd`、`jdbc.properties` 的策略（D.3）。

**P3 —— 工程化**
13. 增加 `.github/workflows`（CI：`mvn -B clean verify`，缓存 `~/.m2`），因本机直连 Central 很慢，CI 上可能需镜像/缓存策略。
14. Git 推送凭据：`git config --global credential.helper manager` 或配置 SSH 密钥（A.3）。在此之前不要尝试 push。
15. 清理过期的 `api\api.iml`、`monitor\monitor.iml`；确认 `docs/env-check.md` 是否纳入版本库。

### 本次审计的未验证项 / 限制
- `mvn -o clean package`（完全离线完成打包）未单独实测；离线 `mvn -o test` 已通过，且依赖已全部下载到本地仓库，预期可行但未经证实。
- `mvnw` / `mvnw.cmd` 脚本未做端到端执行验证（未实际下载 Maven 3.9.12 发行包）。
- `database_generator` 未被任何构建覆盖（不在 reactor 中）。
- `git push` 未执行（凭据缺失）。
- 本报告仅基于静态审计 + 上述几次构建日志，未运行动态分析/依赖漏洞扫描（如 `dependency-check`、`jdeps`）。

---

## F. 修复记录（2026-12-20 按本报告执行）

验证结果（修复后）：

| 命令 | 结果 | 耗时 |
|---|---|---|
| `mvn -B clean verify`（走代理，下载 log4j-bom / log4j-slf4j2-impl / log4j-core 等新构件） | **BUILD SUCCESS** | 18.549 s |
| `mvn -o -B clean verify`（离线，缓存已暖） | **BUILD SUCCESS** | 10.865 s |

测试仍为 1（database）+ 2 + 5（api）= **8 个，0 失败**；`database` / `util` 的 surefire 已从 3.2.5 变为 **3.5.6**（全构建统一）。

| 报告项 | 修复动作 | 涉及文件 |
|---|---|---|
| P0-1 Maven Wrapper | 保留 wrapper（不加入 `.gitignore`）；`.gitattributes` 固定 `mvnw` eol=lf、`mvnw.cmd` eol=crlf。`mvnw` 端到端下载仍未实测 | `.gitattributes` |
| P0-2 / D.4 明文凭据 | `jdbc.properties` 内容改为占位符 + 注释，加入 `.gitignore`，并 `git rm --cached` 停止跟踪（工作区文件保留）；新增 `jdbc.properties.example` 模板。**历史中的旧密码仍需人工轮换** | `database_generator/src/main/resources/jdbc.properties`、`jdbc.properties.example`、`.gitignore` |
| C.1 | 删除 root `<dependencies>` 里误写的 `maven-failsafe-plugin` | `pom.xml` |
| C.2 | 新增 root `<pluginManagement>`：锁定 `maven-clean-plugin 3.2.0`、`maven-resources-plugin 3.3.1`、`maven-compiler-plugin 3.15.0`（含 encoding + Lombok annotationProcessorPaths）、`maven-jar-plugin 3.4.1`、`maven-surefire-plugin 3.5.6`、`maven-failsafe-plugin 3.5.6`；`api`/`monitor` 移除重复的 `<version>` 声明 | `pom.xml`、`api/pom.xml`、`monitor/pom.xml` |
| P1-5 / C.6 | `io.quarkus:quarkus-junit5` → `io.quarkus:quarkus-junit`；构建日志中 relocation 警告消失 | `api/pom.xml`、`monitor/pom.xml` |
| B.1 | root 引入 `org.apache.logging.log4j:log4j-bom:${log4j.version}`（`2.25.4`，与 quarkus-bom 托管的 log4j-api 对齐），统一管理 log4j 构件；删除未被引用的 `log4j-to-slf4j:2.26.0`（以及未被引用的 `junit-pioneer:2.3.0`） | `pom.xml` |
| B.2 | `mockito-core` 保留项目版本 `5.23.0`，移入 root `<dependencyManagement>`（属性 `mockito.version`），加注释说明"刻意高于 quarkus-bom 的 5.21.0"，由 `api` 模块显式声明 | `pom.xml`、`api/pom.xml` |
| C.3 | 测试依赖从 root `<dependencies>` 全部下沉：`h2`、`junit-jupiter`（含 engine）进 `database`（test）；`mockito-core` 进 `api`（test）；root 中不再有继承给所有模块的测试依赖 | `pom.xml`、`database/pom.xml`、`api/pom.xml` |
| C.5 | `database` 的 `log4j-api` 由 `test` 改为默认（compile）scope；`database` 测试新增 `log4j-slf4j2-impl`（test，版本由 log4j-bom 管理）。构建日志中的 `SLF4J(W): No SLF4J providers were found` 已消失 | `database/pom.xml` |
| C.4 | `jacoco:report` 绑定阶段由 `test` 改为 `verify`（`mvn verify` 时 database/api 正常出报告：`Analyzed bundle 'database' with 1 classes`、`'api' with 2 classes`；无测试模块仍有 skip 提示） | `pom.xml` |
| C.8 | surefire `<argLine>@{argLine} -javaagent:${settings.localRepository}/org/mockito/mockito-core/${mockito.version}/mockito-core-${mockito.version}.jar</argLine>`：保留 jacoco `prepare-agent` 注入的 `argLine`，显式挂载 Mockito agent。日志中 `Mockito is currently self-attaching` / 动态 agent 警告已消失，测试全部通过 | `pom.xml` |
| C.7 | 属性改名：`mybatis-generator-maven-plugin.version`（1.4.2，控制插件）+ `mybatis-generator-lombok-plugin.version`（1.0，控制插件依赖）；新增 root profile `database-generator` 把 `database_generator` 纳入 reactor（默认构建仍不构建）。**`mybatis-generator:generate` 未实际运行** | `database_generator/pom.xml`、`pom.xml` |
| D.1 | `projectJDK: "23"` → `"25"` | `qodana.yaml` |
| D.2 | `monitor` 的 `application.yaml` 增加 `lark.datasource.*`（`${LARK_DB_URL:默认}` / `${LARK_DB_USER:lark}` / `${LARK_DB_PASSWORD:}` / `${LARK_DB_DRIVER:org.postgresql.Driver}`）；`MonitorListener.onStart` 读取 Quarkus 配置并调用新增的 `DatastoreFactory.init(connectionURL, userId, password, driverClass)`，未配置时回退到 `System.getProperty`（README 中 `-DconnectionURL=...` 的用法保持兼容；`DatastoreFactory.init()` 无参重载保留）。monitor 无自动化测试，仅经编译 + Quarkus 构建验证 | `monitor/src/main/resources/application.yaml`、`MonitorListener.java`、`database/.../DatastoreFactory.java` |
| D.3 | 新增 `.gitattributes`（`*.cmd`/`*.bat` eol=crlf、`mvnw`/`*.sh` eol=lf）；`.gitignore` 增加 `database_generator/src/main/resources/jdbc.properties` | `.gitattributes`、`.gitignore` |
| D.5 / E-13 | 新增 `.github/workflows/ci.yml`（JDK 25 temurin + maven 缓存 + `mvn -B --no-transfer-progress clean verify`）；删除未被跟踪的过期 `api/api.iml`、`monitor/monitor.iml` | `.github/workflows/ci.yml` |
| C.9 | **未处理**：Lombok `sun.misc.Unsafe::objectFieldOffset` 告警、`ApiResourceTest` 未检查操作提示仍存在（信息性告警，不影响构建） | — |
| E-14 | **未处理**：Git 推送凭据未配置，未执行 `git push` | — |

修复后 `git status --porcelain` 快照（未提交）：

```
 M .gitignore
 M api/pom.xml
 M database/pom.xml
 M database/src/main/java/lark/island/database/util/DatastoreFactory.java
 M database_generator/pom.xml
D  database_generator/src/main/resources/jdbc.properties   (git rm --cached，工作区文件仍在)
 M monitor/pom.xml
 M monitor/src/main/java/lark/island/monitor/MonitorListener.java
 M monitor/src/main/resources/application.yaml
 M pom.xml
 M qodana.yaml
?? .gitattributes
?? .github/
?? .mvn/
?? database_generator/src/main/resources/jdbc.properties.example
?? docs/
?? mvnw
?? mvnw.cmd
```

### 修复后仍未验证 / 遗留

- `mvnw` / `mvnw.cmd` 端到端（实际下载 Maven 发行包）仍未实测；离线 `mvn -o clean verify` 已验证通过。
- `database_generator`：仅在 `-Pdatabase-generator` 下进入 reactor；`mybatis-generator:generate` 未运行（需要本地 PostgreSQL 且在本地 `jdbc.properties` 填入真实密码）。
- `database_generator/src/main/resources/jdbc.properties` 的旧密码仍在 Git 历史中，**必须轮换**。
- `monitor` 的数据源注入路径（`lark.datasource.*` → `DatastoreFactory.init(...)`）无自动化测试覆盖，建议补一个 `@QuarkusTest`。
- 变更尚未提交；提交前请先决定 wrapper 是否入库（本次保留）并配置推送凭据。
- 本机 PowerShell 的 shell 集成不稳定（多数命令返回 exit 1 但日志可读），以上结论以 `mvn` 日志为准。



