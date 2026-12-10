package com.waimai.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 增量表结构自动守卫（幂等 CREATE TABLE IF NOT EXISTS）。
 * 防止新拉库或漏跑增量 SQL 时出现竞价大厅（hall_offer/hall_winner）或流量分析表缺失报错。
 */
@Slf4j
@Order(1)
@Component
@RequiredArgsConstructor
public class SchemaInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        try {
            ensureBidHallTables();
            ensureShopTrafficTable();
            ensureDishFavoriteTable();
            ensureChatMessageCardsColumn();
            ensureDishRichColumns();
            log.info("[SchemaInitializer] 增量表结构校验完成（hall_offer / hall_winner / shop_traffic_event / dish_favorite / chat_message.cards_json / dish 富详情列）");
        } catch (Exception e) {
            log.warn("[SchemaInitializer] 自动建表校验异常（不影响已有功能启动）: {}", e.getMessage());
        }
    }

    private void ensureBidHallTables() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS hall_offer (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
                  merchant_id BIGINT NOT NULL COMMENT '商家ID',
                  week_key VARCHAR(10) NOT NULL COMMENT '自然周标识，如 2026-W41',
                  amount DECIMAL(10,2) NOT NULL COMMENT '本周出价（元/周）',
                  offer_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次出价时间（同价排序依据，改价不更新）',
                  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近改价时间',
                  UNIQUE KEY uk_merchant_week (merchant_id, week_key),
                  KEY idx_week_amount (week_key, amount)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='竞价大厅-每周出价'
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS hall_winner (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
                  week_key VARCHAR(10) NOT NULL COMMENT '自然周标识',
                  merchant_id BIGINT NOT NULL COMMENT '中标商家ID',
                  amount DECIMAL(10,2) NOT NULL COMMENT '中标出价（元/周）',
                  rank_no INT NOT NULL COMMENT '名次 1-3',
                  settled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '结算时间',
                  UNIQUE KEY uk_week_rank (week_key, rank_no),
                  UNIQUE KEY uk_week_merchant (week_key, merchant_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='竞价大厅-每周中标存档（每周一凌晨结算上一周）'
                """);
    }

    private void ensureShopTrafficTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS shop_traffic_event (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
                  merchant_id BIGINT NOT NULL COMMENT '商家ID',
                  user_id BIGINT DEFAULT NULL COMMENT '登录用户ID（匿名访客可空）',
                  visitor_key VARCHAR(64) NOT NULL COMMENT '访客去重标识（已登录为 u:{userId}，未登录为访客ID）',
                  event_type VARCHAR(24) NOT NULL COMMENT '事件类型：IMPRESSION / ENTER / CART_ADD / ORDER',
                  source VARCHAR(32) NOT NULL DEFAULT 'DIRECT' COMMENT '来源渠道：HOME_HALL / STAR_HALL / SEARCH / SEARCH_AD / RECOMMEND / AI_CHAT / DIRECT',
                  dish_id BIGINT DEFAULT NULL COMMENT '关联菜品ID',
                  order_id BIGINT DEFAULT NULL COMMENT '关联订单ID',
                  amount DECIMAL(10,2) DEFAULT NULL COMMENT '关联金额',
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
                  KEY idx_merchant_time_type (merchant_id, created_at, event_type),
                  KEY idx_time_type (created_at, event_type),
                  KEY idx_merchant_source (merchant_id, source, created_at),
                  KEY idx_visitor_merchant (visitor_key, merchant_id, created_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='店铺流量与转化埋点事件'
                """);
    }

    private void ensureDishFavoriteTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS dish_favorite (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
                  user_id BIGINT NOT NULL COMMENT '用户ID',
                  merchant_id BIGINT NOT NULL COMMENT '商家ID',
                  dish_id BIGINT NOT NULL COMMENT '菜品ID',
                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
                  UNIQUE KEY uk_user_dish (user_id, dish_id),
                  KEY idx_user_time (user_id, created_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户菜品收藏'
                """);
    }

    private void ensureChatMessageCardsColumn() {
        Integer exists = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'chat_message' AND COLUMN_NAME = 'cards_json'
                """, Integer.class);
        if (exists != null && exists == 0) {
            jdbcTemplate.execute("ALTER TABLE chat_message ADD COLUMN cards_json LONGTEXT NULL COMMENT 'AI交互卡片JSON快照'");
        }
    }

    private void ensureDishRichColumns() {
        ensureColumn("dish", "ingredients", "VARCHAR(500) NULL COMMENT '主要用料'");
        ensureColumn("dish", "portion", "VARCHAR(100) NULL COMMENT '份量规格'");
        ensureColumn("dish", "flavor", "VARCHAR(100) NULL COMMENT '口味/辣度说明'");
        ensureColumn("dish", "merchant_note", "VARCHAR(500) NULL COMMENT '商家注释/温馨提示'");
        ensureColumn("dish", "detail_images", "LONGTEXT NULL COMMENT '商品实拍详情多图JSON数组'");
        ensureColumn("dish", "combo_items", "LONGTEXT NULL COMMENT '套餐内容明细JSON数组'");
        ensureColumn("dish", "specs_json", "LONGTEXT NULL COMMENT '可选多规格配置JSON数组'");
        ensureColumn("order_item", "spec_text", "VARCHAR(200) NULL COMMENT '下单选择的规格组合文案'");
        ensureColumn("merchant", "full_reduction_json", "VARCHAR(500) NULL COMMENT '店铺满减规则JSON数组'");
    }

    private void ensureColumn(String table, String column, String definition) {
        Integer exists = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
                """, Integer.class, table, column);
        if (exists != null && exists == 0) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }
}
