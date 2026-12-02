# 成员 B 第二周交付说明

数据库基线：A/B 联合确认的 `schema-contract.md` v1.1。

## 已完成

- 建立 `User`、`Movie`、`Hall`、`Seat`、`Screening` Java 实体以及对应状态枚举。
- 实现 `UserDAO`、`MovieDAO`、`HallDAO`、`SeatDAO`、`ScreeningDAO`。
- 实现场次座位初始化 DAO；新增场次时在同一事务中完成时间冲突检查、场次插入和全部启用座位初始化。
- 实现电影列表、按电影和日期查询场次、查询场次可售座位。
- 命令行支持数据库连接测试、电影/场次/可售座位查询、管理员新增电影和场次，以及电影/场次状态维护。
- 电影和场次状态修改通过 Service 层白名单校验，并使用“当前状态匹配”条件更新，拒绝非法回退、终态修改和并发覆盖。
- JDBC 全部使用 `PreparedStatement` 和 try-with-resources；金额、日期、日期时间分别映射为 `BigDecimal`、`LocalDate`、`LocalDateTime`。
- 已完成 `BookingService` 事务边界、条件锁座、死锁处理、回滚条件和并发测试场景设计，代码实现留到第三周。

## 测试结果

在临时 MySQL 8.4 空库中依次执行 `create_tables.sql`、`insert_data.sql` 后运行集成测试：

以下“5 项通过”是在明确设置 `CINEMA_RUN_DB_TESTS=true` 并指向独立测试库后取得的结果。直接运行 `mvn test` 时数据库集成测试不会执行，这是为了避免误写开发库。

- 5 项集成测试全部通过，0 failure、0 error；每项包含多个断言路径。
- 覆盖正常查询、空结果、用户/电影/影厅唯一约束、场次外键失败、排片时间冲突、可售座位数量，以及电影/场次全部合法和非法状态流转。
- 验证新增场次后会自动生成 10 条 `AVAILABLE` 场次座位记录。
- 命令行实测可列出电影、查询指定日期场次，并返回场次 3 的 8 个可售座位。

测试类：`src/test/java/edu/course/cinema/dao/CoreDaoIntegrationTest.java`。

## 第二周结束时的边界（第三周进展已补充）

- 第二周尚未实现的 `OrderDAO`、`TicketDAO` 和完整 `SeatOccupancyDAO` 写操作，现已在第三周完成。
- 第二周尚未实现的购票、支付状态、并发锁座与整单退票事务，现已在第三周完成并通过测试。
- 登录鉴权和根据用户角色隐藏管理员菜单不属于当前三周课程范围。

本文件保留第二周阶段记录；项目最终完成状态以 `week3-b-delivery.md` 和 README 为准。
