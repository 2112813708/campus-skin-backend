-- 校园皮肤健康管理平台 · 数据库结构（DDL only，不含业务数据）
-- 来源：本地 MySQL 8 库 Makeup（2026-12）
-- 表数：61

SET NAMES utf8mb4;

CREATE TABLE `b_access_token` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `token_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `revoked` tinyint(4) NOT NULL DEFAULT '0',
  `device_info` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `last_used_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_access_token_hash` (`token_hash`),
  KEY `idx_access_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=240 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_ad` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `image` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `link` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_address` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `mobile` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `description` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `def` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `user_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_admin_permission` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `code` varchar(64) NOT NULL,
  `name` varchar(100) NOT NULL,
  `module` varchar(32) NOT NULL,
  `action` varchar(32) NOT NULL,
  `description` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admin_permission_code` (`code`),
  KEY `idx_admin_permission_module` (`module`,`action`)
) ENGINE=InnoDB AUTO_INCREMENT=1090 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_admin_role_permission` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `role_code` varchar(32) NOT NULL,
  `permission_code` varchar(64) NOT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`role_code`,`permission_code`),
  KEY `idx_role_permission_code` (`permission_code`)
) ENGINE=InnoDB AUTO_INCREMENT=1053 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_after_sale` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `order_id` bigint(20) NOT NULL,
  `user_id` bigint(20) NOT NULL,
  `type` varchar(20) NOT NULL DEFAULT 'REFUND',
  `reason` varchar(255) DEFAULT NULL,
  `description` varchar(1000) DEFAULT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'PENDING',
  `review_remark` varchar(500) DEFAULT NULL,
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `due_time` datetime DEFAULT NULL COMMENT '澶勭悊鎴鏃堕棿',
  `escalation_level` tinyint(4) NOT NULL DEFAULT '0' COMMENT '鍗囩骇绾у埆',
  `reminder_time` datetime DEFAULT NULL COMMENT '鏈€杩戞彁閱掓椂闂?,
  `closed_time` datetime DEFAULT NULL COMMENT '澶勭悊瀹屾垚鏃堕棿',
  PRIMARY KEY (`id`),
  KEY `idx_after_sale_order` (`order_id`),
  KEY `idx_after_sale_user` (`user_id`,`status`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_appointment` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL COMMENT '??ID',
  `technician_id` bigint(20) NOT NULL COMMENT '??ID',
  `studio_id` bigint(20) NOT NULL COMMENT '???ID',
  `appointment_date` varchar(20) DEFAULT NULL COMMENT '????',
  `appointment_time` varchar(20) DEFAULT NULL COMMENT '?????',
  `status` varchar(10) DEFAULT '0' COMMENT '???0??? 1??? 2??? 3???',
  `remark` varchar(500) DEFAULT NULL COMMENT '??',
  `create_time` varchar(30) DEFAULT NULL COMMENT '????',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`),
  KEY `idx_technician_id` (`technician_id`),
  KEY `idx_studio_id` (`studio_id`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='?????';

CREATE TABLE `b_banner` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `image` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `thing_id` bigint(20) DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_business_alert_log` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `rule_id` bigint(20) NOT NULL,
  `metric_code` varchar(64) NOT NULL,
  `metric_value` decimal(12,2) NOT NULL,
  `message` varchar(500) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `acknowledged` tinyint(4) NOT NULL DEFAULT '0' COMMENT '鏄惁宸茬‘璁?,
  `ack_by` bigint(20) DEFAULT NULL COMMENT '纭浜?,
  `ack_time` datetime DEFAULT NULL COMMENT '纭鏃堕棿',
  PRIMARY KEY (`id`),
  KEY `idx_alert_log_time` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=24 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_business_alert_rule` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `metric_code` varchar(64) NOT NULL,
  `metric_name` varchar(100) NOT NULL,
  `operator` varchar(8) NOT NULL DEFAULT '<',
  `threshold_value` decimal(12,2) NOT NULL DEFAULT '0.00',
  `enabled` tinyint(4) NOT NULL DEFAULT '1',
  `last_triggered_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alert_metric` (`metric_code`)
) ENGINE=InnoDB AUTO_INCREMENT=175 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_business_report` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `report_date` date NOT NULL,
  `order_count` int(11) NOT NULL DEFAULT '0',
  `paid_order_count` int(11) NOT NULL DEFAULT '0',
  `sales_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `cost_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_profit` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_margin` decimal(8,4) NOT NULL DEFAULT '0.0000',
  `new_user_count` int(11) NOT NULL DEFAULT '0',
  `repeat_buyer_count` int(11) NOT NULL DEFAULT '0',
  `recommendation_ctr` decimal(8,4) NOT NULL DEFAULT '0.0000',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_business_report_date` (`report_date`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_cart_item` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `thing_id` bigint(20) NOT NULL,
  `sku_id` bigint(20) NOT NULL DEFAULT '0',
  `quantity` int(11) NOT NULL DEFAULT '1',
  `checked` tinyint(4) NOT NULL DEFAULT '1',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cart_user_item` (`user_id`,`thing_id`,`sku_id`),
  KEY `idx_cart_user_time` (`user_id`,`update_time`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_classification` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `parent_id` bigint(20) DEFAULT '0' COMMENT '涓婄骇鍒嗙被ID',
  `level` int(11) DEFAULT '1' COMMENT '鍒嗙被灞傜骇',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=67 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_comment` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `comment_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `like_count` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `user_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `thing_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `rating` tinyint(4) NOT NULL DEFAULT '5' COMMENT '璇勫垎',
  `images` varchar(1000) DEFAULT NULL COMMENT '璇勪环鍥剧墖',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_coupon` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '涓婚敭',
  `name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '浼樻儬鍒稿悕绉?,
  `type` tinyint(4) NOT NULL DEFAULT '1' COMMENT '浼樻儬鍒哥被鍨?1-婊″噺鍒?2-鎶樻墸鍒?,
  `discount` decimal(10,2) DEFAULT NULL COMMENT '鎶樻墸鐜?0-1)',
  `threshold` decimal(10,2) DEFAULT NULL COMMENT '浣跨敤闂ㄦ閲戦',
  `amount` decimal(10,2) DEFAULT NULL COMMENT '浼樻儬閲戦',
  `start_time` datetime NOT NULL COMMENT '寮€濮嬫椂闂?,
  `end_time` datetime NOT NULL COMMENT '缁撴潫鏃堕棿',
  `status` tinyint(4) NOT NULL DEFAULT '1' COMMENT '鐘舵€?0-绂佺敤,1-鍚敤',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '鍒涘缓鏃堕棿',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '鏇存柊鏃堕棿',
  `min_member_level` int(11) DEFAULT '1' COMMENT '鏈€浣庝細鍛樼瓑绾?,
  `per_user_limit` int(11) NOT NULL DEFAULT '1' COMMENT '姣忎汉闄愰',
  `stackable` tinyint(4) NOT NULL DEFAULT '1' COMMENT '鏄惁涓庢椿鍔ㄥ彔鍔?,
  `mutual_group` varchar(32) DEFAULT NULL COMMENT '浜掓枼缁?,
  `expiry_remind_days` int(11) NOT NULL DEFAULT '7' COMMENT '鍒版湡鎻愬墠鎻愰啋澶╂暟',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci ROW_FORMAT=DYNAMIC COMMENT='浼樻儬鍒歌〃';

