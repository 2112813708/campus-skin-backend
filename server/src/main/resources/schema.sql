CREATE TABLE IF NOT EXISTS `b_environment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_id` varchar(50) DEFAULT 'stm32-01',
  `temperature` varchar(20) DEFAULT NULL,
  `humidity` varchar(20) DEFAULT NULL,
  `light` varchar(20) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_device_create` (`device_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_skin_report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `image` varchar(255) DEFAULT NULL,
  `skin_type` varchar(50) DEFAULT NULL,
  `skin_score` int DEFAULT NULL,
  `oil_score` int DEFAULT NULL,
  `moisture_score` int DEFAULT NULL,
  `sensitivity_score` int DEFAULT NULL,
  `acne_score` int DEFAULT NULL,
  `redness_score` int DEFAULT NULL,
  `pores_score` int DEFAULT NULL,
  `dark_circle_score` int DEFAULT NULL,
  `advice` text,
  `detector` varchar(32) DEFAULT NULL,
  `quality_score` int DEFAULT NULL,
  `quality_json` text,
  `score_version` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @dbname = DATABASE();

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_skin_report' AND COLUMN_NAME='detector') > 0,
  'SELECT 1',
  'ALTER TABLE b_skin_report ADD COLUMN detector varchar(32) DEFAULT NULL AFTER advice'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_skin_report' AND COLUMN_NAME='quality_score') > 0,
  'SELECT 1',
  'ALTER TABLE b_skin_report ADD COLUMN quality_score int DEFAULT NULL AFTER detector'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_skin_report' AND COLUMN_NAME='quality_json') > 0,
  'SELECT 1',
  'ALTER TABLE b_skin_report ADD COLUMN quality_json text AFTER quality_score'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_skin_report' AND COLUMN_NAME='score_version') > 0,
  'SELECT 1',
  'ALTER TABLE b_skin_report ADD COLUMN score_version varchar(32) DEFAULT NULL AFTER quality_json'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_member_checkin` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `checkin_date` varchar(10) NOT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_date` (`user_id`, `checkin_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 兼容旧数据库：为分类增加三级分类字段
SET @dbname = DATABASE();
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_classification' AND COLUMN_NAME='parent_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_classification ADD COLUMN parent_id bigint DEFAULT 0 COMMENT ''上级分类ID'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ============================================================
-- 行为画像、推荐反馈与物理 AI 设备闭环
-- ============================================================

-- 统一用户行为事件。匿名行为通过 anonymous_id 记录，登录后可通过 merge_key 关联。
CREATE TABLE IF NOT EXISTS `b_user_behavior_event` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL,
  `anonymous_id` varchar(64) DEFAULT NULL,
  `event_type` varchar(32) NOT NULL,
  `thing_id` bigint DEFAULT NULL,
  `scene` varchar(32) DEFAULT NULL,
  `source` varchar(32) DEFAULT NULL,
  `request_id` varchar(64) DEFAULT NULL,
  `metadata` varchar(1000) DEFAULT NULL,
  `event_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_behavior_user_time` (`user_id`, `event_time`),
  KEY `idx_behavior_anon_time` (`anonymous_id`, `event_time`),
  KEY `idx_behavior_thing_time` (`thing_id`, `event_time`),
  KEY `idx_behavior_type_time` (`event_type`, `event_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户画像标签。score 为 0-100，有效期到期后可重新计算。
CREATE TABLE IF NOT EXISTS `b_user_profile_tag` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `tag_type` varchar(32) NOT NULL,
  `tag_value` varchar(64) NOT NULL,
  `score` int NOT NULL DEFAULT 0,
  `source` varchar(64) DEFAULT NULL,
  `version` int NOT NULL DEFAULT 1,
  `expire_time` datetime DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profile_tag` (`user_id`, `tag_type`, `tag_value`),
  KEY `idx_profile_tag_lookup` (`tag_type`, `tag_value`, `score`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 推荐结果曝光，用于 CTR/CVR 和 A/B 评估。
CREATE TABLE IF NOT EXISTS `b_recommend_exposure` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL,
  `user_id` bigint DEFAULT NULL,
  `anonymous_id` varchar(64) DEFAULT NULL,
  `thing_id` bigint NOT NULL,
  `rank_no` int NOT NULL DEFAULT 0,
  `strategy` varchar(64) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_recommend_request` (`request_id`, `rank_no`),
  KEY `idx_recommend_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 推荐反馈，event_type 支持 impression/click/cart/purchase/refund。
CREATE TABLE IF NOT EXISTS `b_recommend_feedback` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL,
  `thing_id` bigint NOT NULL,
  `event_type` varchar(24) NOT NULL,
  `reward` decimal(10,4) NOT NULL DEFAULT 0.0000,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_feedback_request` (`request_id`, `event_type`),
  KEY `idx_feedback_thing` (`thing_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 服务端购物车，支持登录用户跨设备恢复。
CREATE TABLE IF NOT EXISTS `b_cart_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `thing_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL DEFAULT 0,
  `quantity` int NOT NULL DEFAULT 1,
  `checked` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cart_user_item` (`user_id`, `thing_id`, `sku_id`),
  KEY `idx_cart_user_time` (`user_id`, `update_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 物联网设备注册。device_secret 仅用于课程演示，生产环境应迁移到 KMS/密钥服务。
CREATE TABLE IF NOT EXISTS `b_device` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_id` varchar(64) NOT NULL,
  `device_name` varchar(100) NOT NULL,
  `location` varchar(100) DEFAULT NULL,
  `device_secret` varchar(128) NOT NULL,
  `firmware_version` varchar(32) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'OFFLINE',
  `last_seen_time` datetime DEFAULT NULL,
  `capabilities` varchar(500) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_id` (`device_id`),
  KEY `idx_device_status` (`status`, `last_seen_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 设备心跳历史，保留短周期运行诊断能力。
CREATE TABLE IF NOT EXISTS `b_device_heartbeat` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_id` varchar(64) NOT NULL,
  `firmware_version` varchar(32) DEFAULT NULL,
  `ip_address` varchar(64) DEFAULT NULL,
  `payload` varchar(1000) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_heartbeat_device_time` (`device_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 防重放 nonce。生产环境按时间窗口定期归档。
CREATE TABLE IF NOT EXISTS `b_device_nonce` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `device_id` varchar(64) NOT NULL,
  `nonce` varchar(64) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_nonce` (`device_id`, `nonce`),
  KEY `idx_nonce_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 物理 AI 决策。保存触发条件、动作、期望效果和实际效果。
CREATE TABLE IF NOT EXISTS `b_physical_decision` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `decision_no` varchar(64) NOT NULL,
  `device_id` varchar(64) NOT NULL,
  `trigger_type` varchar(32) NOT NULL,
  `trigger_value` varchar(255) DEFAULT NULL,
  `context_json` varchar(2000) DEFAULT NULL,
  `rule_code` varchar(64) NOT NULL,
  `action_type` varchar(32) NOT NULL,
  `action_payload` varchar(1000) DEFAULT NULL,
  `expected_effect` varchar(500) DEFAULT NULL,
  `actual_effect` varchar(500) DEFAULT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'PENDING',
  `confidence` decimal(5,4) NOT NULL DEFAULT 0.7000,
  `baseline_temperature` decimal(8,2) DEFAULT NULL,
  `baseline_humidity` decimal(8,2) DEFAULT NULL,
  `baseline_light` decimal(12,2) DEFAULT NULL,
  `effect_start_time` datetime DEFAULT NULL,
  `completed_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_decision_no` (`decision_no`),
  KEY `idx_decision_device_time` (`device_id`, `create_time`),
  KEY `idx_decision_status` (`status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 设备动作队列。设备通过认证接口拉取并 ACK，支持超时和失败重试。
CREATE TABLE IF NOT EXISTS `b_device_action` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `decision_id` bigint NOT NULL,
  `device_id` varchar(64) NOT NULL,
  `command_type` varchar(32) NOT NULL,
  `command_payload` varchar(1000) DEFAULT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'PENDING',
  `reason` varchar(500) DEFAULT NULL,
  `result_payload` varchar(1000) DEFAULT NULL,
  `requested_by` bigint DEFAULT NULL,
  `expires_at` datetime DEFAULT NULL,
  `sent_time` datetime DEFAULT NULL,
  `ack_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_action_device_status` (`device_id`, `status`, `create_time`),
  KEY `idx_action_decision` (`decision_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 订单物流轨迹。状态变化和物流节点统一记录，前台可按时间线展示。
CREATE TABLE IF NOT EXISTS `b_order_logistics_event` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `event_type` varchar(32) NOT NULL,
  `description` varchar(500) DEFAULT NULL,
  `operator_id` bigint DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_logistics_order_time` (`order_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 订单物流信息和收货时间。
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='logistics_company') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN logistics_company varchar(64) DEFAULT NULL COMMENT ''物流公司'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='tracking_no') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN tracking_no varchar(128) DEFAULT NULL COMMENT ''物流单号'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='shipped_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN shipped_time datetime DEFAULT NULL COMMENT ''发货时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='received_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN received_time datetime DEFAULT NULL COMMENT ''收货时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='cancel_reason') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN cancel_reason varchar(500) DEFAULT NULL COMMENT ''取消原因'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 商品成本价，用于毛利和结算分析。未设置时不伪造利润数据。
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_thing' AND COLUMN_NAME='cost_price') > 0,
  'SELECT 1',
  'ALTER TABLE b_thing ADD COLUMN cost_price decimal(10,2) DEFAULT NULL COMMENT ''成本价'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='cost_amount') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN cost_amount decimal(10,2) DEFAULT NULL COMMENT ''订单成本'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='gross_profit') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN gross_profit decimal(10,2) DEFAULT NULL COMMENT ''毛利额'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='gross_margin') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN gross_margin decimal(8,4) DEFAULT NULL COMMENT ''毛利率'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='settlement_status') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN settlement_status varchar(16) NOT NULL DEFAULT ''PENDING'' COMMENT ''结算状态'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='settled_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN settled_time datetime DEFAULT NULL COMMENT ''结算时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='recommend_request_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN recommend_request_id varchar(64) DEFAULT NULL COMMENT ''推荐请求ID'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_finance_settlement` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `settlement_no` varchar(64) NOT NULL,
  `order_count` int NOT NULL DEFAULT 0,
  `sales_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `cost_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_profit` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_margin` decimal(8,4) NOT NULL DEFAULT 0.0000,
  `status` varchar(16) NOT NULL DEFAULT 'SETTLED',
  `operator_id` bigint DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_no` (`settlement_no`),
  KEY `idx_settlement_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_finance_settlement_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `settlement_id` bigint NOT NULL,
  `order_id` bigint NOT NULL,
  `order_number` varchar(64) NOT NULL,
  `sales_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `cost_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_profit` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_margin` decimal(8,4) NOT NULL DEFAULT 0.0000,
  PRIMARY KEY (`id`),
  KEY `idx_settlement_item_batch` (`settlement_id`),
  KEY `idx_settlement_item_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='channel_code') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN channel_code varchar(32) NOT NULL DEFAULT ''DIRECT'' COMMENT ''订单渠道'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_after_sale' AND COLUMN_NAME='due_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_after_sale ADD COLUMN due_time datetime DEFAULT NULL COMMENT ''处理截止时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_after_sale' AND COLUMN_NAME='escalation_level') > 0,
  'SELECT 1',
  'ALTER TABLE b_after_sale ADD COLUMN escalation_level tinyint NOT NULL DEFAULT 0 COMMENT ''升级级别'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_after_sale' AND COLUMN_NAME='reminder_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_after_sale ADD COLUMN reminder_time datetime DEFAULT NULL COMMENT ''最近提醒时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_after_sale' AND COLUMN_NAME='closed_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_after_sale ADD COLUMN closed_time datetime DEFAULT NULL COMMENT ''处理完成时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE b_after_sale
SET due_time = date_add(create_time, interval 24 hour)
WHERE due_time IS NULL;

UPDATE b_after_sale
SET closed_time = update_time
WHERE status <> 'PENDING' AND closed_time IS NULL;

-- 供应商、采购、批次库存与经营快照。
CREATE TABLE IF NOT EXISTS `b_supplier` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `contact_name` varchar(64) DEFAULT NULL,
  `phone` varchar(32) DEFAULT NULL,
  `address` varchar(255) DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_supplier_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_purchase_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `purchase_no` varchar(64) NOT NULL,
  `supplier_id` bigint NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `total_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `remark` varchar(500) DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `received_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_purchase_no` (`purchase_no`),
  KEY `idx_purchase_supplier` (`supplier_id`, `status`),
  KEY `idx_purchase_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_purchase_order_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `purchase_id` bigint NOT NULL,
  `thing_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL DEFAULT 0,
  `quantity` int NOT NULL,
  `unit_cost` decimal(10,2) NOT NULL DEFAULT 0.00,
  `subtotal` decimal(12,2) NOT NULL DEFAULT 0.00,
  PRIMARY KEY (`id`),
  KEY `idx_purchase_item_order` (`purchase_id`),
  KEY `idx_purchase_item_thing` (`thing_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_stock_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `thing_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL DEFAULT 0,
  `supplier_id` bigint DEFAULT NULL,
  `purchase_id` bigint DEFAULT NULL,
  `batch_no` varchar(64) NOT NULL,
  `quantity` int NOT NULL DEFAULT 0,
  `remaining_quantity` int NOT NULL DEFAULT 0,
  `unit_cost` decimal(10,2) NOT NULL DEFAULT 0.00,
  `production_date` date DEFAULT NULL,
  `expiry_date` date DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'AVAILABLE',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stock_batch_no` (`batch_no`),
  KEY `idx_stock_batch_thing` (`thing_id`, `status`),
  KEY `idx_stock_batch_expiry` (`expiry_date`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_promotion' AND COLUMN_NAME='spend_budget') > 0,
  'SELECT 1',
  'ALTER TABLE b_promotion ADD COLUMN spend_budget decimal(12,2) NOT NULL DEFAULT 0.00 COMMENT ''活动预算'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_promotion' AND COLUMN_NAME='actual_spend') > 0,
  'SELECT 1',
  'ALTER TABLE b_promotion ADD COLUMN actual_spend decimal(12,2) NOT NULL DEFAULT 0.00 COMMENT ''实际活动支出'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='promotion_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN promotion_id bigint DEFAULT NULL COMMENT ''活动ID'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_business_report` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `report_date` date NOT NULL,
  `order_count` int NOT NULL DEFAULT 0,
  `paid_order_count` int NOT NULL DEFAULT 0,
  `sales_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `cost_amount` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_profit` decimal(12,2) NOT NULL DEFAULT 0.00,
  `gross_margin` decimal(8,4) NOT NULL DEFAULT 0.0000,
  `new_user_count` int NOT NULL DEFAULT 0,
  `repeat_buyer_count` int NOT NULL DEFAULT 0,
  `recommendation_ctr` decimal(8,4) NOT NULL DEFAULT 0.0000,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_business_report_date` (`report_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 多仓、采购审批、批次出库、用户触达和经营预警。
CREATE TABLE IF NOT EXISTS `b_warehouse` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(32) NOT NULL,
  `name` varchar(100) NOT NULL,
  `location` varchar(255) DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_warehouse_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO b_warehouse(id,code,name,location,status)
VALUES (1,'MAIN','校园主仓','创业园一楼',1);

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_purchase_order' AND COLUMN_NAME='warehouse_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_purchase_order ADD COLUMN warehouse_id bigint NOT NULL DEFAULT 1 COMMENT ''收货仓库'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_purchase_order' AND COLUMN_NAME='approver_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_purchase_order ADD COLUMN approver_id bigint DEFAULT NULL COMMENT ''审批人'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_purchase_order' AND COLUMN_NAME='approved_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_purchase_order ADD COLUMN approved_time datetime DEFAULT NULL COMMENT ''审批时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_purchase_order' AND COLUMN_NAME='approval_remark') > 0,
  'SELECT 1',
  'ALTER TABLE b_purchase_order ADD COLUMN approval_remark varchar(500) DEFAULT NULL COMMENT ''审批意见'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_stock_batch' AND COLUMN_NAME='warehouse_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_stock_batch ADD COLUMN warehouse_id bigint NOT NULL DEFAULT 1 COMMENT ''所在仓库'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_stock_outbound` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `outbound_no` varchar(64) NOT NULL,
  `warehouse_id` bigint NOT NULL DEFAULT 1,
  `reason` varchar(200) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'COMPLETED',
  `operator_id` bigint DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_outbound_no` (`outbound_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_stock_outbound_item` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `outbound_id` bigint NOT NULL,
  `thing_id` bigint NOT NULL,
  `sku_id` bigint NOT NULL DEFAULT 0,
  `quantity` int NOT NULL,
  `unit_cost` decimal(10,2) NOT NULL DEFAULT 0.00,
  PRIMARY KEY (`id`),
  KEY `idx_outbound_item` (`outbound_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_user_segment_campaign` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `segment_type` varchar(32) NOT NULL,
  `segment_value` varchar(64) NOT NULL,
  `channel` varchar(32) NOT NULL DEFAULT 'IN_APP',
  `content` varchar(1000) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT',
  `target_count` int NOT NULL DEFAULT 0,
  `sent_count` int NOT NULL DEFAULT 0,
  `created_by` bigint DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `sent_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_segment_campaign_status` (`status`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_business_alert_rule` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `metric_code` varchar(64) NOT NULL,
  `metric_name` varchar(100) NOT NULL,
  `operator` varchar(8) NOT NULL DEFAULT '<',
  `threshold_value` decimal(12,2) NOT NULL DEFAULT 0.00,
  `enabled` tinyint NOT NULL DEFAULT 1,
  `last_triggered_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alert_metric` (`metric_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO b_business_alert_rule(metric_code,metric_name,operator,threshold_value,enabled)
VALUES
('daily_sales','当日销售额','<',100,1),
('daily_gross_margin','当日毛利率','<',25,1),
('low_stock_count','低库存商品数','>',5,1),
('overdue_after_sale','逾期售后数','>',0,1);

CREATE TABLE IF NOT EXISTS `b_business_alert_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `rule_id` bigint NOT NULL,
  `metric_code` varchar(64) NOT NULL,
  `metric_value` decimal(12,2) NOT NULL,
  `message` varchar(500) NOT NULL,
  `acknowledged` tinyint NOT NULL DEFAULT 0,
  `ack_by` bigint DEFAULT NULL,
  `ack_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_alert_log_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_business_alert_log' AND COLUMN_NAME='acknowledged') > 0,
  'SELECT 1',
  'ALTER TABLE b_business_alert_log ADD COLUMN acknowledged tinyint NOT NULL DEFAULT 0 COMMENT ''是否已确认'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_business_alert_log' AND COLUMN_NAME='ack_by') > 0,
  'SELECT 1',
  'ALTER TABLE b_business_alert_log ADD COLUMN ack_by bigint DEFAULT NULL COMMENT ''确认人'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_business_alert_log' AND COLUMN_NAME='ack_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_business_alert_log ADD COLUMN ack_time datetime DEFAULT NULL COMMENT ''确认时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 公告重要标记
CREATE TABLE IF NOT EXISTS `b_notice` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(255) NOT NULL,
  `content` text NOT NULL,
  `important` tinyint NOT NULL DEFAULT 0,
  `create_time` varchar(32) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_notice' AND COLUMN_NAME='important') > 0,
  'SELECT 1',
  'ALTER TABLE b_notice ADD COLUMN important tinyint NOT NULL DEFAULT 0 COMMENT ''是否重要公告'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 管理员登录统计
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='login_count') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN login_count int NOT NULL DEFAULT 0 COMMENT ''累计登录次数'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='last_login_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN last_login_time datetime DEFAULT NULL COMMENT ''最近登录时间'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='real_name') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN real_name varchar(64) DEFAULT NULL COMMENT ''真实姓名'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 商品 SKU 规格
CREATE TABLE IF NOT EXISTS `b_thing_sku` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `thing_id` bigint NOT NULL,
  `spec_name` varchar(64) NOT NULL,
  `spec_value` varchar(64) NOT NULL,
  `price` decimal(10,2) NOT NULL DEFAULT 0.00,
  `stock` int NOT NULL DEFAULT 0,
  `image` varchar(255) DEFAULT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_thing_spec` (`thing_id`, `spec_name`, `spec_value`),
  KEY `idx_sku_thing` (`thing_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 兼容旧数据库：订单关联 SKU
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='sku_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN sku_id bigint DEFAULT NULL COMMENT ''SKU ID'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 为已有商品补充默认 SKU，保证历史商品也能按 SKU 下单
INSERT INTO b_thing_sku (thing_id, spec_name, spec_value, price, stock, status)
SELECT t.id, '规格', '默认规格', CAST(t.price AS DECIMAL(10,2)), CAST(COALESCE(NULLIF(t.repertory, ''), '0') AS UNSIGNED), 1
FROM b_thing t
WHERE NOT EXISTS (
  SELECT 1 FROM b_thing_sku s WHERE s.thing_id = t.id
);

-- 兼容旧数据库：优惠券支持设置最低会员等级
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_coupon' AND COLUMN_NAME='min_member_level') > 0,
  'SELECT 1',
  'ALTER TABLE b_coupon ADD COLUMN min_member_level int DEFAULT 1 COMMENT ''最低会员等级'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_classification' AND COLUMN_NAME='level') > 0,
  'SELECT 1',
  'ALTER TABLE b_classification ADD COLUMN level int DEFAULT 1 COMMENT ''分类层级'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 兼容旧数据库：为标签增加标签维度
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_tag' AND COLUMN_NAME='tag_type') > 0,
  'SELECT 1',
  'ALTER TABLE b_tag ADD COLUMN tag_type varchar(20) DEFAULT ''功效'' COMMENT ''标签维度'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_access_token` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `token_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `revoked` tinyint NOT NULL DEFAULT 0,
  `device_info` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `last_used_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_access_token_hash` (`token_hash`),
  KEY `idx_access_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_refresh_token` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `token_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `revoked` tinyint NOT NULL DEFAULT 0,
  `device_info` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `last_used_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refresh_token_hash` (`token_hash`),
  KEY `idx_refresh_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 兼容旧数据库：订单幂等键与唯一索引
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='idempotency_key') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN idempotency_key varchar(64) DEFAULT NULL COMMENT ''下单幂等键'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND INDEX_NAME='uk_user_idempotency') > 0,
  'SELECT 1',
  'CREATE UNIQUE INDEX uk_user_idempotency ON b_order(user_id, idempotency_key)'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 积分流水账本
CREATE TABLE IF NOT EXISTS `b_points_ledger` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `amount` int NOT NULL,
  `source` varchar(32) NOT NULL,
  `source_id` varchar(64) NOT NULL,
  `remark` varchar(255) DEFAULT NULL,
  `expire_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_points_source` (`user_id`, `source`, `source_id`),
  KEY `idx_points_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 回填历史消费积分和签到积分，避免升级后积分明细为空
INSERT IGNORE INTO b_points_ledger (user_id, amount, source, source_id, remark, expire_time, create_time)
SELECT user_id, FLOOR(CAST(price AS DECIMAL(10,2))), 'ORDER', CAST(id AS CHAR),
       CONCAT('订单消费：', order_number), DATE_ADD(NOW(), INTERVAL 365 DAY), NOW()
FROM b_order
WHERE status IN ('2','3','4','5','6') AND CAST(price AS DECIMAL(10,2)) >= 1;

INSERT IGNORE INTO b_points_ledger (user_id, amount, source, source_id, remark, expire_time, create_time)
SELECT user_id, 5, 'CHECKIN', checkin_date, '每日签到奖励',
       DATE_ADD(STR_TO_DATE(checkin_date, '%Y-%m-%d'), INTERVAL 365 DAY), create_time
FROM b_member_checkin;

-- 商品实际销量
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_thing' AND COLUMN_NAME='sales_count') > 0,
  'SELECT 1',
  'ALTER TABLE b_thing ADD COLUMN sales_count int NOT NULL DEFAULT 0 COMMENT ''销量'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE b_thing t
SET t.sales_count = (
  SELECT COALESCE(SUM(CAST(o.count AS UNSIGNED)), 0)
  FROM b_order o
  WHERE o.thing_id = CAST(t.id AS CHAR)
    AND o.status IN ('2','3','4','5','6')
);

-- 管理员 RBAC 角色
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='admin_role') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN admin_role varchar(32) DEFAULT ''SUPER'' COMMENT ''管理员角色'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE b_user SET admin_role = 'SUPER' WHERE role = '3' AND (admin_role IS NULL OR admin_role = '');

CREATE TABLE IF NOT EXISTS `b_notification` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `title` varchar(100) NOT NULL,
  `content` varchar(500) DEFAULT NULL,
  `type` varchar(32) DEFAULT 'ORDER',
  `is_read` tinyint NOT NULL DEFAULT 0,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_notification_user` (`user_id`, `is_read`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 优惠券叠加、限领和到期提醒规则
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_coupon' AND COLUMN_NAME='per_user_limit') > 0,
  'SELECT 1',
  'ALTER TABLE b_coupon ADD COLUMN per_user_limit int NOT NULL DEFAULT 1 COMMENT ''每人限领'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_coupon' AND COLUMN_NAME='stackable') > 0,
  'SELECT 1',
  'ALTER TABLE b_coupon ADD COLUMN stackable tinyint NOT NULL DEFAULT 1 COMMENT ''是否与活动叠加'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_coupon' AND COLUMN_NAME='mutual_group') > 0,
  'SELECT 1',
  'ALTER TABLE b_coupon ADD COLUMN mutual_group varchar(32) DEFAULT NULL COMMENT ''互斥组'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_coupon' AND COLUMN_NAME='expiry_remind_days') > 0,
  'SELECT 1',
  'ALTER TABLE b_coupon ADD COLUMN expiry_remind_days int NOT NULL DEFAULT 7 COMMENT ''到期提前提醒天数'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 会员成长值与等级有效期
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='growth_value') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN growth_value int NOT NULL DEFAULT 0 COMMENT ''会员成长值'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='level_expire_time') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN level_expire_time datetime DEFAULT NULL COMMENT ''等级有效期'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE b_user u
SET u.growth_value = (
  SELECT COALESCE(SUM(CASE WHEN amount > 0 THEN amount ELSE 0 END), 0)
  FROM b_points_ledger p WHERE p.user_id = u.id
)
WHERE u.role = '1' AND u.growth_value = 0;

UPDATE b_user
SET level_expire_time = date_add(now(), interval 1 year)
WHERE role = '1' AND level_expire_time IS NULL;

-- 售后退款工单
CREATE TABLE IF NOT EXISTS `b_after_sale` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `type` varchar(20) NOT NULL DEFAULT 'REFUND',
  `reason` varchar(255) DEFAULT NULL,
  `description` varchar(1000) DEFAULT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PENDING',
  `review_remark` varchar(500) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_after_sale_order` (`order_id`),
  KEY `idx_after_sale_user` (`user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 商品多图
CREATE TABLE IF NOT EXISTS `b_thing_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `thing_id` bigint NOT NULL,
  `image` varchar(255) NOT NULL,
  `sort_order` int NOT NULL DEFAULT 0,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_thing_image` (`thing_id`, `image`),
  KEY `idx_thing_image_sort` (`thing_id`, `sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 评价评分和晒图
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_comment' AND COLUMN_NAME='rating') > 0,
  'SELECT 1',
  'ALTER TABLE b_comment ADD COLUMN rating tinyint NOT NULL DEFAULT 5 COMMENT ''评分'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_comment' AND COLUMN_NAME='images') > 0,
  'SELECT 1',
  'ALTER TABLE b_comment ADD COLUMN images varchar(1000) DEFAULT NULL COMMENT ''评价图片'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 促销活动与订单活动优惠
CREATE TABLE IF NOT EXISTS `b_promotion` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `type` varchar(32) NOT NULL COMMENT 'FULL_REDUCTION/DISCOUNT/SECKILL',
  `threshold_amount` decimal(10,2) DEFAULT 0.00,
  `discount_amount` decimal(10,2) DEFAULT 0.00,
  `discount_rate` decimal(5,2) DEFAULT NULL,
  `scope_type` varchar(16) NOT NULL DEFAULT 'ALL' COMMENT 'ALL/CATEGORY/THING',
  `scope_id` bigint DEFAULT NULL,
  `stackable` tinyint NOT NULL DEFAULT 0,
  `start_time` datetime NOT NULL,
  `end_time` datetime NOT NULL,
  `status` tinyint NOT NULL DEFAULT 1,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_promotion_time` (`status`, `start_time`, `end_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='promotion_discount') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN promotion_discount decimal(10,2) DEFAULT 0.00 COMMENT ''活动优惠'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 更细的后台运营权限和数据范围
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_user' AND COLUMN_NAME='data_scope') > 0,
  'SELECT 1',
  'ALTER TABLE b_user ADD COLUMN data_scope varchar(16) NOT NULL DEFAULT ''ALL'' COMMENT ''数据范围：ALL/TODAY/SELF'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS `b_admin_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(64) NOT NULL,
  `name` varchar(100) NOT NULL,
  `module` varchar(32) NOT NULL,
  `action` varchar(32) NOT NULL,
  `description` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admin_permission_code` (`code`),
  KEY `idx_admin_permission_module` (`module`, `action`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `b_admin_role_permission` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `role_code` varchar(32) NOT NULL,
  `permission_code` varchar(64) NOT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`role_code`, `permission_code`),
  KEY `idx_role_permission_code` (`permission_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 邮箱/短信验证码。验证码只保存摘要，不保存明文。
CREATE TABLE IF NOT EXISTS `b_verification_code` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `scene` varchar(32) NOT NULL,
  `channel` varchar(16) NOT NULL,
  `target` varchar(128) NOT NULL,
  `code_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `used` tinyint NOT NULL DEFAULT 0,
  `attempt_count` int NOT NULL DEFAULT 0,
  `request_ip` varchar(64) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_verification_lookup` (`scene`, `target`, `used`, `expire_time`),
  KEY `idx_verification_ip_time` (`request_ip`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 统一支付流水，支持沙箱、微信支付和支付宝。
CREATE TABLE IF NOT EXISTS `b_payment_record` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `payment_no` varchar(64) NOT NULL,
  `order_id` bigint NOT NULL,
  `order_number` varchar(64) NOT NULL,
  `user_id` bigint NOT NULL,
  `provider` varchar(24) NOT NULL,
  `amount` decimal(10,2) NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'CREATED',
  `transaction_id` varchar(128) DEFAULT NULL,
  `request_payload` text,
  `callback_payload` text,
  `fail_reason` varchar(500) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `pay_time` datetime DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_no` (`payment_no`),
  UNIQUE KEY `uk_payment_transaction` (`provider`, `transaction_id`),
  KEY `idx_payment_order` (`order_number`, `status`),
  KEY `idx_payment_user` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户协议与隐私政策同意记录，保留版本和 IP/UA。
CREATE TABLE IF NOT EXISTS `b_user_consent` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `agreement_type` varchar(24) NOT NULL,
  `version` varchar(32) NOT NULL,
  `consented` tinyint NOT NULL DEFAULT 1,
  `request_ip` varchar(64) DEFAULT NULL,
  `user_agent` varchar(500) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_agreement_version` (`user_id`, `agreement_type`, `version`),
  KEY `idx_consent_user` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 数据权限归属：订单可由指定运营人员负责。
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND COLUMN_NAME='owner_admin_id') > 0,
  'SELECT 1',
  'ALTER TABLE b_order ADD COLUMN owner_admin_id bigint DEFAULT NULL COMMENT ''负责运营人员'''
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_order' AND INDEX_NAME='idx_order_owner') > 0,
  'SELECT 1',
  'CREATE INDEX idx_order_owner ON b_order(owner_admin_id, order_time)'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 异常堆栈可能超过旧表的 varchar(255)，升级为 text，避免记录错误日志时再次失败。
SET @preparedStatement = (SELECT IF(
  (SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
   WHERE TABLE_SCHEMA=@dbname AND TABLE_NAME='b_error_log'
     AND COLUMN_NAME='content' AND DATA_TYPE <> 'text') > 0,
  'ALTER TABLE b_error_log MODIFY COLUMN content text DEFAULT NULL COMMENT ''异常堆栈''',
  'SELECT 1'
));
PREPARE stmt FROM @preparedStatement;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
