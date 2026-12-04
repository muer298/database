# 第四周成员 A 汇总与一致性核对

- 整理人：成员 A
- 整理日期：2026-12-04
- 主题：测试、纠错与提交（第 4 周）
- 说明：B 已确认不再修改源码；本文件汇总 A 侧全部交付材料，并完成「报告与代码一致性」核对

---

## 一、A 侧材料汇总清单

| 类别 | 材料 | 仓库路径 | 状态 |
|---|---|---|---|
| 需求分析 | 业务需求、角色操作、14 条 BR 规则、需求分类 | `docs/电影院票务预订管理系统_第1周综合报告.docx`；源稿在 WorkBuddy 目录 | ✅ 已交付 |
| 概念设计 | 8 实体属性、联系类型与基数、E-R 图 | `docs/er-diagram-v1.png`；实体属性表源稿在 WorkBuddy 目录 | ✅ 已交付 |
| 逻辑设计 | 8 张关系模式、函数依赖、3NF 判定、无损连接与保持依赖 | `docs/关系模式与规范化分析.md` / `.docx` | ✅ 已交付 |
| 数据库契约 | v1.1 字段、状态、约束、接口约定 | `docs/schema-contract.md`、`docs/schema-review-v1.1.md` | ✅ 已交付 |
| SQL 脚本 | 建表、测试数据、8 条查询、16 项事务验证 | `sql/create_tables.sql`、`insert_data.sql`、`query.sql`、`verify_transactions.sql` | ✅ 已交付 |
| SQL 截图 | 建表/插数/查询/事务验证实跑截图 | `docs/week2-*.png`、`docs/week3-verification-result.png`、`docs/week1-db-connection-success.jpg` | ✅ 已交付 |
| AI 修正记录 | 4 个真实错误与修复全过程 | `docs/ai-assistance-corrections.md` | ✅ 本周补齐 |
| 测试用例 | 25 项统一编号测试用例 | `docs/test-cases-summary.md` | ✅ 本周补齐 |
| 审核记录 | 第二/三周 B 交付审核结论 | `docs/week2-a-review-result.md`、`docs/week3-a-verification.md` | ✅ 已交付 |

## 二、需求 → 概念 → 逻辑 → 实现 的追溯链

| 阶段 | 关键决策 | 下游落点 |
|---|---|---|
| 需求 BR-02 | 同一场次同一座位只能售出一次 | 概念：M:N「座位占用」联系 → 逻辑：`seat_occupancies(screening_id, seat_id)` 复合主键 → 实现：`BookingService` 升序 `FOR UPDATE` + 条件更新 |
| 需求 BR-06 | 同影厅场次不得时间重叠 | 概念：场次-影厅 1:N → 实现：`ScreeningDAO.hasTimeConflict` + `uk_screenings_hall_start` |
| 需求 BR-04 | 订单金额等于票款合计 | 逻辑：派生属性不入库为独立真值 → 实现：`BookingService` 出票后再比对 `ticketTotal` 与 `totalAmount` |
| 需求 BR-13 | 退票后座位立即释放 | 概念：占用状态属性 → 逻辑：`AVAILABLE/LOCKED/SOLD` → 实现：`RefundService` 原子更新票、订单并 `releaseByOrder` |
| 需求 BR-14 | 不同场次座位互不冲突 | 逻辑：占用粒度为（场次, 座位）而非座位本身 → 实现：`seat_occupancies` 复合主键 |

---

## 三、报告与代码一致性核对

> 核对方法：逐项对照 `schema-contract.md` v1.1、`create_tables.sql` 与 B 的 Java 实体/DAO/Service 源码。

