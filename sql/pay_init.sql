-- ============================================================
-- 支付模块：payment 支付单表 + sys_config 演示参数
-- 支付采用「网关回调驱动」：订单状态唯一由 /pay/mock/notify 回调迁移，
-- 本表是支付凭证与退款记录的落库处，trade_no 唯一索引保证回调幂等。
-- 注意：不用 || 拼接（MySQL 默认按逻辑或求值），统一 CONCAT。
-- 重复执行安全（information_schema 判断），与 fix_*.sql 风格一致。
-- ============================================================
USE `waimai`;

-- 1) payment 表
SET @exist_tbl := (SELECT COUNT(*) FROM information_schema.TABLES
                   WHERE TABLE_SCHEMA = DATABASE()
                     AND TABLE_NAME = 'payment');
SET @sql := IF(@exist_tbl = 0,
    CONCAT(
    'CREATE TABLE `payment` (',
    '`id`            BIGINT        NOT NULL AUTO_INCREMENT, ',
    '`order_id`      BIGINT        NOT NULL COMMENT ''订单ID'', ',
    '`order_no`      VARCHAR(64)   NOT NULL COMMENT ''订单号'', ',
    '`user_id`       BIGINT        NOT NULL, ',
    '`amount`        DECIMAL(10,2) NOT NULL COMMENT ''支付金额'', ',
    '`channel`       VARCHAR(16)   NOT NULL DEFAULT ''MOCK'' COMMENT ''MOCK/ALIPAY/WXPAY'', ',
    '`status`        VARCHAR(16)   NOT NULL DEFAULT ''CREATED'' COMMENT ''CREATED/SUCCESS/CLOSED/REFUNDED'', ',
    '`trade_no`      VARCHAR(64)   NOT NULL COMMENT ''支付流水号（幂等键）'', ',
    '`pay_time`      DATETIME      NULL, ',
    '`refund_no`     VARCHAR(64)   NULL COMMENT ''退款流水号'', ',
    '`refund_amount` DECIMAL(10,2) NULL, ',
    '`refund_time`   DATETIME      NULL, ',
    '`fail_reason`   VARCHAR(255)  NULL COMMENT ''Mock 失败开关触发时的原因'', ',
    '`created_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP, ',
    '`updated_at`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, ',
    'PRIMARY KEY (`id`), ',
    'UNIQUE KEY `uk_trade_no` (`trade_no`), ',
    'KEY `idx_order_id` (`order_id`), ',
    'KEY `idx_user_id` (`user_id`) ',
    ') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT=''支付单（含模拟网关凭证与退款记录）'''),
    'SELECT ''[skip] payment 表已存在'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2) sys_config 演示参数（键不存在才插入，幂等；DataInitializer 启动时也会兜底）
SET @sql := IF(
    (SELECT COUNT(*) FROM `sys_config` WHERE `config_key` = 'pay.mock.fail_rate') = 0,
    CONCAT(
    'INSERT INTO `sys_config` (`config_key`, `config_value`, `description`) VALUES ',
    '(''pay.mock.fail_rate'', ''0'',    ''模拟支付失败率(0~1)，用于演示支付异常分支''), ',
    '(''pay.mock.delay_ms'',  ''2000'', ''模拟收银台处理时长(毫秒)''), ',
    '(''pay.cashier.base_url'', '''',   ''扫码收银台地址前缀，留空则自动探测局域网IP'')'),
    'SELECT ''[skip] pay.* 参数已存在'' AS msg');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 校验
SELECT COLUMN_NAME, COLUMN_TYPE, COLUMN_COMMENT FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'payment' ORDER BY ORDINAL_POSITION;
SELECT `config_key`, `config_value` FROM `sys_config` WHERE `config_key` LIKE 'pay.%';
