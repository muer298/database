# SQL 目录

数据库契约版本为 **v1.1**（见 `docs/schema-contract.md`）。四份脚本用途如下：

- `create_tables.sql`：创建 `cinema_ticket` 数据库、8 张表、主键/外键/唯一/检查约束和索引。
- `insert_data.sql`：初始化测试数据，每张核心表不少于 10 条记录，并初始化场次座位占用。
- `query.sql`：第 2 周按课程要求编写的单表、连接、分组、嵌套和综合查询，共 8 条。
- `verify_transactions.sql`：第 3 周成员 A 的事务验证脚本，16 项覆盖唯一约束、外键、CHECK、回滚与业务闭环。

## 初始化

使用有建库权限的 MySQL 账号执行：

```bash
mysql -u root -p < sql/create_tables.sql
mysql -u root -p < sql/insert_data.sql
mysql -u root -p < sql/query.sql
```

也可以在 IntelliJ IDEA 的数据库控制台中按顺序执行三个文件。

## 脚本要点

- `create_tables.sql` 中 `movies.release_date` 为 `NOT NULL`，保证 `(title, release_date)` 组合唯一约束生效（v1.1 变更）。
- `insert_data.sql` 按外键依赖顺序插入：先基础表（用户、电影、影厅、座位），再场次、订单、座位占用，最后电影票；每张票都有对应的 `seat_occupancies` 记录，避免外键失败。
- `insert_data.sql` 面向由 `create_tables.sql` 新建的空测试库；同一套测试数据可重复执行，但不要在已混入其他业务数据且主键可能冲突的库中执行。
- `query.sql` 的 8 条查询覆盖：单表条件查询 2 条、多表连接查询 2 条、分组统计 1 条、嵌套查询 2 条、复杂业务查询 1 条。
- `verify_transactions.sql` 定义 16 项验证：预期失败的写入用 `EXIT HANDLER` 捕获（报错记 PASS），所有写入验证以 `ROLLBACK` 结束，不污染测试数据；结果写入 `ENGINE=MEMORY` 临时表，最后统一输出 PASS/FAIL 汇总，执行完自动删除临时存储过程。验证结论见 `docs/week3-a-verification.md`。

## 第 3 周事务验证

在已执行 `create_tables.sql` 和 `insert_data.sql` 的库上运行：

```bash
mysql -u root -p --default-character-set=utf8mb4 < sql/verify_transactions.sql
```

或在 `mysql>` 中使用 `source sql/verify_transactions.sql`。脚本最后的汇总 SELECT 即为验收截图内容，正常应为 16 项全部 PASS。

## 注意事项

- 脚本不会删除已有表或历史数据，但测试数据使用固定主键，仅适用于课程项目的独立测试库。
- 表已存在但结构不同时，不要强行覆盖，应先由 A、B 确认迁移方案。
- 应用程序密码只能通过环境变量设置，不得写入 SQL、Java 源码或 Git 仓库。
- 执行截图保存在 `docs/` 下：第 2 周为建表/数据/查询，第 3 周为 `verify_transactions.sql` 的 16 项验证汇总。
