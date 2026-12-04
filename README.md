# 电影院票务预订管理系统

这是电影院票务预订管理系统课程项目的协作仓库。当前数据库契约为 **v1.1 最终版**，已经把成员 A 的需求分析、E-R 设计和关系模式，与成员 B 的 Java、Maven、JDBC 项目整合到同一份可执行项目中。

当前已经完成三周计划内的数据库设计、Java/JDBC 核心 DAO、场次维护、原子购票、并发锁座和整单退票事务。成员 A 的最终业务审核及 16 项 SQL 验证均已通过；第四周的报告汇总、AI 人工修正记录、测试用例汇总和一致性核对已完成，材料齐备，可打包提交与课堂演示，不再新增计划外功能。

## 成员分工

| 成员 | 姓名与学号 | 主要职责 | 需要重点查看的目录 |
|---|---|---|
| A | 张云霞，2024302111305 | 需求分析、E-R 图、关系模式、约束、业务规则与测试场景 | `docs/`、`sql/`、本 README |
| B | 马嘉悦，2024302111042 | Java、JDBC、DAO、Service、事务、命令行入口与代码测试 | `src/`、`pom.xml`、`sql/`、本 README |

A 不需要逐行审查 B 的全部 Java 实现，但必须审核数据库字段、状态、业务规则和 SQL 结构变更。B 可以独立实现普通 DAO 代码，但不得私自改变双方已经确认的数据库契约。

## 给成员 A 的第一周设计修改说明

这一部分专门说明综合版对 A 原始需求分析、实体属性表和 E-R 图做了哪些修改。修改的目的不是替换 A 的职责，而是消除文档之间的冲突，并把概念设计转换为 B 可以直接编写 JDBC 代码的数据库契约。

| 原设计中的情况 | 综合版修改 | 修改原因和影响 |
|---|---|---|
| 需求中区分普通用户和管理员，但 `User` 实体没有角色字段 | 在 `users` 中增加 `role`，限定为 `CUSTOMER` 或 `ADMIN` | 使管理员权限能够真正存入数据库并被 Java 判断 |
| 一份文档使用场次和座位联合主键，另一份记录使用独立占用 ID | `seat_occupancies` 统一使用 `(screening_id, seat_id)` 联合主键 | 保证同一场次的同一座位只有一条当前销售状态记录 |
| 退票后有“已释放”和“恢复可售”两种说法 | 状态统一为 `AVAILABLE`、`LOCKED`、`SOLD`，退票执行 `SOLD → AVAILABLE` | 避免 B 查询余座时无法判断 `RELEASED` 是否可售 |
| 订单状态只有已支付、已取消和已退款 | 补充 `PENDING`，统一为 `PENDING`、`PAID`、`CANCELLED`、`REFUNDED` | 支持创建订单到模拟支付完成之间的状态变化 |
| 金额字段同时出现 `DECIMAL(8,2)` 和 `DECIMAL(10,2)` | 全部金额统一为 `DECIMAL(10,2)` | 简化 Java `BigDecimal` 映射，避免不同表精度不一致 |
| 场次座位占用在不同材料中既被画成联系又被描述成表 | E-R 修订版把它明确为关联实体 `seat_occupancies` | 保留场次和座位的多对多含义，同时能够保存锁定和售出状态 |
| 部分外键建议级联删除场次记录 | 订单、电影票、场次座位和已有业务数据的场次统一使用 `RESTRICT` | 避免删除场次时连带丢失订单和票务历史 |
| 影厅同时保存总座位数、排数和列数 | 数据库只保存排数、列数和实际 `seats` 记录，总座位数通过查询统计 | 避免影厅总数与实际座位记录不一致 |
| “电影名称同一时期唯一”缺少可执行的“时期”字段 | 改为 `(title, release_date)` 组合唯一 | 将模糊规则转换为可以在 MySQL 中执行的唯一约束 |
| 原交付没有最终建表脚本和最小测试数据 | 新增 `sql/create_tables.sql` 和 `sql/insert_data.sql` | 让 A 的关系模式可以实际建库，也让 B 能直接进行 JDBC 联调 |

### v1.1 变更说明（成员 A 提出，A/B 审查后确认）

| 文件 | 修改内容 | 原因和影响 |
|---|---|---|
| `sql/create_tables.sql` | `movies.release_date` 由 `NULL` 改为 `NOT NULL` | MySQL 唯一索引允许多个 `NULL`，原设计下同名且未定档的电影可以重复插入；改为非空后 `(title, release_date)` 组合唯一约束才真正生效 |
| `docs/schema-contract.md` | 版本号升级为 v1.1，并在 `movies` 约束中补充 `release_date` 非空说明 | 按上方第 41 条协作要求，表结构变更必须同时更新契约与 SQL，避免 Java 与数据库再次不一致 |