| 核对项 | 文档/契约口径 | SQL 实现 | Java 实现 | 结论 |
|---|---|---|---|---|
| 表数量与名称 | 8 张表，复数命名 | 8 张表全部存在 | 实体与 DAO 覆盖 8 张表 | ✅ 一致 |
| 主键类型 | `BIGINT UNSIGNED` | 全部自增值使用 `BIGINT UNSIGNED` | `long` / `Long` | ✅ 一致 |
| 金额类型 | `DECIMAL(10,2)` | 3 处金额字段均为 `DECIMAL(10,2)` | `BigDecimal` | ✅ 一致 |
| `movies.release_date` | v1.1 非空 | `DATE NOT NULL` | `LocalDate` 必填参数 | ✅ 一致 |
| 用户状态 | `NORMAL` / `FROZEN` | `ck_users_account_status` | `AccountStatus` 枚举 | ✅ 一致 |
| 场次状态 | `SCHEDULED/SELLING/ENDED/CANCELLED` | `ck_screenings_status` | `ScreeningStatus` 枚举 + 白名单流转 | ✅ 一致 |
| 订单状态 | `PENDING/PAID/CANCELLED/REFUNDED` | `ck_orders_status` | `OrderStatus` 枚举 | ✅ 一致 |
| 占用状态 | `AVAILABLE/LOCKED/SOLD` | `ck_occupancies_status` + `ck_occupancies_owner` | `OccupancyStatus` 枚举 | ✅ 一致 |
| 票状态 | `VALID/USED/REFUNDED` | `ck_tickets_status` | `TicketStatus` 枚举 | ✅ 一致 |
| 占用主键 | `(screening_id, seat_id)` 复合主键 | `PRIMARY KEY (screening_id, seat_id)` | `findAvailableSeatsForUpdate` 按该粒度加锁 | ✅ 一致（见第三节「发现的问题」） |
| 票-订单-场次关联 | 一个订单只买同一场次 | `uk_orders_id_screening` + 复合外键 | `insertBatch` 复用订单的 `screeningId` | ✅ 一致 |
| 删除策略 | 业务历史不级联删除 | 全部外键 `ON DELETE RESTRICT` | DAO 不做物理删除历史 | ✅ 一致 |
| 票房口径 | 只统计有效票，排除退款 | `ticket_status IN ('VALID','USED')` | 查询与 SQL 一致 | ✅ 一致 |
| 上座率分母 | 实际座位数，非排×列 | `COUNT(DISTINCT seats.seat_id)` | `SeatDAO.listAvailableByScreening` 基于 `seats` | ✅ 一致 |
| 命令行功能 | 购票、订单查询、整单退票 | — | `Main.java` 已提供入口 | ✅ 一致 |

### 发现的问题与处理

| 问题 | 位置 | 处理 | 状态 |
|---|---|---|---|
| 第一周 AI 辅助过程记录中仍写「`seat_occupancies` 主键为占用ID + (场次ID,座位ID) 唯一约束」，与最终 v1.1 复合主键不一致 | `AI辅助过程记录_第一周_src.md` 及对应 docx | 改为「初稿设想 + v1.1 最终定为复合主键 `(screening_id, seat_id)`」的对照表述；仓库汇总版 `docs/ai-assistance-corrections.md` 已按最终口径重写 | ✅ 已修正 |

**核对结论：除上述一处历史表述外，全部文档、SQL 与 Java 代码口径一致，无需修改数据库契约或源码。**

---

## 四、周末验收标准对应

| 验收标准 | 对应材料 | 是否满足 |
|---|---|---|
| 至少 10 个测试用例 | `docs/test-cases-summary.md`：25 项（A 16 + B 9） | ✅ |
| 至少 2 个真实 AI 错误与修复记录 | `docs/ai-assistance-corrections.md`：4 个错误全过程 | ✅ |
| 全部报告、源码和脚本打包 | 本报告第一节清单 + 仓库根目录 `README.md` 文件树 | ✅ 材料齐备，可打包 |

---

## 五、结论

第四周 A 的三项任务均已完成：需求/概念/逻辑/SQL 材料与截图已汇总，AI 人工修正记录和统一测试用例表已补齐，报告与代码一致性核对通过并修正了一处历史表述。B 已确认不再改动源码，仓库材料处于可提交、可打包状态，可进入课堂演示与验收。

**成员 A**
