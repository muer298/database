-- ============================================================
-- 电影院票务预订管理系统 - 第三周 SQL 事务验证脚本（成员 A）
-- 对齐接口约定 v1.1；验证 B 的购票/退票事务所依赖的数据库约束
-- 覆盖：唯一约束 / 外键 / CHECK / 条件更新防重 / 事务回滚 / 业务闭环
-- 用法：在 mysql> 中执行 source D:/.../verify_transactions.sql
-- 特点：所有写入验证均包在事务内并最终 ROLLBACK，不污染测试数据；
--       预期被拒绝的操作若真的报错记为 PASS，若意外成功记为 FAIL。
-- ============================================================
USE cinema_ticket;

-- ---------- 数据基线自检（三项应均为 1，否则先重跑 insert_data.sql）----------
SELECT
  (SELECT COUNT(*) FROM orders WHERE order_id = 10)                        AS '退款订单10',
  (SELECT COUNT(*) FROM tickets WHERE ticket_id = 15)                      AS '退款票15',
  (SELECT COUNT(*) FROM seat_occupancies WHERE screening_id = 10 AND seat_id = 91) AS '占用(10,91)';

-- ---------- 结果汇总表（会话级临时表，重跑自动重建）----------
DROP TEMPORARY TABLE IF EXISTS tmp_verify_result;
-- 使用 MEMORY 引擎：结果记录不受各验证事务 ROLLBACK 的影响
CREATE TEMPORARY TABLE tmp_verify_result (
  seq       INT AUTO_INCREMENT PRIMARY KEY,
  category  VARCHAR(24) NOT NULL,
  case_name VARCHAR(60) NOT NULL,
  expected  VARCHAR(60) NOT NULL,
  actual    VARCHAR(60) NOT NULL,
  result    VARCHAR(4)  NOT NULL
) ENGINE = MEMORY;

-- 切换语句结束符，便于定义含分号的存储过程
DELIMITER $$

-- ============ 一、座位占用唯一约束 ============

-- V01 主键定义只读核验
DROP PROCEDURE IF EXISTS sp_v01_pk $$
CREATE PROCEDURE sp_v01_pk()
BEGIN
  DECLARE v_cols VARCHAR(100);
  SELECT GROUP_CONCAT(COLUMN_NAME ORDER BY SEQ_IN_INDEX)
    INTO v_cols
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'seat_occupancies'
    AND INDEX_NAME = 'PRIMARY';
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('唯一约束', '占用表主键列', 'screening_id,seat_id',
          IFNULL(v_cols, '未找到'),
          IF(v_cols = 'screening_id,seat_id', 'PASS', 'FAIL'));
END $$