影响范围：新增电影时必须填写上映日期（Java 侧 `MovieDAO.create` 的 `LocalDate` 参数为必填）。B 审查时进一步补齐了全部场次座位初始化、退款历史票、结束场次票状态和统计口径，并修正了规范化报告中的候选码与座位快照解释。本版确认后合并到 `main`，作为第二周 Java 开发的唯一数据库基线。

### A 需要重点确认的文件

1. `docs/schema-contract.md`：检查实体、字段、状态流转、退票和锁座规则是否符合需求。
2. `docs/er-diagram-v1.png`：检查修订后的实体关系和基数。
3. `sql/create_tables.sql`：检查主键、外键、唯一约束、检查约束和删除策略。
4. `sql/insert_data.sql`：检查示例数据是否覆盖电影、影厅、座位、场次和场次座位。
5. `docs/电影院票务预订管理系统_第1周综合报告.docx`：作为第一周 A/B 共同提交和验收材料。

如果 A 对上述设计有不同意见，应在独立分支中同时修改 E-R 图、`schema-contract.md` 和 SQL，并通过 Pull Request 与 B 确认；不要只修改其中一份文档，否则 Java 与数据库会再次不一致。

## 仓库内容

```text
CinemaTicketSystem
├── README.md
├── pom.xml
├── docs
│   ├── schema-contract.md
│   ├── schema-review-v1.1.md
│   ├── booking-service-design.md
│   ├── week2-a-review-result.md
│   ├── week2-b-delivery.md
│   ├── week3-b-delivery.md
│   ├── week3-a-verification.md
│   ├── week3-verification-result.png
│   ├── week4-a-final-summary.md
│   ├── ai-assistance-corrections.md
│   ├── test-cases-summary.md
│   ├── er-diagram-v1.png
│   ├── week1-handoff.md
│   ├── week1-db-connection-success.jpg
│   ├── 关系模式与规范化分析.md
│   ├── 关系模式与规范化分析.docx
│   └── 电影院票务预订管理系统_第1周综合报告.docx
├── sql
│   ├── README.md
│   ├── create_tables.sql
│   ├── insert_data.sql
│   ├── query.sql
│   └── verify_transactions.sql
├── src/main/java/edu/course/cinema
│   ├── Main.java
│   ├── util/DBUtil.java
│   ├── model
│   ├── dao
│   └── service
├── src/test/java/edu/course/cinema
│   ├── dao/CoreDaoIntegrationTest.java
│   └── service/BookingRefundIntegrationTest.java
└── tools
    ├── build_week1_report.py
    ├── build_division_report.py
    └── build_submission_package.py
```

主要文件说明：

- `docs/schema-contract.md`：A 与 B 共同遵守的数据库接口约定 v1.1。
- `docs/schema-review-v1.1.md`：A 分支变更、联合审查修正和 MySQL 8.4 验收记录。
- `docs/booking-service-design.md`：购票事务、并发锁座、回滚方案及第三周实现依据。
- `docs/week2-a-review-result.md`：A 的审核结论、正式状态流转规则和 B 的收尾结果。
- `docs/week2-b-delivery.md`：B 的第二周 Java/JDBC 实现范围、测试结果与后续边界。
- `docs/week3-b-delivery.md`：B 的第三周事务实现、并发测试和最终完成边界。
- `docs/week3-a-verification.md`：A 的第三周业务复核结论、16 项 SQL 验证设计与实跑记录。
- `docs/week3-verification-result.png`：16 项 SQL 验证实跑汇总截图（16/16 PASS）。
- `docs/week4-a-final-summary.md`：第四周材料汇总、需求→概念→逻辑→实现追溯链与报告/代码一致性核对结论。
- `docs/ai-assistance-corrections.md`：4 个真实 AI 错误与人工修正全过程（满足至少 2 个记录要求）。
- `docs/test-cases-summary.md`：25 项统一编号测试用例汇总（A 16 项 SQL + B 9 项 Java，满足至少 10 项要求）。
- `docs/er-diagram-v1.png`：修订后的 8 表 E-R 图。
- `docs/关系模式与规范化分析.md` / `.docx`：8 张表关系模式、函数依赖、3NF 判定与规范化边界（第二周定稿）。
- `docs/电影院票务预订管理系统_第1周综合报告.docx`：第一周完整报告和验收结论。
- `sql/create_tables.sql`：创建数据库、8 张表、索引、外键和检查约束。
- `sql/insert_data.sql`：用于独立空测试库的完整测试数据，每张核心表不少于 10 条记录。
- `sql/query.sql`：8 条查询（单表、连接、分组、嵌套和综合查询，第二周新增）。
- `sql/verify_transactions.sql`：第三周 16 项事务约束验证，写入验证全部回滚，不污染测试数据。
- `src/main/java`：B 负责的 Java/JDBC 工程。
- `src/test/java`：B 的 JDBC 集成测试，需显式指定独立测试库后运行。
- `docs/week1-db-connection-success.jpg`：Java 连接 MySQL 成功的验收记录。

