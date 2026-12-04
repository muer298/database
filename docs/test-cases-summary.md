# 测试用例汇总表（第 1～4 周）

- 整理人：成员 A
- 整理日期：2026-12-04
- 用途：满足第四周周末验收「至少 10 个测试用例」要求
- 合计：**25 项**（成员 A 的 16 项 SQL 验证 + 成员 B 的 9 项 Java 集成测试），全部有实跑记录与截图/日志证据

## 一、用例来源与统计

| 来源 | 用例数 | 执行环境 | 证据文件 |
|---|---|---|---|
| 成员 A：`sql/verify_transactions.sql` | 16 | MySQL 8.4 兼容环境，`source` 执行 | `docs/week3-verification-result.png`、`docs/week3-a-verification.md` |
| 成员 B：`CoreDaoIntegrationTest.java` | 5 | MySQL 8.4 独立测试库，`CINEMA_RUN_DB_TESTS=true` + `mvn test` | `docs/week2-b-delivery.md`、`docs/week3-b-delivery.md` |
| 成员 B：`BookingRefundIntegrationTest.java` | 4 | 同上 | `docs/week3-b-delivery.md` |

> 执行结果：A 的 16 项全部 PASS、0 FAIL；B 的 9 项 0 failure、0 error、0 skipped。

---

## 二、成员 A：SQL 验证用例（TC-01 ～ TC-16）

| 编号 | 类别 | 验证项 | 预期 | 实际结果 | 结论 |
|---|---|---|---|---|---|
| TC-01 | 唯一约束 | 占用表主键列 | `screening_id,seat_id` | `screening_id,seat_id` | PASS |
| TC-02 | 唯一约束 | 重复占用记录被拒绝 | 主键冲突(1062) | 已拒绝 | PASS |
| TC-03 | 唯一约束 | 重复锁座第二次影响行数 | 第一次=1,第二次=0 | 第一次=1,第二次=0 | PASS |
| TC-04 | 外键一致性 | 占用指向不存在场次 | 外键拒绝(1452) | 已拒绝 | PASS |
| TC-05 | 外键一致性 | 票指向不存在占用 | 复合外键拒绝 | 已拒绝 | PASS |
| TC-06 | 外键一致性 | 删除有座位的影厅 | RESTRICT 拒绝 | 已拒绝 | PASS |
| TC-07 | 非法数据 | 用户状态非法值 | CHECK 拒绝 | 已拒绝 | PASS |
| TC-08 | 非法数据 | AVAILABLE 占用带订单号 | CHECK 拒绝 | 已拒绝 | PASS |
| TC-09 | 非法数据 | 场次票价为负 | CHECK 拒绝 | 已拒绝 | PASS |
| TC-10 | 非法数据 | 结束时间早于开始时间 | CHECK 拒绝 | 已拒绝 | PASS |
| TC-11 | 非法数据 | 上映日期为 NULL | NOT NULL 拒绝 | 已拒绝 | PASS |
| TC-12 | 事务回滚 | 中途失败整单回滚 | 两步均无残留 | 残留票数=0 | PASS |
| TC-13 | 业务闭环 | 购票后四表状态一致 | PAID/2票/100元/2座SOLD | PAID/2票/100.00元/2座SOLD | PASS |
| TC-14 | 业务闭环 | 退票后状态与快照保留 | REFUNDED/快照保留/AVAILABLE+NULL | REFUNDED/REFUNDED(1,1)/AVAILABLE+NULL | PASS |
| TC-15 | 查询一致性 | 退款票不计入票房 | 差额=退款票金额且退款样本>0 | 全票672.00,有效票627.00,退款1张45.00,差额45.00 | PASS |
| TC-16 | 查询一致性 | 上座率分母口径 | seats实际数=10(非120) | 实际座位=10,排×列=120 | PASS |

对应脚本：`sql/verify_transactions.sql`（写入类验证全部事务回滚，可重复执行，不污染测试数据）。

