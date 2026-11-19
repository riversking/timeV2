# 数据库基线与迁移

## 基线

`sql/baseline/` 为 2026-11-18 从各库实际结构导出的完整基线（`CREATE TABLE IF NOT EXISTS`，含 Spring Batch / Quartz 系统表），仅作归档参考：

| 文件 | 数据库 | Flyway 归属服务 |
|---|---|---|
| timer_admin_baseline.sql | timer_admin | user-server |
| timer_nba_baseline.sql | timer_nba | nba-server |
| timer_approval_baseline.sql | timer_approval | approval-server |
| timer_batch_baseline.sql | timer_batch | timer-batch |
| timer_moment_baseline.sql | timer_moment | moment-server |

## Flyway 已启用（rivers-core 统一装配）

各归属服务的 `src/main/resources/db/migration/V1__baseline.sql` 即上表基线的副本，
启动时由 rivers-core 的 `FlywayMigrationRunner` 执行（兼容 `spring.r2dbc.*` 与 `spring.datasource.*`）：

- **现有库**（非空、无 `flyway_schema_history`）：自动以版本 1 建立基线，**不会重复执行 V1**；
- **新库**（空库）：启动时执行 V1，直接得到完整结构，无需手工导入基线；
- 迁移失败会阻断服务启动，避免以不完整结构对外提供服务。

行为由以下配置控制（默认值见括号）：

```yaml
rivers:
  flyway:
    enabled: true                 # 每个归属服务在 application.yml 中开启
    locations: classpath:db/migration
    baseline-version: "1"
    table: flyway_schema_history
```

`im-server` 与 `user-server` 共用 `timer_admin`，Flyway **只在 user-server 开启**，避免两个服务对同一历史表写入不同 V1 校验和。

## 变更约定

- 后续 DDL 变更在**归属服务**的 `db/migration/` 新增 `VyyyyMMddHHmm__desc.sql`，同时提交代码；禁止只改库。
- `V1__baseline.sql` 已执行后不可修改（Flyway 校验和不一致会导致启动失败）。
- 回滚通过新增补偿脚本完成，不修改历史脚本。
- 索引/DDL 大表变更遵循低峰执行与锁表评估（必要时 gh-ost）。
- 手工 SQL（`sql/*.sql`）仅用于一次性运维/数据修复，常规结构变更走迁移脚本。