## 第 1 周完成情况

- [x] 明确普通用户和管理员的系统范围。
- [x] 完成 7 个基础实体和 `seat_occupancies` 关联实体设计。
- [x] 统一主键、外键、唯一约束、金额和时间类型。
- [x] 统一订单、电影票、场次和场次座位状态。
- [x] 完成 `create_tables.sql` 和 `insert_data.sql`。
- [x] 本机创建 8 张表并插入最小测试数据。
- [x] 完成 Java 17、Maven 和 Connector/J 项目骨架。
- [x] `mvn clean compile` 通过。
- [x] IntelliJ IDEA 项目构建通过。
- [x] Java 程序实际连接 MySQL 成功。

## 数据库设计摘要

系统包含以下 8 张表：

```text
users, movies, halls, seats,
screenings, orders, seat_occupancies, tickets
```

关键约定：

- 用户角色为 `CUSTOMER` 或 `ADMIN`。
- 一个订单只能购买同一场次的一张或多张票。
- `seat_occupancies` 使用 `(screening_id, seat_id)` 联合主键。
- 座位销售状态为 `AVAILABLE → LOCKED → SOLD`，退票恢复 `AVAILABLE`。
- 订单、电影票和已有业务数据的场次不进行级联物理删除。
- 金额统一使用 `DECIMAL(10,2)`，业务时间使用 `DATETIME`。

更完整的规则请阅读 `docs/schema-contract.md`，实际字段以 `sql/create_tables.sql` 为准。

## 开发环境

- JDK 17 或 21，编译目标 Java 17
- Maven 3.9+
- MySQL 8.x，建议使用 MySQL 8.4 LTS
- MySQL Connector/J 8.4.0
- IntelliJ IDEA，可选

## 初始化数据库

使用有建库权限的 MySQL 账号执行：

```bash
mysql -u root -p < sql/create_tables.sql
mysql -u root -p < sql/insert_data.sql
```

也可以在 IntelliJ IDEA 数据库控制台中依次执行两个文件。

如果需要创建应用账号，可在 MySQL 管理员会话中执行：

```sql
CREATE USER IF NOT EXISTS 'cinema_app'@'localhost'
  IDENTIFIED BY '请替换成你自己的强密码';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
ON cinema_ticket.* TO 'cinema_app'@'localhost';
```

不要把真实密码写入 SQL、Java 或 Git 仓库。

## 运行项目

macOS 或 Linux：

```bash
export CINEMA_DB_URL='jdbc:mysql://localhost:3306/cinema_ticket?useUnicode=true&characterEncoding=utf8&connectionTimeZone=LOCAL'
export CINEMA_DB_USER='cinema_app'
export CINEMA_DB_PASSWORD='你的本机数据库密码'
mvn clean compile exec:java
```

Windows PowerShell：

```powershell
$env:CINEMA_DB_URL = 'jdbc:mysql://localhost:3306/cinema_ticket?useUnicode=true&characterEncoding=utf8&connectionTimeZone=LOCAL'
$env:CINEMA_DB_USER = 'cinema_app'
$env:CINEMA_DB_PASSWORD = '你的本机数据库密码'
mvn clean compile exec:java
```

运行后选择菜单 `1` 测试数据库连接。

## 第 2 周任务

### 当前进度

- [x] A 完成关系模式、规范化分析、完整测试数据和 8 条课程查询，并经 A/B 联合审查定稿为 v1.1。
- [x] B 完成 `User`、`Movie`、`Hall`、`Seat`、`Screening` 实体和数据库状态枚举。
- [x] B 完成 `UserDAO`、`MovieDAO`、`HallDAO`、`SeatDAO`、`ScreeningDAO` 和场次座位初始化 DAO。
- [x] B 完成电影列表、按日期查询场次、场次详情、可售座位、管理员新增及状态维护命令行功能。
- [x] 新增场次会在一个事务中完成冲突检查、场次插入和全部启用座位初始化。
- [x] MySQL 8.4 集成测试覆盖正常路径、空结果、唯一约束、外键失败、时间冲突和可售座位。
- [x] 完成 `BookingService` 事务边界、条件锁座、回滚、死锁重试和并发测试方案设计。
- [x] 按 A 审核意见完成电影、场次状态流转白名单及并发条件更新校验。
- [x] 完整购票、支付状态、退票与并发锁座已在第三周实现并通过集成测试。

