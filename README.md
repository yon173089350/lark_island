# Lark Island

**English** | [简体中文](README.zh-CN.md)

[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=yon173089350_lark_island&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=yon173089350_lark_island)

A multi-module service built on **Quarkus 4.0.2 / Java 25**:

- `monitor`: schedules monitoring jobs from cron configuration stored in the database (Quarkus Scheduler + MyBatis + PostgreSQL).
- `api`: exposes a single `POST /api/{reqId}` endpoint that routes each request to the matching request handler.

The project is organized in **DDD (Domain-Driven Design)** layers: the domain model and use cases do not depend on any framework, while persistence, scheduling and other technical details are implemented in the infrastructure layer behind ports (interfaces) and wired together by CDI.

## Tech Stack

| Category | Choice |
| --- | --- |
| Language / Build | Java 25, Maven multi-module, Maven Wrapper (`mvnw`) |
| Framework | Quarkus 4.0.2 (`quarkus-rest-jsonb`, `quarkus-quartz`, `quarkus-config-yaml`) |
| Persistence | MyBatis 3.6.0, HikariCP 7.0.2, PostgreSQL 42.7.15 (H2 for tests) |
| Logging | Log4j2 (`log4j-api` 2.26.1 + `log4j2-jboss-logmanager`, Lombok `@Log4j2`) |
| Tooling | Lombok 1.18.46, Gson |
| Testing | JUnit 6 (`quarkus-junit`), Mockito 5.24.0, JaCoCo 0.8.14 |
| Code quality | SonarCloud (Automatic Analysis, no scanner/token) |

## Modules and Bounded Contexts

| Module | Bounded context / role | Contents |
| --- | --- | --- |
| `api` | Edge context (inbound adapter) | REST resource, request dispatcher application service, request handler port and implementation |
| `monitor` | Monitoring & scheduling context (core domain) | Job aggregate and value objects, repository/scheduler ports, trigger and registration use cases, MyBatis/Quarkus adapters |
| `database` | Persistence infrastructure (shared) | `monitor_job` row record `MonitorJobRecord`, MyBatis mapper interface and XML, `DatastoreFactory` |
| `util` | Shared kernel | `TimeZoneEnum` (country/region code → time zone) |
| `database_generator` | Development-time tool | MyBatis Generator configuration; excluded from the default build, enabled via the `database-generator` profile |

## DDD Layers and Dependency Rules

```
interfaces (REST / startup entry points)
      │
      ▼
application (use cases, ports) ──────▶ domain (aggregates, value objects, repository ports)
      ▲                                   ▲
      │                                   │ implements ports (dependency inversion)
infrastructure (MyBatis, Quarkus Scheduler, config, startup wiring)
```

- `domain`: plain Java, depends only on the JDK and the shared kernel `util`; no Quarkus/MyBatis/Lombok.
- `application`: orchestrates use cases against the `domain` model and port interfaces; unaware of concrete technologies.
- `infrastructure`: implements the ports defined by `domain`/`application` and hosts framework details (MyBatis, Quarkus Scheduler, MicroProfile Config).
- `interfaces`: outermost entry points; only translate protocols (HTTP, startup events) and call `application` services.

## Directory Layout (Core)

```
monitor/src/main/java/lark/island/monitor
├── domain
│   ├── model              MonitorJob (aggregate root), JobId, CronSchedule, OncePerDuration
│   └── repository         MonitorJobRepository (repository port)
├── application
│   ├── JobRegistrationService   registers all cron schedules at startup
│   ├── JobTriggerService        triggers a job under a row lock
│   └── port/JobScheduler       scheduler port
└── infrastructure
    ├── persistence        MyBatisMonitorJobRepository, MonitorJobTranslator
    ├── scheduling         QuarkusJobScheduler
    ├── config             DatasourceSettings
    └── startup            MonitorStartupListener

api/src/main/java/lark/island/api
├── application
│   ├── ApiRequestDispatcher     routes by reqId
│   ├── handler                  DashboardRequestHandler (@Named("dashboardService"))
│   └── port/RequestHandler      request handler port
└── interfaces/rest              ApiResource (POST /api/{reqId}), dto/ApiResp

database/src/main/java/lark/island/database
├── record/MonitorJobRecord      table row record (persistence model)
├── mapper/MonitorJobMapper      MyBatis mapper (XML under resources/lark/island/database/mapper)
└── util/DatastoreFactory        SqlSessionFactory / connection pool bootstrap
```

## monitor: Monitoring & Scheduling Context

### Domain Model