---

## 三、成员 B：Java 集成测试用例（TC-17 ～ TC-25）

| 编号 | 测试方法 | 覆盖点 | 预期 | 实测 | 结论 |
|---|---|---|---|---|---|
| TC-17 | `movieDaoCoversNormalEmptyAndUniqueConstraintPaths` | 电影 DAO 正常/空结果/唯一约束/状态流转白名单 | 合法操作成功，非法状态与重复插入被拒 | 全部断言通过 | PASS |
| TC-18 | `screeningAndSeatQueriesCoverConflictAndAvailability` | 场次时间冲突、空结果、可售座位查询 | 冲突存在、空结果返回空、可售 8 座 | 全部断言通过 | PASS |
| TC-19 | `userDaoCoversLookupInsertStatusAndUniqueConstraint` | 用户查找/插入/状态更新/唯一约束 | 正常路径成功，重复用户名被拒 | 全部断言通过 | PASS |
| TC-20 | `hallDaoCoversListCreateEmptyAndUniqueConstraint` | 影厅列表/创建/空结果/唯一约束 | 正常路径成功，重复影厅名被拒 | 全部断言通过 | PASS |
| TC-21 | `schedulingInitializesSeatsAndRejectsForeignKeyFailure` | 排片初始化座位、状态终态校验、无效外键 | 初始化 10 座，非法流转与外键失败被拒 | 全部断言通过 | PASS |
| TC-22 | `bookingAndRefundKeepOrderTicketAndSeatStatesConsistent` | 正常购票/退票全链路、非所有者拒退、退票幂等 | 订单 PAID→REFUNDED、票 VALID→REFUNDED、座位 8→10 可售 | 全部断言通过 | PASS |
| TC-23 | `bookingRejectsFrozenUserDuplicateAndWrongHallSeat` | 冻结用户、重复座位、跨影厅座位 | 三类请求均抛业务异常 | 全部断言通过 | PASS |
| TC-24 | `multiSeatFailureRollsBackEveryOtherSeatAndOrder` | 多座订单中一座不可售时整单回滚 | 座位 2 仍可售，用户 2 无订单残留 | 全部断言通过 | PASS |
| TC-25 | `concurrentPurchaseOfSameSeatHasExactlyOneWinner` | 双连接并发抢同一座位 | 恰好一个事务成功 | successes=1 | PASS |

对应源码：`src/test/java/edu/course/cinema/dao/CoreDaoIntegrationTest.java`、`src/test/java/edu/course/cinema/service/BookingRefundIntegrationTest.java`。集成测试写入真实数据，仅允许指向按仓库 SQL 初始化的独立测试库。

---

## 四、测试覆盖与验收标准对应

| 周末验收/业务要求 | 覆盖用例 | 是否满足 |
|---|---|---|
| 至少 10 个测试用例 | TC-01 ～ TC-25，共 25 项 | ✅ 满足（要求 10，实有 25） |
| 重复座位购票被阻止 | TC-01/02/03 + TC-23 | ✅ |
| 部分失败可回滚 | TC-12 + TC-24 | ✅ |
| 完整业务闭环（购票+退票） | TC-13/14 + TC-22 | ✅ |
| 并发抢座只有一个成功 | TC-03 + TC-25 | ✅ |
| 票房/上座率口径正确 | TC-15/16 | ✅ |
| 数据库约束（唯一/外键/CHECK/NOT NULL） | TC-01 ～ TC-11 | ✅ |
| 命令行购票、订单查询、整单退票实测 | `docs/week3-b-delivery.md` 记录 | ✅ |

## 五、结论

25 项测试用例全部通过，覆盖数据库约束、事务回滚、业务闭环、并发控制与查询口径，与「应用层 Java 集成测试 + 数据库层 SQL 验证」双重验证链一致。证据截图见 `docs/week2-*.png` 与 `docs/week3-verification-result.png`。