CREATE TABLE `b_data_migration` (
  `version` varchar(64) NOT NULL,
  `applied_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_device` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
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
  KEY `idx_device_status` (`status`,`last_seen_time`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_device_action` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `decision_id` bigint(20) NOT NULL,
  `device_id` varchar(64) NOT NULL,
  `command_type` varchar(32) NOT NULL,
  `command_payload` varchar(1000) DEFAULT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'PENDING',
  `reason` varchar(500) DEFAULT NULL,
  `result_payload` varchar(1000) DEFAULT NULL,
  `requested_by` bigint(20) DEFAULT NULL,
  `expires_at` datetime DEFAULT NULL,
  `sent_time` datetime DEFAULT NULL,
  `ack_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_action_device_status` (`device_id`,`status`,`create_time`),
  KEY `idx_action_decision` (`decision_id`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_device_heartbeat` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `device_id` varchar(64) NOT NULL,
  `firmware_version` varchar(32) DEFAULT NULL,
  `ip_address` varchar(64) DEFAULT NULL,
  `payload` varchar(1000) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_heartbeat_device_time` (`device_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_device_nonce` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `device_id` varchar(64) NOT NULL,
  `nonce` varchar(64) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_nonce` (`device_id`,`nonce`),
  KEY `idx_nonce_time` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=20 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_environment` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '涓婚敭ID',
  `device_id` varchar(50) DEFAULT 'stm32-01',
  `temperature` decimal(5,2) DEFAULT NULL COMMENT '娓╁害 鈩?,
  `humidity` decimal(5,2) DEFAULT NULL COMMENT '婀垮害 %',
  `light` int(11) DEFAULT NULL COMMENT '鍏夌収寮哄害 lux',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '閲囬泦鏃堕棿',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='鐜鐩戞祴鏁版嵁琛?;

CREATE TABLE `b_error_log` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `ip` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `url` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `method` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `content` text COMMENT '寮傚父鍫嗘爤',
  `log_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_finance_settlement` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `settlement_no` varchar(64) NOT NULL,
  `order_count` int(11) NOT NULL DEFAULT '0',
  `sales_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `cost_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_profit` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_margin` decimal(8,4) NOT NULL DEFAULT '0.0000',
  `status` varchar(16) NOT NULL DEFAULT 'SETTLED',
  `operator_id` bigint(20) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_settlement_no` (`settlement_no`),
  KEY `idx_settlement_time` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_finance_settlement_item` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `settlement_id` bigint(20) NOT NULL,
  `order_id` bigint(20) NOT NULL,
  `order_number` varchar(64) NOT NULL,
  `sales_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `cost_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_profit` decimal(12,2) NOT NULL DEFAULT '0.00',
  `gross_margin` decimal(8,4) NOT NULL DEFAULT '0.0000',
  PRIMARY KEY (`id`),
  KEY `idx_settlement_item_batch` (`settlement_id`),
  KEY `idx_settlement_item_order` (`order_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_member_checkin` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `checkin_date` varchar(10) NOT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_date` (`user_id`,`checkin_date`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_notice` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `content` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `important` tinyint(4) NOT NULL DEFAULT '0' COMMENT '鏄惁閲嶈鍏憡',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_notification` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `title` varchar(100) NOT NULL,
  `content` varchar(500) DEFAULT NULL,
  `type` varchar(32) DEFAULT 'ORDER',
  `is_read` tinyint(4) NOT NULL DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_notification_user` (`user_id`,`is_read`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=37 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_op_log` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `re_ip` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `re_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `re_ua` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `re_url` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `re_method` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `re_content` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `access_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=28837 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_order` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `status` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `order_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `pay_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `thing_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `user_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `count` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `order_number` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `receiver_address` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `receiver_name` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `receiver_phone` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `remark` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `price` double(255,2) DEFAULT NULL,
  `coupon_discount` double(255,2) DEFAULT NULL,
  `idempotency_key` varchar(64) DEFAULT NULL COMMENT '涓嬪崟骞傜瓑閿?,
  `sku_id` bigint(20) DEFAULT NULL COMMENT 'SKU ID',
  `promotion_discount` decimal(10,2) DEFAULT '0.00' COMMENT '娲诲姩浼樻儬',
  `owner_admin_id` bigint(20) DEFAULT NULL COMMENT '璐熻矗杩愯惀浜哄憳',
  `logistics_company` varchar(64) DEFAULT NULL COMMENT '鐗╂祦鍏徃',
  `tracking_no` varchar(128) DEFAULT NULL COMMENT '鐗╂祦鍗曞彿',
  `shipped_time` datetime DEFAULT NULL COMMENT '鍙戣揣鏃堕棿',
  `received_time` datetime DEFAULT NULL COMMENT '鏀惰揣鏃堕棿',
  `cancel_reason` varchar(500) DEFAULT NULL COMMENT '鍙栨秷鍘熷洜',
  `cost_amount` decimal(10,2) DEFAULT NULL COMMENT '璁㈠崟鎴愭湰',
  `gross_profit` decimal(10,2) DEFAULT NULL COMMENT '姣涘埄棰?,
  `gross_margin` decimal(8,4) DEFAULT NULL COMMENT '姣涘埄鐜?,
  `settlement_status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT '缁撶畻鐘舵€?,
  `settled_time` datetime DEFAULT NULL COMMENT '缁撶畻鏃堕棿',
  `recommend_request_id` varchar(64) DEFAULT NULL COMMENT '鎺ㄨ崘璇锋眰ID',
  `channel_code` varchar(32) NOT NULL DEFAULT 'DIRECT' COMMENT '璁㈠崟娓犻亾',
  `promotion_id` bigint(20) DEFAULT NULL COMMENT '娲诲姩ID',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_user_idempotency` (`user_id`,`idempotency_key`),
  KEY `idx_order_owner` (`owner_admin_id`,`order_time`)
) ENGINE=InnoDB AUTO_INCREMENT=49 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_order_logistics_event` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `order_id` bigint(20) NOT NULL,
  `event_type` varchar(32) NOT NULL,
  `description` varchar(500) DEFAULT NULL,
  `operator_id` bigint(20) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_logistics_order_time` (`order_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_payment_record` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `payment_no` varchar(64) NOT NULL,
  `order_id` bigint(20) NOT NULL,
  `order_number` varchar(64) NOT NULL,
  `user_id` bigint(20) NOT NULL,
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
  UNIQUE KEY `uk_payment_transaction` (`provider`,`transaction_id`),
  KEY `idx_payment_order` (`order_number`,`status`),
  KEY `idx_payment_user` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=14 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_physical_decision` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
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
  `confidence` decimal(5,4) NOT NULL DEFAULT '0.7000',
  `baseline_temperature` decimal(8,2) DEFAULT NULL,
  `baseline_humidity` decimal(8,2) DEFAULT NULL,
  `baseline_light` decimal(12,2) DEFAULT NULL,
  `effect_start_time` datetime DEFAULT NULL,
  `completed_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_decision_no` (`decision_no`),
  KEY `idx_decision_device_time` (`device_id`,`create_time`),
  KEY `idx_decision_status` (`status`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_points_ledger` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `amount` int(11) NOT NULL,
  `source` varchar(32) NOT NULL,
  `source_id` varchar(64) NOT NULL,
  `remark` varchar(255) DEFAULT NULL,
  `expire_time` datetime DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_points_source` (`user_id`,`source`,`source_id`),
  KEY `idx_points_user_time` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=323 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_promotion` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `type` varchar(32) NOT NULL COMMENT 'FULL_REDUCTION/DISCOUNT/SECKILL',
  `threshold_amount` decimal(10,2) DEFAULT '0.00',
  `discount_amount` decimal(10,2) DEFAULT '0.00',
  `discount_rate` decimal(5,2) DEFAULT NULL,
  `scope_type` varchar(16) NOT NULL DEFAULT 'ALL' COMMENT 'ALL/CATEGORY/THING',
  `scope_id` bigint(20) DEFAULT NULL,
  `stackable` tinyint(4) NOT NULL DEFAULT '0',
  `start_time` datetime NOT NULL,
  `end_time` datetime NOT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '1',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `spend_budget` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '娲诲姩棰勭畻',
  `actual_spend` decimal(12,2) NOT NULL DEFAULT '0.00' COMMENT '瀹為檯娲诲姩鏀嚭',
  PRIMARY KEY (`id`),
  KEY `idx_promotion_time` (`status`,`start_time`,`end_time`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_purchase_order` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `purchase_no` varchar(64) NOT NULL,
  `supplier_id` bigint(20) NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `total_amount` decimal(12,2) NOT NULL DEFAULT '0.00',
  `remark` varchar(500) DEFAULT NULL,
  `created_by` bigint(20) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `received_time` datetime DEFAULT NULL,
  `warehouse_id` bigint(20) NOT NULL DEFAULT '1' COMMENT '鏀惰揣浠撳簱',
  `approver_id` bigint(20) DEFAULT NULL COMMENT '瀹℃壒浜?,
  `approved_time` datetime DEFAULT NULL COMMENT '瀹℃壒鏃堕棿',
  `approval_remark` varchar(500) DEFAULT NULL COMMENT '瀹℃壒鎰忚',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_purchase_no` (`purchase_no`),
  KEY `idx_purchase_supplier` (`supplier_id`,`status`),
  KEY `idx_purchase_time` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_purchase_order_item` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `purchase_id` bigint(20) NOT NULL,
  `thing_id` bigint(20) NOT NULL,
  `sku_id` bigint(20) NOT NULL DEFAULT '0',
  `quantity` int(11) NOT NULL,
  `unit_cost` decimal(10,2) NOT NULL DEFAULT '0.00',
  `subtotal` decimal(12,2) NOT NULL DEFAULT '0.00',
  PRIMARY KEY (`id`),
  KEY `idx_purchase_item_order` (`purchase_id`),
  KEY `idx_purchase_item_thing` (`thing_id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_recommend_exposure` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL,
  `user_id` bigint(20) DEFAULT NULL,
  `anonymous_id` varchar(64) DEFAULT NULL,
  `thing_id` bigint(20) NOT NULL,
  `rank_no` int(11) NOT NULL DEFAULT '0',
  `strategy` varchar(64) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_recommend_request` (`request_id`,`rank_no`),
  KEY `idx_recommend_user_time` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=747 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_recommend_feedback` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `request_id` varchar(64) NOT NULL,
  `thing_id` bigint(20) NOT NULL,
  `event_type` varchar(24) NOT NULL,
  `reward` decimal(10,4) NOT NULL DEFAULT '0.0000',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_feedback_request` (`request_id`,`event_type`),
  KEY `idx_feedback_thing` (`thing_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_refresh_token` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `token_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `revoked` tinyint(4) NOT NULL DEFAULT '0',
  `device_info` varchar(255) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  `last_used_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_refresh_token_hash` (`token_hash`),
  KEY `idx_refresh_user` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=240 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_skin_report` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `image` varchar(255) DEFAULT NULL,
  `skin_type` varchar(50) DEFAULT NULL,
  `skin_score` int(11) DEFAULT NULL,
  `oil_score` int(11) DEFAULT NULL,
  `moisture_score` int(11) DEFAULT NULL,
  `sensitivity_score` int(11) DEFAULT NULL,
  `acne_score` int(11) DEFAULT NULL,
  `redness_score` int(11) DEFAULT NULL,
  `pores_score` int(11) DEFAULT NULL,
  `dark_circle_score` int(11) DEFAULT NULL,
  `advice` text,
  `detector` varchar(32) DEFAULT NULL,
  `quality_score` int(11) DEFAULT NULL,
  `quality_json` text,
  `score_version` varchar(32) DEFAULT NULL,
  `create_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_stock_batch` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` bigint(20) NOT NULL,
  `sku_id` bigint(20) NOT NULL DEFAULT '0',
  `supplier_id` bigint(20) DEFAULT NULL,
  `purchase_id` bigint(20) DEFAULT NULL,
  `batch_no` varchar(64) NOT NULL,
  `quantity` int(11) NOT NULL DEFAULT '0',
  `remaining_quantity` int(11) NOT NULL DEFAULT '0',
  `unit_cost` decimal(10,2) NOT NULL DEFAULT '0.00',
  `production_date` date DEFAULT NULL,
  `expiry_date` date DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'AVAILABLE',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `warehouse_id` bigint(20) NOT NULL DEFAULT '1' COMMENT '鎵€鍦ㄤ粨搴?,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stock_batch_no` (`batch_no`),
  KEY `idx_stock_batch_thing` (`thing_id`,`status`),
  KEY `idx_stock_batch_expiry` (`expiry_date`,`status`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_stock_outbound` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `outbound_no` varchar(64) NOT NULL,
  `warehouse_id` bigint(20) NOT NULL DEFAULT '1',
  `reason` varchar(200) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'COMPLETED',
  `operator_id` bigint(20) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_outbound_no` (`outbound_no`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_stock_outbound_item` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `outbound_id` bigint(20) NOT NULL,
  `thing_id` bigint(20) NOT NULL,
  `sku_id` bigint(20) NOT NULL DEFAULT '0',
  `quantity` int(11) NOT NULL,
  `unit_cost` decimal(10,2) NOT NULL DEFAULT '0.00',
  PRIMARY KEY (`id`),
  KEY `idx_outbound_item` (`outbound_id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_studio` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL COMMENT '?????',
  `location` varchar(200) DEFAULT NULL COMMENT '??',
  `description` text COMMENT '??',
  `status` varchar(10) DEFAULT '1' COMMENT '???1?? 0??',
  `current_appointment_id` bigint(20) DEFAULT NULL COMMENT '????ID',
  `create_time` varchar(30) DEFAULT NULL COMMENT '????',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='??????';

CREATE TABLE `b_supplier` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `contact_name` varchar(64) DEFAULT NULL,
  `phone` varchar(32) DEFAULT NULL,
  `address` varchar(255) DEFAULT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '1',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_supplier_name` (`name`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_tag` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `tag_type` varchar(20) DEFAULT '鍔熸晥' COMMENT '鏍囩缁村害',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=129 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_technician` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL COMMENT '????',
  `avatar` varchar(255) DEFAULT NULL COMMENT '????',
  `specialty` varchar(200) DEFAULT NULL COMMENT '????',
  `intro` text COMMENT '????',
  `status` varchar(10) DEFAULT '1' COMMENT '???1?? 0??',
  `create_time` varchar(30) DEFAULT NULL COMMENT '????',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='?????';

CREATE TABLE `b_thing` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `cover` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `description` longtext CHARACTER SET utf8 COLLATE utf8_general_ci,
  `price` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `status` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `repertory` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `score` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `pv` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `recommend_count` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `wish_count` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `collect_count` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `classification_id` bigint(20) DEFAULT NULL,
  `sales_count` int(11) NOT NULL DEFAULT '0' COMMENT '閿€閲?,
  `cost_price` decimal(10,2) DEFAULT NULL COMMENT '鎴愭湰浠?,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=61 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_thing_collect` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `user_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_thing_image` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` bigint(20) NOT NULL,
  `image` varchar(255) NOT NULL,
  `sort_order` int(11) NOT NULL DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_thing_image` (`thing_id`,`image`),
  KEY `idx_thing_image_sort` (`thing_id`,`sort_order`)
) ENGINE=InnoDB AUTO_INCREMENT=46 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_thing_sku` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` bigint(20) NOT NULL,
  `spec_name` varchar(64) NOT NULL,
  `spec_value` varchar(64) NOT NULL,
  `price` decimal(10,2) NOT NULL DEFAULT '0.00',
  `stock` int(11) NOT NULL DEFAULT '0',
  `image` varchar(255) DEFAULT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '1',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_thing_spec` (`thing_id`,`spec_name`,`spec_value`),
  KEY `idx_sku_thing` (`thing_id`)
) ENGINE=InnoDB AUTO_INCREMENT=52 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_thing_tag` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` bigint(20) DEFAULT NULL,
  `tag_id` bigint(20) DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=1645 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_thing_wish` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `thing_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `user_id` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_user` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `username` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `password` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `nickname` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `mobile` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `email` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `description` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `role` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `status` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `score` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `avatar` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `token` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `create_time` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `push_email` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `push_switch` varchar(255) CHARACTER SET utf8 COLLATE utf8_general_ci DEFAULT NULL,
  `admin_role` varchar(32) DEFAULT 'SUPER' COMMENT '绠＄悊鍛樿鑹?,
  `growth_value` int(11) NOT NULL DEFAULT '0' COMMENT '浼氬憳鎴愰暱鍊?,
  `level_expire_time` datetime DEFAULT NULL COMMENT '绛夌骇鏈夋晥鏈?,
  `data_scope` varchar(16) NOT NULL DEFAULT 'ALL' COMMENT '鏁版嵁鑼冨洿锛欰LL/TODAY/SELF',
  `login_count` int(11) NOT NULL DEFAULT '0' COMMENT '绱鐧诲綍娆℃暟',
  `last_login_time` datetime DEFAULT NULL COMMENT '鏈€杩戠櫥褰曟椂闂?,
  `real_name` varchar(64) DEFAULT NULL COMMENT '鐪熷疄濮撳悕',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=52 DEFAULT CHARSET=utf8 ROW_FORMAT=DYNAMIC;

CREATE TABLE `b_user_behavior_event` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) DEFAULT NULL,
  `anonymous_id` varchar(64) DEFAULT NULL,
  `event_type` varchar(32) NOT NULL,
  `thing_id` bigint(20) DEFAULT NULL,
  `scene` varchar(32) DEFAULT NULL,
  `source` varchar(32) DEFAULT NULL,
  `request_id` varchar(64) DEFAULT NULL,
  `metadata` varchar(1000) DEFAULT NULL,
  `event_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_behavior_user_time` (`user_id`,`event_time`),
  KEY `idx_behavior_anon_time` (`anonymous_id`,`event_time`),
  KEY `idx_behavior_thing_time` (`thing_id`,`event_time`),
  KEY `idx_behavior_type_time` (`event_type`,`event_time`)
) ENGINE=InnoDB AUTO_INCREMENT=48 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_user_consent` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `agreement_type` varchar(24) NOT NULL,
  `version` varchar(32) NOT NULL,
  `consented` tinyint(4) NOT NULL DEFAULT '1',
  `request_ip` varchar(64) DEFAULT NULL,
  `user_agent` varchar(500) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_agreement_version` (`user_id`,`agreement_type`,`version`),
  KEY `idx_consent_user` (`user_id`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=27 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_user_coupon` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '涓婚敭',
  `user_id` bigint(20) NOT NULL COMMENT '鐢ㄦ埛ID',
  `coupon_id` bigint(20) NOT NULL COMMENT '浼樻儬鍒窱D',
  `order_id` bigint(20) DEFAULT NULL COMMENT '浣跨敤鐨勮鍗旾D',
  `status` tinyint(4) NOT NULL DEFAULT '1' COMMENT '鐘舵€?0-宸蹭娇鐢?1-鏈娇鐢?2-宸茶繃鏈?,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '鏇存柊鏃堕棿',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '棰嗗彇鏃堕棿',
  `use_time` datetime DEFAULT NULL COMMENT '浣跨敤鏃堕棿',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_user_id` (`user_id`) USING BTREE,
  KEY `idx_coupon_id` (`coupon_id`) USING BTREE
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci ROW_FORMAT=DYNAMIC COMMENT='鐢ㄦ埛浼樻儬鍒歌〃';

CREATE TABLE `b_user_profile_tag` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `tag_type` varchar(32) NOT NULL,
  `tag_value` varchar(64) NOT NULL,
  `score` int(11) NOT NULL DEFAULT '0',
  `source` varchar(64) DEFAULT NULL,
  `version` int(11) NOT NULL DEFAULT '1',
  `expire_time` datetime DEFAULT NULL,
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_profile_tag` (`user_id`,`tag_type`,`tag_value`),
  KEY `idx_profile_tag_lookup` (`tag_type`,`tag_value`,`score`)
) ENGINE=InnoDB AUTO_INCREMENT=66 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_user_segment_campaign` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `segment_type` varchar(32) NOT NULL,
  `segment_value` varchar(64) NOT NULL,
  `channel` varchar(32) NOT NULL DEFAULT 'IN_APP',
  `content` varchar(1000) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'DRAFT',
  `target_count` int(11) NOT NULL DEFAULT '0',
  `sent_count` int(11) NOT NULL DEFAULT '0',
  `created_by` bigint(20) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `sent_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_segment_campaign_status` (`status`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_verification_code` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `scene` varchar(32) NOT NULL,
  `channel` varchar(16) NOT NULL,
  `target` varchar(128) NOT NULL,
  `code_hash` varchar(64) NOT NULL,
  `expire_time` datetime NOT NULL,
  `used` tinyint(4) NOT NULL DEFAULT '0',
  `attempt_count` int(11) NOT NULL DEFAULT '0',
  `request_ip` varchar(64) DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_verification_lookup` (`scene`,`target`,`used`,`expire_time`),
  KEY `idx_verification_ip_time` (`request_ip`,`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `b_warehouse` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `code` varchar(32) NOT NULL,
  `name` varchar(100) NOT NULL,
  `location` varchar(255) DEFAULT NULL,
  `status` tinyint(4) NOT NULL DEFAULT '1',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_warehouse_code` (`code`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