- **`MonitorJob` (aggregate root)**: holds `JobId`, `CronSchedule`, `OncePerDuration`, `holdStartTime`/`holdEndTime`, `lastTrigTime`.
  - `claim(now)`: tries to claim the current period — if the job has not been triggered in this period, records `lastTrigTime = now` and returns `true`; otherwise returns `false`.
  - `isDueAt(now)`: true when `lastTrigTime` is null, or when `lastTrigTime` is not later than the start of the period containing `now` in the job's time zone (i.e. the current period has not been triggered yet).
  - `zoneId()`: resolves the time zone from `countryRegionCode` via `TimeZoneEnum`; unknown codes throw.
- **`JobId` (value object)**: `jobId + countryRegionCode`; provides the log label `jobA-HK` and the scheduler job name `jobA_HK_0`.
- **`CronSchedule` (value object)**: a non-null, non-blank list of cron expressions (persisted as a JSON array).
- **`OncePerDuration` (value object)**: period unit (a `ChronoUnit` such as `MINUTES`/`HOURS`/`DAYS`); computes the start of the current period.

### Ports and Adapters

| Port (defined in the inner layers) | Adapter (infrastructure) | Notes |
| --- | --- | --- |
| `domain.repository.MonitorJobRepository` | `MyBatisMonitorJobRepository` | `findAll()`; `executeLocked(jobId, work)` runs `SELECT ... FOR UPDATE SKIP LOCKED` in a single transaction, writes back and commits when `work` returns `true`, otherwise rolls back to release the row lock; returns `Optional.empty()` when the job is not found |
| `application.port.JobScheduler` | `QuarkusJobScheduler` | Registers jobs with the Quarkus `Scheduler` and exposes descriptions of the registered jobs |

`MonitorJobTranslator` converts bidirectionally between the MyBatis row record `MonitorJobRecord` and the domain aggregate `MonitorJob` (including Gson parsing/serialization of `cron_json` ↔ `CronSchedule`). The domain model knows nothing about MyBatis-generated classes, and row records never leak into the use-case layer.

### Application Services

- **`JobRegistrationService.registerAll()`**: loads all jobs and registers one scheduled job per cron expression (named `jobId_countryRegionCode_index`); when due, it calls `JobTriggerService.trigger(jobId)`.
- **`JobTriggerService.trigger(jobId)`**: calls `job.claim(now)` under the row lock provided by `repository.executeLocked`; in a multi-instance deployment, only one instance can claim the same period and write back `last_trig_time`. The time source is a `Clock` injected via the constructor so tests can fix the time.

### Startup Wiring

`MonitorStartupListener` observes `StartupEvent`: it loads the datasource settings via `DatasourceSettings.load()` and calls `DatastoreFactory.init(...)`, then runs `JobRegistrationService.registerAll()`. `application.yaml` sets `quarkus.scheduler.start-mode: FORCED` so the scheduler is ready when the startup event fires.

### Database Table `monitor_job`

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

## api: Edge Context

- Endpoint: `POST /api/{reqId}` (`ApiResource`). Request headers are flattened into a single-valued map and handed to `ApiRequestDispatcher`.
- Routing convention: `ApiRequestDispatcher` looks up a `RequestHandler` implementation by the CDI bean name `<reqId>Service`:
  - `POST /api/dashboard` → `@Named("dashboardService") DashboardRequestHandler` (currently a placeholder returning `null`).
- Response body `ApiResp`: `{ "timestamp": ..., "error": ..., "context": ... }`; any exception thrown by a handler is logged and returned as `400 Bad Request` with the exception message in `error`.
- Adding a handler: implement `RequestHandler` under `api/application/handler` and annotate it with `@ApplicationScoped` and `@Named("<reqId>Service")`; `ApiResource` needs no changes.

## database / util / database_generator

- `database`: persistence infrastructure. `MonitorJobRecord` is the row record for `monitor_job` (`@Data @Builder`); `MonitorJobMapper` provides `selectByPrimaryKey`, `selectByPrimaryKeySkipLocked`, `selectAll` and `updateByPrimaryKey`. `DatastoreFactory` initializes the HikariCP pool and the MyBatis `SqlSessionFactory` (`init(url, user, pwd, driver)`, plus a no-arg `init()` that reads system properties for tests).
- `util`: shared kernel containing only `TimeZoneEnum` (`HK → Asia/Hong_Kong`, `UK → Europe/London`).
- `database_generator`: MyBatis Generator 2.0.0 (`MyBatis3Simple` + Lombok plugin). The configuration uses the 2.0.0 element names `modelGenerator` / `clientGenerator` and targets package `lark.island.database.record` with `domainObjectName="MonitorJobRecord"`, so generated code matches the row record/mapper in the repository. After regenerating, verify that the mapper still covers the `skip locked` query (that statement is hand-maintained and must be restored/kept after generation).

## Configuration

### monitor Datasource