-- V02 重复占用记录必须被主键拒绝
DROP PROCEDURE IF EXISTS sp_v02_dup_occupancy $$
CREATE PROCEDURE sp_v02_dup_occupancy()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('唯一约束', '重复占用记录被拒绝', '主键冲突(1062)', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  -- 场次3 + 座位23 在测试数据中已存在占用记录
  INSERT INTO seat_occupancies (screening_id, seat_id, occupancy_status)
  VALUES (3, 23, 'AVAILABLE');
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('唯一约束', '重复占用记录被拒绝', '主键冲突(1062)', '竟插入成功', 'FAIL');
END $$

-- V03 重复锁座：第二次条件更新影响行数必须为 0（并发防重核心）
DROP PROCEDURE IF EXISTS sp_v03_repeat_lock $$
CREATE PROCEDURE sp_v03_repeat_lock()
BEGIN
  DECLARE v_rows1 INT DEFAULT -1;
  DECLARE v_rows2 INT DEFAULT -1;
  START TRANSACTION;
  UPDATE seat_occupancies
     SET order_id = 3, occupancy_status = 'LOCKED', locked_at = CURRENT_TIMESTAMP
   WHERE screening_id = 3 AND seat_id = 23 AND occupancy_status = 'AVAILABLE';
  SET v_rows1 = ROW_COUNT();
  UPDATE seat_occupancies
     SET order_id = 3, occupancy_status = 'LOCKED', locked_at = CURRENT_TIMESTAMP
   WHERE screening_id = 3 AND seat_id = 23 AND occupancy_status = 'AVAILABLE';
  SET v_rows2 = ROW_COUNT();
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('唯一约束', '重复锁座第二次影响行数', '第一次=1,第二次=0',
          CONCAT('第一次=', v_rows1, ',第二次=', v_rows2),
          IF(v_rows1 = 1 AND v_rows2 = 0, 'PASS', 'FAIL'));
END $$

-- ============ 二、外键一致性 ============

-- V04 占用记录指向不存在场次，必须被外键拒绝
DROP PROCEDURE IF EXISTS sp_v04_fk_screening $$
CREATE PROCEDURE sp_v04_fk_screening()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('外键一致性', '占用指向不存在场次', '外键拒绝(1452)', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO seat_occupancies (screening_id, seat_id, occupancy_status)
  VALUES (9999, 23, 'AVAILABLE');
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('外键一致性', '占用指向不存在场次', '外键拒绝(1452)', '竟插入成功', 'FAIL');
END $$

-- V05 票指向不存在占用 (screening_id, seat_id)，必须被复合外键拒绝
DROP PROCEDURE IF EXISTS sp_v05_fk_occupancy $$
CREATE PROCEDURE sp_v05_fk_occupancy()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('外键一致性', '票指向不存在占用', '复合外键拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  -- 场次3 属 hall3；座位99 属 hall10，故 (3,99) 无占用记录
  INSERT INTO tickets
    (ticket_number, order_id, screening_id, seat_id,
     row_number_snapshot, column_number_snapshot, ticket_price, ticket_status)
  VALUES ('VTEST-FK-01', 3, 3, 99, 1, 9, 50.00, 'VALID');
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('外键一致性', '票指向不存在占用', '复合外键拒绝', '竟插入成功', 'FAIL');
END $$

-- V06 RESTRICT：有座位引用的影厅不得删除
DROP PROCEDURE IF EXISTS sp_v06_restrict_delete $$
CREATE PROCEDURE sp_v06_restrict_delete()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('外键一致性', '删除有座位的影厅', 'RESTRICT 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  DELETE FROM halls WHERE hall_id = 1;
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('外键一致性', '删除有座位的影厅', 'RESTRICT 拒绝', '竟删除成功', 'FAIL');
END $$

-- ============ 三、非法数据（CHECK / NOT NULL）============

-- V07 非法账户状态
DROP PROCEDURE IF EXISTS sp_v07_bad_user_status $$
CREATE PROCEDURE sp_v07_bad_user_status()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('非法数据', '用户状态非法值', 'CHECK 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO users (username, password_hash, account_status)
  VALUES ('VTEST_BAD_STATUS', SHA2('x', 256), 'INVALID');
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('非法数据', '用户状态非法值', 'CHECK 拒绝', '竟插入成功', 'FAIL');
END $$

-- V08 AVAILABLE 占用却带 order_id（违反 ck_occupancies_owner）
DROP PROCEDURE IF EXISTS sp_v08_owner_mismatch $$
CREATE PROCEDURE sp_v08_owner_mismatch()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('非法数据', 'AVAILABLE 占用带订单号', 'CHECK 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO seat_occupancies (screening_id, seat_id, order_id, occupancy_status)
  VALUES (3, 24, 3, 'AVAILABLE');
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('非法数据', 'AVAILABLE 占用带订单号', 'CHECK 拒绝', '竟插入成功', 'FAIL');
END $$

-- V09 负票价
DROP PROCEDURE IF EXISTS sp_v09_negative_price $$
CREATE PROCEDURE sp_v09_negative_price()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('非法数据', '场次票价为负', 'CHECK 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO screenings
    (movie_id, hall_id, start_time, end_time, ticket_price)
  VALUES (1, 1, '2027-01-01 10:00:00', '2027-01-01 12:00:00', -1.00);
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('非法数据', '场次票价为负', 'CHECK 拒绝', '竟插入成功', 'FAIL');
END $$

-- V10 结束时间不晚于开始时间
DROP PROCEDURE IF EXISTS sp_v10_bad_period $$
CREATE PROCEDURE sp_v10_bad_period()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('非法数据', '结束时间早于开始时间', 'CHECK 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO screenings
    (movie_id, hall_id, start_time, end_time, ticket_price)
  VALUES (1, 1, '2027-01-02 10:00:00', '2027-01-02 09:00:00', 30.00);
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('非法数据', '结束时间早于开始时间', 'CHECK 拒绝', '竟插入成功', 'FAIL');
END $$

-- V11 release_date 为空（v1.1 核心约束）
DROP PROCEDURE IF EXISTS sp_v11_null_release_date $$
CREATE PROCEDURE sp_v11_null_release_date()
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('非法数据', '上映日期为 NULL', 'NOT NULL 拒绝', '已拒绝', 'PASS');
  END;
  START TRANSACTION;
  INSERT INTO movies (title, duration_minutes, release_date, base_price)
  VALUES ('VTEST_NO_DATE', 100, NULL, 30.00);
  ROLLBACK;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('非法数据', '上映日期为 NULL', 'NOT NULL 拒绝', '竟插入成功', 'FAIL');
END $$

-- ============ 四、事务回滚 ============

-- V12 多步写入中途失败，整单回滚（模拟"部分失败可回滚"）
DROP PROCEDURE IF EXISTS sp_v12_rollback $$
CREATE PROCEDURE sp_v12_rollback()
BEGIN
  DECLARE v_before INT DEFAULT 0;
  DECLARE v_after  INT DEFAULT 0;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    ROLLBACK;
    SELECT COUNT(*) INTO v_after FROM tickets WHERE ticket_number LIKE 'VTEST-RB-%';
    INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
    VALUES ('事务回滚', '中途失败整单回滚', '两步均无残留',
            CONCAT('残留票数=', v_after),
            IF(v_after = v_before, 'PASS', 'FAIL'));
  END;
  SELECT COUNT(*) INTO v_before FROM tickets WHERE ticket_number LIKE 'VTEST-RB-%';
  START TRANSACTION;
  -- 第一步合法：订单3(场次3) 占用(3,23) 存在
  INSERT INTO tickets
    (ticket_number, order_id, screening_id, seat_id,
     row_number_snapshot, column_number_snapshot, ticket_price, ticket_status)
  VALUES ('VTEST-RB-01', 3, 3, 23, 1, 3, 50.00, 'VALID');
  -- 第二步故意重复票号，触发唯一键冲突，事务整体回滚
  INSERT INTO tickets
    (ticket_number, order_id, screening_id, seat_id,
     row_number_snapshot, column_number_snapshot, ticket_price, ticket_status)
  VALUES ('VTEST-RB-01', 3, 3, 24, 1, 4, 50.00, 'VALID');
  COMMIT;
END $$

-- ============ 五、业务闭环一致性（只读断言）============

-- V13 购票闭环：订单3 已支付，两张 VALID 票，两座位 SOLD 且归属正确
DROP PROCEDURE IF EXISTS sp_v13_booking_closed_loop $$
CREATE PROCEDURE sp_v13_booking_closed_loop()
BEGIN
  DECLARE v_order_status VARCHAR(20);
  DECLARE v_ticket_cnt   INT;
  DECLARE v_ticket_sum   DECIMAL(10,2);
  DECLARE v_sold_cnt     INT;
  DECLARE v_amount       DECIMAL(10,2);
  SELECT order_status, total_amount INTO v_order_status, v_amount
  FROM orders WHERE order_id = 3;
  SELECT COUNT(*), IFNULL(SUM(ticket_price), 0) INTO v_ticket_cnt, v_ticket_sum
  FROM tickets WHERE order_id = 3 AND ticket_status = 'VALID';
  SELECT COUNT(*) INTO v_sold_cnt
  FROM seat_occupancies
  WHERE screening_id = 3 AND order_id = 3 AND occupancy_status = 'SOLD';
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('业务闭环', '购票后四表状态一致',
          'PAID/2票/100元/2座SOLD',
          CONCAT(v_order_status, '/', v_ticket_cnt, '票/', v_ticket_sum, '元/', v_sold_cnt, '座'),
          IF(v_order_status = 'PAID' AND v_ticket_cnt = 2
             AND v_ticket_sum = 100.00 AND v_amount = 100.00 AND v_sold_cnt = 2,
             'PASS', 'FAIL'));
END $$

-- V14 退票闭环：订单10 已退款，票 REFUNDED 快照保留，座位恢复可售且订单号清空
-- 健壮性：变量先置默认值，样本缺失时输出"缺失"而非 NULL 导致写入失败
DROP PROCEDURE IF EXISTS sp_v14_refund_closed_loop $$
CREATE PROCEDURE sp_v14_refund_closed_loop()
BEGIN
  DECLARE v_order_status VARCHAR(20) DEFAULT '订单10缺失';
  DECLARE v_ticket_status VARCHAR(20) DEFAULT '票15缺失';
  DECLARE v_snapshot VARCHAR(20) DEFAULT '票15缺失';
  DECLARE v_occ_status VARCHAR(20) DEFAULT '占用缺失';
  DECLARE v_occ_order  VARCHAR(20) DEFAULT '占用缺失';
  SELECT IFNULL(order_status, '订单10缺失') INTO v_order_status
  FROM orders WHERE order_id = 10;
  SELECT IFNULL(ticket_status, '票15缺失'),
         IFNULL(CONCAT(row_number_snapshot, ',', column_number_snapshot), '票15缺失')
    INTO v_ticket_status, v_snapshot
  FROM tickets WHERE ticket_id = 15;
  SELECT IFNULL(occupancy_status, '占用缺失'),
         IFNULL(CAST(order_id AS CHAR), 'NULL')
    INTO v_occ_status, v_occ_order
  FROM seat_occupancies WHERE screening_id = 10 AND seat_id = 91;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('业务闭环', '退票后状态与快照保留',
          'REFUNDED/快照保留/AVAILABLE+NULL',
          CONCAT(v_order_status, '/', v_ticket_status, '(', v_snapshot, ')/', v_occ_status, '+', v_occ_order),
          IF(v_order_status = 'REFUNDED' AND v_ticket_status = 'REFUNDED'
             AND v_snapshot = '1,1' AND v_occ_status = 'AVAILABLE' AND v_occ_order = 'NULL',
             'PASS', 'FAIL'));
END $$

-- V15 票房口径：退款票不得计入票房（动态比对，不写死金额）
-- 断言：存在退款票样本，且 全票金额 - 有效票金额 = 退款票金额
DROP PROCEDURE IF EXISTS sp_v15_box_office_scope $$
CREATE PROCEDURE sp_v15_box_office_scope()
BEGIN
  DECLARE v_with_refund DECIMAL(10,2) DEFAULT 0;
  DECLARE v_valid_only  DECIMAL(10,2) DEFAULT 0;
  DECLARE v_refund_sum  DECIMAL(10,2) DEFAULT 0;
  DECLARE v_refund_cnt  INT DEFAULT 0;
  SELECT COUNT(*), IFNULL(SUM(ticket_price), 0) INTO v_refund_cnt, v_refund_sum
  FROM tickets WHERE ticket_status = 'REFUNDED';
  SELECT IFNULL(SUM(ticket_price), 0) INTO v_with_refund FROM tickets;
  SELECT IFNULL(SUM(ticket_price), 0) INTO v_valid_only
  FROM tickets WHERE ticket_status IN ('VALID', 'USED');
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('查询一致性', '退款票不计入票房',
          '差额=退款票金额且退款样本>0',
          CONCAT('全票=', v_with_refund, ',有效票=', v_valid_only,
                 ',退款', v_refund_cnt, '张=', v_refund_sum,
                 ',差额=', v_with_refund - v_valid_only),
          IF(v_refund_cnt > 0 AND v_with_refund - v_valid_only = v_refund_sum, 'PASS', 'FAIL'));
END $$

-- V16 上座率分母：用 seats 实际数量(10)，不是 row_count*column_count(120)
DROP PROCEDURE IF EXISTS sp_v16_occupancy_denominator $$
CREATE PROCEDURE sp_v16_occupancy_denominator()
BEGIN
  DECLARE v_seats_cnt INT;
  DECLARE v_declared  INT;
  SELECT COUNT(*) INTO v_seats_cnt FROM seats WHERE hall_id = 3;
  SELECT row_count * column_count INTO v_declared FROM halls WHERE hall_id = 3;
  INSERT INTO tmp_verify_result(category, case_name, expected, actual, result)
  VALUES ('查询一致性', '上座率分母口径',
          'seats实际数=10(非120)',
          CONCAT('实际座位=', v_seats_cnt, ',排×列=', v_declared),
          IF(v_seats_cnt = 10 AND v_declared = 120, 'PASS', 'FAIL'));
END $$

DELIMITER ;

-- ============ 执行全部验证 ============
CALL sp_v01_pk();
CALL sp_v02_dup_occupancy();
CALL sp_v03_repeat_lock();
CALL sp_v04_fk_screening();
CALL sp_v05_fk_occupancy();
CALL sp_v06_restrict_delete();
CALL sp_v07_bad_user_status();
CALL sp_v08_owner_mismatch();
CALL sp_v09_negative_price();
CALL sp_v10_bad_period();
CALL sp_v11_null_release_date();
CALL sp_v12_rollback();
CALL sp_v13_booking_closed_loop();
CALL sp_v14_refund_closed_loop();
CALL sp_v15_box_office_scope();
CALL sp_v16_occupancy_denominator();

-- ============ 输出验证汇总（截图取这里）============
SELECT seq AS '序号', category AS '类别', case_name AS '验证项',
       expected AS '预期', actual AS '实际', result AS '结果'
FROM tmp_verify_result
ORDER BY seq;

SELECT CONCAT('总计 ', COUNT(*), ' 项，PASS ', SUM(result = 'PASS'),
              ' 项，FAIL ', SUM(result = 'FAIL'), ' 项') AS '验证汇总'
FROM tmp_verify_result;

-- 清理存储过程，保持仓库脚本可重复执行且不残留对象
DROP PROCEDURE IF EXISTS sp_v01_pk;
DROP PROCEDURE IF EXISTS sp_v02_dup_occupancy;
DROP PROCEDURE IF EXISTS sp_v03_repeat_lock;
DROP PROCEDURE IF EXISTS sp_v04_fk_screening;
DROP PROCEDURE IF EXISTS sp_v05_fk_occupancy;
DROP PROCEDURE IF EXISTS sp_v06_restrict_delete;
DROP PROCEDURE IF EXISTS sp_v07_bad_user_status;
DROP PROCEDURE IF EXISTS sp_v08_owner_mismatch;
DROP PROCEDURE IF EXISTS sp_v09_negative_price;
DROP PROCEDURE IF EXISTS sp_v10_bad_period;
DROP PROCEDURE IF EXISTS sp_v11_null_release_date;
DROP PROCEDURE IF EXISTS sp_v12_rollback;
DROP PROCEDURE IF EXISTS sp_v13_booking_closed_loop;
DROP PROCEDURE IF EXISTS sp_v14_refund_closed_loop;
DROP PROCEDURE IF EXISTS sp_v15_box_office_scope;
DROP PROCEDURE IF EXISTS sp_v16_occupancy_denominator;

-- ============================================================
-- 验证脚本结束：全部写入验证已 ROLLBACK，测试数据未被修改
-- ============================================================