### 成员 A

1. 在 MySQL 8.4 LTS 环境再次执行建表和测试数据脚本，记录兼容性结果。
2. 根据教师反馈维护 E-R 图、关系模式和 `schema-contract.md`；需要修改时升级版本号。
3. 补充第二周查询需求和预期结果，包括电影查询、场次查询、余座查询、用户订单查询和基础票房统计。
4. 准备正常数据、重复座位、冲突场次、非法状态和外键失败等测试场景。
5. 审核 B 提交的数据库字段映射和涉及业务规则的 Pull Request。

### 成员 B

1. 建立 `User`、`Movie`、`Hall`、`Seat`、`Screening` 等 Java 实体类和状态枚举。
2. 实现 `UserDAO`、`MovieDAO`、`HallDAO`、`SeatDAO` 和 `ScreeningDAO`。
3. 实现电影列表、按日期查询场次、查询场次详情和查询可售座位。
4. 所有 SQL 使用 `PreparedStatement`，金额使用 `BigDecimal`，日期时间使用 `LocalDate` 或 `LocalDateTime`。
5. 为 DAO 增加正常路径、空结果、唯一约束和外键异常测试。
6. 扩展命令行菜单，使管理员可以维护电影和场次，普通用户可以查询电影、场次和可售座位。
7. 开始设计 `BookingService` 的事务与并发锁座方案，但完整购票和退票事务放到后续计划实现。

### 第二周共同验收标准

- MySQL 8.4 LTS 建表和测试数据执行通过。
- Java 实体字段与 `schema-contract.md` 完全一致。
- 至少完成用户、电影、影厅、座位和场次的核心 DAO。
- 电影、场次和可售座位查询可以从命令行实际运行。
- 不出现字符串拼接 SQL、硬编码密码或未关闭 JDBC 资源。
- 数据库结构如有变更，A 与 B 已共同更新 SQL、契约和 README。

### 运行数据库集成测试

集成测试会写入数据，只能指向按本仓库 SQL 初始化的独立测试库。配置测试库连接后运行：

```bash
export CINEMA_RUN_DB_TESTS=true
export CINEMA_DB_URL='jdbc:mysql://localhost:3306/cinema_ticket?useUnicode=true&characterEncoding=utf8&connectionTimeZone=LOCAL'
export CINEMA_DB_USER='cinema_app'
export CINEMA_DB_PASSWORD='你的测试库密码'
mvn clean test
```

未设置 `CINEMA_RUN_DB_TESTS=true` 时，数据库集成测试会跳过，普通编译仍可执行。

## 第 3 周任务与完成情况

- [x] 完成 `Order`、`Ticket`、`SeatOccupancy` 实体及订单、票、占用状态枚举。
- [x] 完成 `OrderDAO`、`TicketDAO`、完整 `SeatOccupancyDAO`。
- [x] 完成原子购票事务：用户/场次校验、升序锁座、订单、出票、售出与支付。
- [x] 完成并发控制：条件更新、影响行数校验、死锁/锁等待有限重试。
- [x] 完成整单退票事务：所有权、订单、票状态和开场时间校验，原子退票并释放座位。
- [x] 命令行支持购票、整单退票和查询用户订单。
- [x] MySQL 8.4 下共 9 项集成测试通过，包含两连接并发抢同一座位测试。

### 成员 A 第三周完成情况

- [x] 协助检查座位占用唯一约束、外键与查询一致性，三项均通过且无需改动表结构（见 `docs/week3-a-verification.md`）。
- [x] 编写 `sql/verify_transactions.sql`，以 16 项 SQL 验证覆盖重复购票、非法数据、整单回滚、业务闭环与票房/上座率口径。
- [x] 验证脚本写入操作全部事务回滚，可重复执行；结果统一输出 PASS/FAIL 汇总，供截图验收。

仓库开发计划为第 1～3 周；第 4 周为测试、纠错与提交，不再新增计划外功能。B 已确认不再修改源码，A 的材料汇总、AI 修正记录、测试用例汇总和一致性核对均已完成（见 `docs/week4-a-final-summary.md`），仓库材料可打包提交并进入课堂演示。

## Git 协作建议

- `main` 保存可以编译、可以运行的稳定版本。
- A 和 B 分别在功能分支工作，例如 `a/schema-v1.1`、`b/movie-dao`。
- 涉及表结构、状态或业务规则的修改必须通过 Pull Request 让双方确认。
- 普通 Java 重构可由 B 主责，但合并前必须通过编译和测试。
- 不提交 `.env`、数据库密码、`.idea/`、`target/`、`*.iml` 或个人配置。