Resolution order: **`lark.datasource.*` (Quarkus config / environment variables) > JVM system properties**. `application.yaml` provides the defaults:

```yaml
lark:
  datasource:
    connection-url: ${LARK_DB_URL:jdbc:postgresql://127.0.0.1:5432/lark}
    user-id: ${LARK_DB_USER:lark}
    password: ${LARK_DB_PASSWORD:}
    driver-class: ${LARK_DB_DRIVER:org.postgresql.Driver}
```

| Environment variable | Config key | Description |
| --- | --- | --- |
| `LARK_DB_URL` | `lark.datasource.connection-url` | JDBC URL |
| `LARK_DB_USER` | `lark.datasource.user-id` | Username |
| `LARK_DB_PASSWORD` | `lark.datasource.password` | Password (empty by default) |
| `LARK_DB_DRIVER` | `lark.datasource.driver-class` | JDBC driver class |

Only when the values above are missing or blank does it fall back to JVM system properties (e.g. local tests or when `application.yaml` is not loaded):

```properties
connectionURL=jdbc:h2:mem:test
userId=sa
password=sa
driverClass=org.h2.Driver
```

## Build and Run

Prerequisites: JDK 25 and Maven 3.9+ (or the bundled `mvnw` / `mvnw.cmd`).

```bash
# Full build + unit tests + JaCoCo coverage report (verify phase writes target/site/jacoco/index.html)
mvn -B clean verify
mvn -o -B clean verify          # offline mode

# Local development (install dependency modules into the local repository first, then start dev mode)
mvn -B install -DskipTests
mvn -pl api quarkus:dev
mvn -pl monitor quarkus:dev

# Run the built artifacts
java -jar api/target/api-1.0.0-runner.jar
java -jar monitor/target/monitor-1.0.0-runner.jar
```

### Pre-commit Hook and SonarCloud Analysis

SonarCloud analyses the repository with **Automatic Analysis**: SonarQube Cloud reads the code directly from GitHub on every push to `main` and on pull requests. Nothing is uploaded by the build, so no token is needed locally or in GitHub — neither the CI workflow nor the hook talks to SonarCloud. Automatic Analysis and CI-based analysis (scanner uploads) are mutually exclusive, so do not run a SonarCloud scanner while it is enabled.

One-time setup per clone enables the pre-commit hook, which runs the same build as CI before the commit is created:

```powershell
git config core.hooksPath .githooks   # once per clone, enables .githooks/pre-commit
```

The hook runs `mvn -B --no-transfer-progress clean verify` (compilation, unit tests and the JaCoCo report under `target/site/jacoco/index.html`) through Git's POSIX shell (Git Bash on Windows) and falls back to `./mvnw` when `mvn` is not on the PATH. Bypass it for a single commit with `SKIP_PRECOMMIT=1 git commit ...` or `git commit --no-verify`.

Things to know:

- Automatic Analysis does not import code coverage, so the SonarCloud project has no coverage metric and the `Sonar way` Quality Gate condition on new-code coverage is not evaluated; open `target/site/jacoco/index.html` after `mvn -B clean verify` for coverage. The repository keeps no `.sonarcloud.properties`, so the analysis runs with the SonarCloud defaults: no exclusions, which means the MyBatis Generator output (`lark/island/database/record`, `lark/island/database/mapper`) counts toward the duplication metric like any other code, and the default UTF-8 source encoding, which is correct because every file in the analysis scope is plain ASCII. Add the file back if either assumption changes; Automatic Analysis reads it only from the default branch and does not support wildcards there, so any exclusion must list files by exact path.
- Results are listed in the SonarCloud UI or anonymously through `https://sonarcloud.io/api/issues/search?componentKeys=yon173089350_lark_island&resolved=false`. Fix the reported issues, rerun the local build, then commit and push; Automatic Analysis re-analyses `main` and the pull request branches.
- No Actions secret is needed: neither the workflow nor the hook reads one (searching for `secrets.` under `.github` returns nothing), and the former `SONAR_TOKEN` secret has been deleted from **Settings > Secrets and variables > Actions**. To get coverage back on SonarCloud later, switch Automatic Analysis off under the project's **Administration > Analysis Method** and move to CI-based analysis with a token again (the scanner plugin and the `sonar.*` properties would have to be restored in the root `pom.xml`, together with a new `SONAR_TOKEN` secret).
- **SonarQube for VS Code** in standalone mode shows issues while editing without any token; Connected Mode would require a token and is not needed here.

### Database Code Generation

`database_generator` is excluded from the default build; enable it through the `database-generator` profile. It requires a local PostgreSQL instance (database name `lark`):

