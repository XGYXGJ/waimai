-- 竞价大厅：首页「本周星选」每周 3 个展示位，商户按自然周出价，价高者得（同价先出价者靠前）
-- 幂等脚本：可重复执行

CREATE TABLE IF NOT EXISTS hall_offer (
  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
  merchant_id BIGINT NOT NULL COMMENT '商家ID',
  week_key VARCHAR(10) NOT NULL COMMENT '自然周标识，如 2026-W41',
  amount DECIMAL(10,2) NOT NULL COMMENT '本周出价（元/周）',
  offer_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次出价时间（同价排序依据，改价不更新）',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近改价时间',
  UNIQUE KEY uk_merchant_week (merchant_id, week_key),
  KEY idx_week_amount (week_key, amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='竞价大厅-每周出价';

CREATE TABLE IF NOT EXISTS hall_winner (
  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
  week_key VARCHAR(10) NOT NULL COMMENT '自然周标识',
  merchant_id BIGINT NOT NULL COMMENT '中标商家ID',
  amount DECIMAL(10,2) NOT NULL COMMENT '中标出价（元/周）',
  rank_no INT NOT NULL COMMENT '名次 1-3',
  settled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '结算时间',
  UNIQUE KEY uk_week_rank (week_key, rank_no),
  UNIQUE KEY uk_week_merchant (week_key, merchant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='竞价大厅-每周中标存档（每周一凌晨结算上一周）';
