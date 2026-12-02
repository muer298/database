# BookingService 事务与并发锁座设计及实现依据

本文件在第二周确定实现方案，并已于第三周完成代码与并发测试。数据库结构以 `schema-contract.md` v1.1 为准。

## 1. 服务接口

```java
BookingResult book(long userId, long screeningId, List<Long> seatIds)
```

输入座位 ID 必须非空；请求包含重复座位时直接拒绝，通过校验后按升序排序。返回订单 ID、订单号、总金额和票号列表。业务校验失败抛出明确的业务异常；SQL 异常保留原因为上层日志使用。

## 2. 原子购票事务

当前课程版本不接入真实的异步支付，`book` 在一个数据库事务中完成以下步骤：

1. 关闭自动提交，使用 `READ_COMMITTED` 隔离级别。
2. 查询用户并确认 `account_status=NORMAL`。
3. 查询场次并确认 `screening_status=SELLING` 且开场时间晚于当前数据库时间。
4. 将 seatIds 排序后，使用 `SELECT ... FOR UPDATE` 锁定对应 `seat_occupancies`；同时连接 `seats`，确认座位属于场次影厅、物理状态为 `ENABLED`、占用状态全部为 `AVAILABLE`。
5. 校验实际返回行数等于已确认无重复的请求座位数；任何缺失或不可售座位都使整个事务回滚。
6. 插入 `PENDING` 订单，金额为“场次成交价 × 座位数”，读取数据库生成的订单 ID。
7. 条件更新占用记录：仅把仍为 `AVAILABLE` 的目标座位改为 `LOCKED`，写入 `order_id`、`locked_at` 和 `lock_expires_at`。更新行数必须等于座位数。
8. 批量插入电影票，排号、列号从本事务锁定时读取的 `seats` 记录复制为历史快照，成交价使用场次当前票价。
9. 将占用记录由 `LOCKED` 改为 `SOLD`，清空 `lock_expires_at`；将订单由 `PENDING` 改为 `PAID` 并填写 `paid_at`。
10. 再次校验订单金额等于票价合计，然后提交；任何异常执行回滚。

`LOCKED` 在当前原子事务中是中间状态，其他事务在提交前不可见。若未来扩展为“下单后等待支付”，需拆成锁座事务和支付确认事务，并由定时任务释放过期锁，不能在当前方法中等待用户输入。

## 3. 并发控制

- 所有事务按 `seat_id` 升序加锁，降低两个多座订单发生死锁的概率。
- 锁座更新必须包含 `WHERE occupancy_status='AVAILABLE'`，并检查受影响行数，不能先查询后无条件更新。
- 同一 `(screening_id, seat_id)` 由联合主键保证只有一条当前状态记录。
- 订单号、票号由应用生成并受唯一索引保护；发生极低概率碰撞时重新生成后有限次数重试。
- MySQL 返回死锁或锁等待超时时，整个事务回滚；服务最多重试 2 次，不对唯一约束、外键或业务校验失败重试。
- JDBC 连接、语句和结果集全部使用 try-with-resources；Service 是事务边界，DAO 不自行提交。

## 4. 关键条件更新

实现时使用动态数量的 `?` 占位符构造 `IN` 列表，值仍全部通过 `PreparedStatement` 绑定，不拼接用户输入。

```sql
UPDATE seat_occupancies
SET order_id = ?, occupancy_status = 'LOCKED',
    locked_at = CURRENT_TIMESTAMP,
    lock_expires_at = DATE_ADD(CURRENT_TIMESTAMP, INTERVAL 10 MINUTE)
WHERE screening_id = ?
  AND occupancy_status = 'AVAILABLE'
  AND seat_id IN (?, ...);
```

如果更新数量与请求数量不同，抛出“座位已被占用”并回滚。

## 5. 必须测试的场景

1. 正常单座和多座购票，金额、票数、快照和三类状态一致。
2. 用户冻结、场次不存在、场次非售票状态或已经开场。
3. 座位不存在、座位属于其他影厅、座位停用、请求包含重复座位。
4. 两个独立连接同时购买同一座位，最终只能有一个事务成功。
5. 多座订单中任意一个座位不可售时，订单、票和其他座位全部不产生变化。
6. 插票或状态更新发生异常时完整回滚。
7. 模拟死锁/锁等待超时，验证有限重试和连接状态恢复。

## 6. 与退票的边界

`BookingService` 不负责退票。已实现的 `RefundService` 会单独锁定订单、票和占用记录，校验订单为 `PAID`、全部票为 `VALID` 且尚未开场，再原子执行订单 `REFUNDED`、票 `REFUNDED`、座位恢复 `AVAILABLE` 并清空当前 `order_id`。退票失败时完整回滚，当前不自动重试。