```bash
cp database_generator/src/main/resources/jdbc.properties.example database_generator/src/main/resources/jdbc.properties
# Edit jdbc.properties and fill in the real password (the file is ignored by .gitignore; never commit it)

mvn -Pdatabase-generator -f database_generator/pom.xml mybatis-generator:generate
```

Generated models are written to `database/src/main/java/lark/island/database/record` (class `MonitorJobRecord`) and the mapper to `lark.island.database.mapper`. `selectByPrimaryKeySkipLocked` (`FOR UPDATE SKIP LOCKED`) must be kept/verified after generation.

## Tests

| Module | Test class | Coverage |
| --- | --- | --- |
| `database` | `DatastoreFactoryTest` | H2 table creation + mapper query/update/SkipLocked statement |
| `monitor` | `MonitorJobTest` (8) | Aggregate `claim`/`isDueAt` period rules, value object validation and naming |
| `monitor` | `JobTriggerServiceTest` (3) | First trigger with a fixed `Clock`, same-period skip, job not found |
| `monitor` | `JobRegistrationServiceTest` (3) | One scheduled job per cron expression; callback goes through `JobTriggerService` |
| `monitor` | `MyBatisMonitorJobRepositoryTest` (4) | H2 integration: row record ↔ aggregate mapping, `executeLocked` commit/rollback/not-found |
| `api` | `ApiResourceTest` (2) | 200 + `ApiResp` on success; 400 + `error` on exception |
| `api` | `ApiRequestDispatcherTest` (1) | Selects the handler by `<reqId>Service` and delegates |
| `api` | `DashboardRequestHandlerTest` (5) | Placeholder handler returns `null` for every kind of input |

27 tests in total; `mvn -B clean verify` passes completely. Mockito runs through the surefire `-javaagent` configured in `api/pom.xml` (the only module whose tests use Mockito), and JaCoCo is injected via `@{argLine}`; the two coexist.

## CI and Code Quality

- `.github/workflows/ci.yml`: on push to `main` / pull requests, runs `mvn -B --no-transfer-progress clean verify` on JDK 25 (temurin). No SonarCloud scanner runs here and no secret is used, so the workflow only declares `permissions: contents: read`.
- SonarCloud: project `yon173089350_lark_island`, organization `larkworld` (the organization *key*; `yon173089350` is only its display name), host `https://sonarcloud.io`. The analysis is performed by **Automatic Analysis** on the SonarCloud side (enabled under the project's **Administration > Analysis Method**): it reads the repository from GitHub on pushes to `main` and on pull requests, needs no token, and produces no coverage data (JaCoCo runs in the local build and in CI only). No `.sonarcloud.properties` is kept in the repository, so the SonarCloud defaults apply: no exclusions (the MyBatis Generator output stays in the duplication metric) and UTF-8 source encoding (every file in the analysis scope is plain ASCII); Java Automatic Analysis does not support `sonar.sources`, `sonar.tests`, `sonar.inclusions` or `sonar.test.inclusions` and limits analysis to projects with at most 10 MB of Java code. The sonar-maven-plugin and the `sonar.*` properties were removed from the root `pom.xml`, and Automatic Analysis must not be combined with CI-based (scanner) analysis.

## Conventions and Notes

- **Dependency direction**: `domain` must not depend on Quarkus/MyBatis/Lombok; `application` depends only on `domain` and ports; framework-specific code belongs in `infrastructure`; HTTP/startup entry points belong in `interfaces` or the corresponding `startup` package.
- **Row records vs domain model**: never pass `database.record.*` into the use-case layer; always convert through `MonitorJobTranslator`.
- **surefire `argLine`**: the Mockito `-javaagent` lives in `api/pom.xml` only, because a root-level `argLine` would also point modules that do not declare `mockito-core` (e.g. `database`) at a jar that may not be present yet. Keep `@{argLine}` in it to pass through the JaCoCo injection, otherwise coverage data and the Mockito agent stop working.
- **Version properties**: `log4j.version` and `mockito.version` in the root `pom.xml` are aligned with the versions managed by `quarkus-bom` (4.0.2: log4j-api 2.26.1, mockito-core 5.24.0); `mockito.version` stays pinned because the surefire `-javaagent` path uses it. Re-evaluate them when upgrading Quarkus.
- **Credential security**: `jdbc.properties` has been removed from version control and added to `.gitignore`; inject the password via the `LARK_DB_*` environment variables in production. If a real password ever entered Git history, rotate it immediately.
- **Model fields**: `holdStartTime`/`holdEndTime` are kept in both the aggregate and the row record; the current trigger rule only uses `oncePerDuration` and `lastTrigTime`.
- **Not yet covered**: there is no `@QuarkusTest` for the monitor datasource startup wiring; `DashboardRequestHandler` is a placeholder awaiting a real query use case.

