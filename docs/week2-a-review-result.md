# 第二周成员 A 对成员 B 交付的审核结论

- 审核人：成员 A
- 审核对象：成员 B 第二周交付，远程 `main` 提交 `ac774b0`
- 审核依据：`week2-a-review-request.md` 8 项清单与 `schema-contract.md` v1.1
- 原始结论：8 项中 7 项通过，第 5 项需补充状态流转校验；整体通过

## A 确认通过的内容

实体类型和枚举、DAO 映射、日期查询边界、排片冲突、场次座位初始化、可售座位双条件、购票事务设计及票房统计口径均通过。A 同时接受联合审查中对候选码、票面快照函数依赖和同名电影子查询的修正。

## A 正式定义的状态流转

电影允许：

- `UPCOMING → SHOWING`
- `UPCOMING → OFFLINE`
- `SHOWING → OFFLINE`
- `OFFLINE → SHOWING`

任何状态不得回到 `UPCOMING`。

场次允许：

- `SCHEDULED → SELLING`
- `SCHEDULED → CANCELLED`
- `SELLING → CANCELLED`
- `SELLING → ENDED`

`ENDED`、`CANCELLED` 为终态，禁止 `SELLING → SCHEDULED`。

## B 收尾结果

- 已在 `MovieService`、`ScreeningService` 实现白名单校验。
- DAO 使用“ID + 当前状态”条件更新，避免读取后被其他操作并发改写。
- 非法跳转、相同状态变更和终态修改会直接拒绝并提示。
- 集成测试已补充合法流转、非法回退和终态不可修改断言。
- `week2-b-delivery.md` 已明确：只有设置 `CINEMA_RUN_DB_TESTS=true` 并指定独立测试库时，数据库集成测试才实际执行。

至此 A 提出的第 5 项已完成，第二周审核问题关闭，可以进入第三周事务实现。
