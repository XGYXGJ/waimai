-- 店铺流量与转化分析埋点事件表（幂等脚本，可重复执行）
-- 用于统计：店外曝光人数/次数、进店人数/次数、进店来源渠道、进店购买率、菜品购买率及竞价投流 ROI

CREATE TABLE IF NOT EXISTS shop_traffic_event (
  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
  merchant_id BIGINT NOT NULL COMMENT '商家ID',
  user_id BIGINT DEFAULT NULL COMMENT '登录用户ID（匿名访客可空）',
  visitor_key VARCHAR(64) NOT NULL COMMENT '访客去重标识（已登录为 u:{userId}，未登录为访客ID）',
  event_type VARCHAR(24) NOT NULL COMMENT '事件类型：IMPRESSION(店外曝光) / ENTER(进店浏览) / CART_ADD(加购菜品) / ORDER(下单转化)',
  source VARCHAR(32) NOT NULL DEFAULT 'DIRECT' COMMENT '来源渠道：HOME_HALL(大厅列表) / STAR_HALL(星选竞价位) / SEARCH(搜索进入) / SEARCH_AD(搜索竞价广告) / RECOMMEND(爆品推荐) / AI_CHAT(AI助手) / DIRECT(其他直达)',
  dish_id BIGINT DEFAULT NULL COMMENT '关联菜品ID（加购/下单明细时记录）',
  order_id BIGINT DEFAULT NULL COMMENT '关联订单ID（下单事件记录）',
  amount DECIMAL(10,2) DEFAULT NULL COMMENT '关联金额（下单实付或菜品金额）',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  KEY idx_merchant_time_type (merchant_id, created_at, event_type),
  KEY idx_time_type (created_at, event_type),
  KEY idx_merchant_source (merchant_id, source, created_at),
  KEY idx_visitor_merchant (visitor_key, merchant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='店铺流量与转化埋点事件';
