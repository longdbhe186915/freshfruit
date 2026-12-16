-- FreshFruit: current Railway schema, structure only.
-- Exported: 2026-12-16T17:55:55.077294300+07:00[Asia/Ho_Chi_Minh]
-- Source MySQL: 9.7.4
-- Objects: 55 tables, 18 views, 7 functions, 1 procedures, 23 triggers.
-- Select an EMPTY database before importing. No CREATE DATABASE or USE is forced.
-- No row data, passwords, account grants, DEFINER identities, or connection settings are included.
-- Import user needs CREATE, REFERENCES, CREATE VIEW, CREATE ROUTINE and TRIGGER privileges.

SET @export_foreign_key_checks = @@SESSION.foreign_key_checks;
SET @export_sql_mode = @@SESSION.sql_mode;
SET @export_time_zone = @@SESSION.time_zone;
SET @export_character_set_client = @@SESSION.character_set_client;
SET @export_character_set_results = @@SESSION.character_set_results;
SET @export_collation_connection = @@SESSION.collation_connection;
SET SESSION foreign_key_checks = 0;
SET SESSION time_zone = '+00:00';
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- TABLE addresses
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `addresses` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `recipient_name` varchar(150) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `address_line` varchar(500) NOT NULL,
  `zone_id` bigint unsigned NOT NULL COMMENT 'phai la vung cap con (kiem o tang ung dung)',
  `is_default` tinyint(1) NOT NULL DEFAULT '0',
  `default_guard` bigint unsigned GENERATED ALWAYS AS (if(`is_default`,`user_id`,NULL)) VIRTUAL COMMENT 'VIRTUAL: user_id co FK CASCADE, STORED khong cho phep',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_addresses_default_guard` (`default_guard`),
  KEY `fk_addresses_user` (`user_id`),
  KEY `fk_addresses_zone` (`zone_id`),
  CONSTRAINT `fk_addresses_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_addresses_zone` FOREIGN KEY (`zone_id`) REFERENCES `delivery_zones` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dia chi giao hang cua khach';

-- TABLE app_settings
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `app_settings` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `setting_key` varchar(100) NOT NULL,
  `value_text` varchar(1000) NOT NULL,
  `data_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'setting_data_type') STORED NOT NULL,
  `data_type_code` varchar(50) NOT NULL,
  `min_value` decimal(20,4) DEFAULT NULL COMMENT 'NULL = khong gioi han duoi',
  `max_value` decimal(20,4) DEFAULT NULL COMMENT 'NULL = khong gioi han tren',
  `unit` varchar(30) DEFAULT NULL COMMENT 'NULL = khong don vi',
  `description` varchar(255) DEFAULT NULL COMMENT 'NULL = chua co mo ta',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_app_settings_key` (`shop_id`,`setting_key`),
  KEY `fk_app_settings_type` (`data_type_lk`,`data_type_code`),
  CONSTRAINT `fk_app_settings_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_app_settings_type` FOREIGN KEY (`data_type_lk`, `data_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_app_settings_range` CHECK (((`min_value` is null) or (`max_value` is null) or (`min_value` <= `max_value`)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Cau hinh he thong theo shop, co kieu va gioi han gia tri';

-- TABLE auth_tokens
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `auth_tokens` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `token_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'auth_token_type') STORED NOT NULL,
  `token_type_code` varchar(50) NOT NULL,
  `token_hash` char(64) NOT NULL,
  `device_label` varchar(150) DEFAULT NULL COMMENT 'NULL = khong gan thiet bi (OTP)',
  `expires_at` datetime(3) NOT NULL,
  `attempts` int NOT NULL DEFAULT '0',
  `consumed_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua dung',
  `revoked_at` datetime(3) DEFAULT NULL COMMENT 'NULL = con hieu luc',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_auth_tokens_hash` (`token_hash`),
  KEY `fk_auth_tokens_type` (`token_type_lk`,`token_type_code`),
  KEY `ix_auth_tokens_user_type_exp` (`user_id`,`token_type_code`,`expires_at`),
  CONSTRAINT `fk_auth_tokens_type` FOREIGN KEY (`token_type_lk`, `token_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_auth_tokens_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `ck_auth_tokens_attempts` CHECK ((`attempts` >= 0)),
  CONSTRAINT `ck_auth_tokens_expiry` CHECK ((`expires_at` > `created_at`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Ma xac thuc: OTP, refresh token, dat lai mat khau';

-- TABLE campaign_products
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `campaign_products` (
  `campaign_id` bigint unsigned NOT NULL,
  `product_id` bigint unsigned NOT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`campaign_id`,`product_id`),
  KEY `fk_campaign_products_product` (`product_id`),
  CONSTRAINT `fk_campaign_products_campaign` FOREIGN KEY (`campaign_id`) REFERENCES `campaigns` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_campaign_products_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='San pham tham gia chien dich va gia khuyen mai';

-- TABLE campaigns
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `campaigns` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `name` varchar(200) NOT NULL,
  `banner_url` varchar(500) NOT NULL,
  `description` varchar(1000) NOT NULL,
  `starts_at` datetime(3) NOT NULL,
  `ends_at` datetime(3) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'campaign_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_campaigns_shop` (`shop_id`),
  KEY `fk_campaigns_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_campaigns_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_campaigns_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_campaigns_period` CHECK ((`ends_at` > `starts_at`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Chien dich khuyen mai theo thoi gian';

-- TABLE cart_items
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `cart_items` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `cart_id` bigint unsigned NOT NULL,
  `variant_id` bigint unsigned DEFAULT NULL,
  `combo_id` bigint unsigned DEFAULT NULL,
  `quantity` int NOT NULL,
  `unit_price_when_added` decimal(15,2) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_cart_items_variant` (`cart_id`,`variant_id`),
  UNIQUE KEY `uq_cart_items_combo` (`cart_id`,`combo_id`),
  KEY `fk_cart_items_combo` (`combo_id`),
  KEY `fk_cart_items_variant` (`variant_id`),
  CONSTRAINT `fk_cart_items_cart` FOREIGN KEY (`cart_id`) REFERENCES `carts` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_cart_items_combo` FOREIGN KEY (`combo_id`) REFERENCES `combos` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_cart_items_variant` FOREIGN KEY (`variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_cart_items_price` CHECK ((`unit_price_when_added` >= 0)),
  CONSTRAINT `ck_cart_items_qty` CHECK ((`quantity` > 0)),
  CONSTRAINT `ck_cart_items_target` CHECK (((`variant_id` is null) <> (`combo_id` is null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong trong gio hang';

-- TABLE carts
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `carts` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = gio khach (guest_token)',
  `guest_token` char(64) DEFAULT NULL COMMENT 'NULL = gio cua tai khoan',
  `expires_at` datetime(3) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_carts_user` (`user_id`),
  UNIQUE KEY `uq_carts_guest` (`guest_token`),
  CONSTRAINT `fk_carts_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_carts_owner` CHECK (((`user_id` is null) <> (`guest_token` is null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Gio hang cua khach';

-- TABLE categories
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `categories` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `name` varchar(150) NOT NULL,
  `description` varchar(500) DEFAULT NULL COMMENT 'NULL = chua mo ta',
  `sort_order` int NOT NULL DEFAULT '0',
  `is_visible` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_categories_name` (`shop_id`,`name`),
  CONSTRAINT `fk_categories_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Danh muc san pham';

-- TABLE combo_items
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `combo_items` (
  `combo_id` bigint unsigned NOT NULL,
  `variant_id` bigint unsigned NOT NULL,
  `quantity` int NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`combo_id`,`variant_id`),
  KEY `fk_combo_items_variant` (`variant_id`),
  CONSTRAINT `fk_combo_items_combo` FOREIGN KEY (`combo_id`) REFERENCES `combos` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_combo_items_variant` FOREIGN KEY (`variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_combo_items_qty` CHECK ((`quantity` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Thanh phan bien the trong combo';

-- TABLE combos
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `combos` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `name` varchar(200) NOT NULL,
  `description` varchar(1000) NOT NULL,
  `price` decimal(15,2) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'combo_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `image_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_combos_name` (`shop_id`,`name`),
  KEY `fk_combos_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_combos_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_combos_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_combos_price` CHECK ((`price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Combo san pham ban tron goi';

-- TABLE complaint_events
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `complaint_events` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `complaint_id` bigint unsigned NOT NULL,
  `actor_id` bigint unsigned NOT NULL,
  `event_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'complaint_event_type') STORED NOT NULL,
  `event_type_code` varchar(50) NOT NULL,
  `note` varchar(2000) NOT NULL,
  `photos` json DEFAULT NULL COMMENT 'NULL = khong co anh; mang URL',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_complaint_events_actor` (`actor_id`),
  KEY `fk_complaint_events_type` (`event_type_lk`,`event_type_code`),
  KEY `ix_complaint_events_complaint` (`complaint_id`,`created_at`),
  CONSTRAINT `fk_complaint_events_actor` FOREIGN KEY (`actor_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaint_events_complaint` FOREIGN KEY (`complaint_id`) REFERENCES `complaints` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaint_events_type` FOREIGN KEY (`event_type_lk`, `event_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_complaint_events_photos` CHECK (((`photos` is null) or (json_type(`photos`) = _utf8mb4'ARRAY')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong thoi gian xu ly khieu nai, khong sua';

-- TABLE complaint_items
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `complaint_items` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `complaint_id` bigint unsigned NOT NULL,
  `order_item_id` bigint unsigned NOT NULL,
  `quantity` int NOT NULL,
  `blocks_new_claim` tinyint(1) NOT NULL DEFAULT '1' COMMENT 'Chan khieu nai trung khi dang xu ly hoac da boi thuong',
  `open_guard` bigint unsigned GENERATED ALWAYS AS (if(`blocks_new_claim`,`order_item_id`,NULL)) STORED,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_complaint_items_item` (`complaint_id`,`order_item_id`),
  UNIQUE KEY `uq_complaint_items_open` (`open_guard`),
  KEY `fk_complaint_items_item` (`order_item_id`),
  CONSTRAINT `fk_complaint_items_complaint` FOREIGN KEY (`complaint_id`) REFERENCES `complaints` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaint_items_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_items` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_complaint_items_qty` CHECK ((`quantity` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong don bi khieu nai va so luong';

-- TABLE complaints
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `complaints` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `user_id` bigint unsigned NOT NULL,
  `reason_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'complaint_reason') STORED NOT NULL,
  `reason_code` varchar(50) NOT NULL,
  `description` varchar(2000) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'complaint_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `photos` json NOT NULL COMMENT 'mang URL anh minh chung (co the rong)',
  `resolution_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'resolution_type') STORED NOT NULL,
  `resolution_type_code` varchar(50) DEFAULT NULL COMMENT 'NULL = chua xu ly',
  `refund_amount` decimal(15,2) DEFAULT NULL COMMENT 'So tien hoan duoc duyet; chi tinh doanh thu khi compensated_at co gia tri',
  `resolution_note` varchar(2000) DEFAULT NULL,
  `compensation_proof_url` varchar(500) DEFAULT NULL,
  `compensated_at` datetime(3) DEFAULT NULL COMMENT 'Thoi diem da hoan tien ngoai he thong / cap voucher thanh cong',
  `compensation_voucher_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = khong boi thuong bang voucher',
  `resolved_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua xu ly',
  `resolved_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua xu ly',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_complaints_comp_voucher` (`compensation_voucher_id`),
  KEY `ix_complaints_status_created` (`status_code`,`created_at`),
  KEY `fk_complaints_order` (`order_id`),
  KEY `fk_complaints_user` (`user_id`),
  KEY `fk_complaints_reason` (`reason_lk`,`reason_code`),
  KEY `fk_complaints_status` (`status_lk`,`status_code`),
  KEY `fk_complaints_resolution` (`resolution_type_lk`,`resolution_type_code`),
  KEY `fk_complaints_resolver` (`resolved_by`),
  CONSTRAINT `fk_complaints_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_reason` FOREIGN KEY (`reason_lk`, `reason_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_resolution` FOREIGN KEY (`resolution_type_lk`, `resolution_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_resolver` FOREIGN KEY (`resolved_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_complaints_voucher` FOREIGN KEY (`compensation_voucher_id`) REFERENCES `vouchers` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_complaints_closed_unpaid` CHECK (((`status_code` not in (_utf8mb4'rejected',_utf8mb4'withdrawn')) or ((`resolution_type_code` is null) and (`compensated_at` is null)))),
  CONSTRAINT `ck_complaints_compensated` CHECK (((`compensated_at` is null) or ((`status_code` = _utf8mb4'resolved') and (`resolution_type_code` is not null) and (`resolution_type_code` in (_utf8mb4'refund',_utf8mb4'compensation_voucher'))))),
  CONSTRAINT `ck_complaints_compensating` CHECK (((`status_code` <> _utf8mb4'compensating') or ((`resolution_type_code` is not null) and (`resolution_note` is not null) and (char_length(trim(`resolution_note`)) > 0)))),
  CONSTRAINT `ck_complaints_completed` CHECK (((`status_code` <> _utf8mb4'resolved') or ((`resolved_at` is not null) and (`resolution_type_code` is not null) and (`compensated_at` is not null) and (`resolution_note` is not null) and (char_length(trim(`resolution_note`)) > 0)))),
  CONSTRAINT `ck_complaints_photos` CHECK ((json_type(`photos`) = _utf8mb4'ARRAY')),
  CONSTRAINT `ck_complaints_refund` CHECK (((`refund_amount` is null) or (`refund_amount` > 0))),
  CONSTRAINT `ck_complaints_refund_proof` CHECK (((`compensated_at` is null) or (`resolution_type_code` <> _utf8mb4'refund') or ((`compensation_proof_url` is not null) and (char_length(trim(`compensation_proof_url`)) > 0)))),
  CONSTRAINT `ck_complaints_rejected` CHECK (((`status_code` <> _utf8mb4'rejected') or ((`resolution_note` is not null) and (char_length(trim(`resolution_note`)) > 0) and (`resolved_at` is not null) and (`compensated_at` is null)))),
  CONSTRAINT `ck_complaints_resolution_type` CHECK ((((`resolution_type_code` is null) and (`refund_amount` is null) and (`compensation_voucher_id` is null)) or ((`resolution_type_code` is not null) and (((`resolution_type_code` = _utf8mb4'refund') and (`refund_amount` is not null) and (`compensation_voucher_id` is null)) or ((`resolution_type_code` = _utf8mb4'compensation_voucher') and (`refund_amount` is null) and (`compensation_voucher_id` is not null)))))),
  CONSTRAINT `ck_complaints_resolved` CHECK (((`resolved_by` is null) = (`resolved_at` is null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Khieu nai cua khach ve don da giao';

-- TABLE crop_cycles
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `crop_cycles` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `greenhouse_id` bigint unsigned NOT NULL,
  `variety_id` bigint unsigned NOT NULL,
  `procedure_id` bigint unsigned NOT NULL,
  `area_m2` decimal(10,2) NOT NULL,
  `planned_plants` int NOT NULL,
  `start_date` date NOT NULL,
  `expected_harvest_date` date NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'crop_cycle_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `occupies_greenhouse` tinyint(1) NOT NULL DEFAULT '0' COMMENT 'trigger dat theo lookup meta.occupies_greenhouse',
  `occupy_guard` bigint unsigned GENERATED ALWAYS AS (if(`occupies_greenhouse`,`greenhouse_id`,NULL)) STORED,
  `approved_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua duyet',
  `approved_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua duyet',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_crop_cycles_occupy` (`occupy_guard`),
  KEY `fk_crop_cycles_shop` (`shop_id`),
  KEY `fk_crop_cycles_greenhouse` (`greenhouse_id`),
  KEY `fk_crop_cycles_variety` (`variety_id`),
  KEY `fk_crop_cycles_procedure` (`procedure_id`),
  KEY `fk_crop_cycles_status` (`status_lk`,`status_code`),
  KEY `fk_crop_cycles_approved_by` (`approved_by`),
  CONSTRAINT `fk_crop_cycles_approved_by` FOREIGN KEY (`approved_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_crop_cycles_greenhouse` FOREIGN KEY (`greenhouse_id`) REFERENCES `greenhouses` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_crop_cycles_procedure` FOREIGN KEY (`procedure_id`) REFERENCES `cultivation_procedures` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_crop_cycles_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_crop_cycles_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_crop_cycles_variety` FOREIGN KEY (`variety_id`) REFERENCES `plant_varieties` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_crop_cycles_approval` CHECK (((`approved_by` is null) = (`approved_at` is null))),
  CONSTRAINT `ck_crop_cycles_area` CHECK (((`area_m2` > 0) and (`planned_plants` > 0))),
  CONSTRAINT `ck_crop_cycles_dates` CHECK ((`expected_harvest_date` > `start_date`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Mua vu: mot lan trong tai nha kinh theo quy trinh';

-- TABLE cultivation_procedures
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `cultivation_procedures` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `plant_type_id` bigint unsigned NOT NULL,
  `name` varchar(200) NOT NULL,
  `version` int NOT NULL,
  `standards_note` varchar(1000) NOT NULL COMMENT 'vd VietGAP',
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'procedure_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_cultivation_procedures_ver` (`plant_type_id`,`name`,`version`),
  KEY `fk_cultivation_procedures_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_cultivation_procedures_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_cultivation_procedures_type` FOREIGN KEY (`plant_type_id`) REFERENCES `plant_types` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_cultivation_procedures_ver` CHECK ((`version` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Quy trinh canh tac theo loai cay va phien ban';

-- TABLE customer_vouchers
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `customer_vouchers` (
  `user_id` bigint unsigned NOT NULL,
  `voucher_id` bigint unsigned NOT NULL,
  `saved_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`user_id`,`voucher_id`),
  KEY `fk_customer_vouchers_voucher` (`voucher_id`),
  CONSTRAINT `fk_customer_vouchers_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_customer_vouchers_voucher` FOREIGN KEY (`voucher_id`) REFERENCES `vouchers` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Voucher khach da luu';

-- TABLE delivery_attempts
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `delivery_attempts` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shipment_id` bigint unsigned NOT NULL,
  `attempt_no` int NOT NULL,
  `started_at` datetime(3) NOT NULL,
  `ended_at` datetime(3) DEFAULT NULL COMMENT 'NULL = dang giao',
  `result_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'attempt_result') STORED NOT NULL,
  `result_code` varchar(50) DEFAULT NULL COMMENT 'NULL = dang giao',
  `failure_reason_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'delivery_failure_reason') STORED NOT NULL,
  `failure_reason_code` varchar(50) DEFAULT NULL COMMENT 'NULL = khong that bai',
  `cod_collected` decimal(15,2) DEFAULT NULL COMMENT 'NULL = khong thu COD',
  `proof_photos` json DEFAULT NULL COMMENT 'NULL = chua co anh minh chung; mang URL',
  `delivery_staff_id` bigint unsigned NOT NULL,
  `open_attempt_guard` bigint unsigned GENERATED ALWAYS AS (if((`ended_at` is null),`shipment_id`,NULL)) STORED,
  `note` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong ghi chu',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_delivery_attempts_no` (`shipment_id`,`attempt_no`),
  UNIQUE KEY `uq_delivery_attempts_open` (`open_attempt_guard`),
  KEY `fk_delivery_attempts_staff` (`delivery_staff_id`),
  KEY `fk_delivery_attempts_result` (`result_lk`,`result_code`),
  KEY `fk_delivery_attempts_failure` (`failure_reason_lk`,`failure_reason_code`),
  CONSTRAINT `fk_delivery_attempts_failure` FOREIGN KEY (`failure_reason_lk`, `failure_reason_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_delivery_attempts_result` FOREIGN KEY (`result_lk`, `result_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_delivery_attempts_shipment` FOREIGN KEY (`shipment_id`) REFERENCES `shipments` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_delivery_attempts_staff` FOREIGN KEY (`delivery_staff_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_delivery_attempts_cod` CHECK (((`cod_collected` is null) or (`cod_collected` >= 0))),
  CONSTRAINT `ck_delivery_attempts_cod_result` CHECK (((`cod_collected` is null) or (`result_code` <=> _utf8mb4'success'))),
  CONSTRAINT `ck_delivery_attempts_dates` CHECK (((`ended_at` is null) or (`ended_at` >= `started_at`))),
  CONSTRAINT `ck_delivery_attempts_ended` CHECK (((`result_code` is null) = (`ended_at` is null))),
  CONSTRAINT `ck_delivery_attempts_failure` CHECK (((`result_code` <=> _utf8mb4'failed') = (`failure_reason_code` is not null))),
  CONSTRAINT `ck_delivery_attempts_no` CHECK ((`attempt_no` > 0)),
  CONSTRAINT `ck_delivery_attempts_photos` CHECK (((`proof_photos` is null) or (json_type(`proof_photos`) = _utf8mb4'ARRAY'))),
  CONSTRAINT `ck_delivery_attempts_success_proof` CHECK (((not((`result_code` <=> _utf8mb4'success'))) or ((`proof_photos` is not null) and (json_length(`proof_photos`) > 0))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Cac lan giao hang, ly do that bai va anh minh chung';

-- TABLE delivery_slots
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `delivery_slots` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `start_time` time NOT NULL,
  `end_time` time NOT NULL,
  `max_orders` int DEFAULT NULL COMMENT 'NULL = dung app_settings.max_orders_per_slot',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_delivery_slots_range` (`shop_id`,`start_time`,`end_time`),
  CONSTRAINT `fk_delivery_slots_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_delivery_slots_max` CHECK (((`max_orders` is null) or (`max_orders` > 0))),
  CONSTRAINT `ck_delivery_slots_range` CHECK ((`end_time` > `start_time`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Khung gio giao hang va suc chua theo ngay';

-- TABLE delivery_zones
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `delivery_zones` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `parent_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = vung cap 1',
  `name` varchar(150) NOT NULL,
  `ship_fee` decimal(15,2) DEFAULT NULL COMMENT 'NULL = ke thua vung cha',
  `free_ship_threshold` decimal(15,2) DEFAULT NULL COMMENT 'NULL = ke thua vung cha',
  `uses_time_slots` tinyint(1) DEFAULT NULL COMMENT 'NULL = ke thua vung cha',
  `lead_time_days` int DEFAULT NULL COMMENT 'NULL = ke thua vung cha',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `parent_key` bigint unsigned GENERATED ALWAYS AS (coalesce(`parent_id`,0)) STORED NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_delivery_zones_name` (`shop_id`,`parent_key`,`name`),
  KEY `ix_delivery_zones_parent` (`parent_id`),
  CONSTRAINT `fk_delivery_zones_parent` FOREIGN KEY (`parent_id`) REFERENCES `delivery_zones` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_delivery_zones_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_delivery_zones_fee` CHECK (((`ship_fee` is null) or (`ship_fee` >= 0))),
  CONSTRAINT `ck_delivery_zones_free` CHECK (((`free_ship_threshold` is null) or (`free_ship_threshold` >= 0))),
  CONSTRAINT `ck_delivery_zones_lead` CHECK (((`lead_time_days` is null) or (`lead_time_days` >= 0))),
  CONSTRAINT `ck_delivery_zones_root` CHECK (((`parent_id` is not null) or ((`ship_fee` is not null) and (`uses_time_slots` is not null) and (`lead_time_days` is not null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Vung giao hang phan cap, mang phi giao va quy tac khung gio';

-- TABLE farm_records
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `farm_records` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `crop_cycle_id` bigint unsigned NOT NULL,
  `record_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'farm_record_type') STORED NOT NULL,
  `record_type_code` varchar(50) NOT NULL,
  `stage_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = khong gan giai doan',
  `parent_record_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = khong phai hanh dong xu ly su co',
  `recorded_by` bigint unsigned NOT NULL,
  `recorded_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `health_note` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong phai ban ghi tinh trang',
  `soil_moisture` decimal(5,2) DEFAULT NULL COMMENT 'NULL = khong do',
  `pest_note` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong co sau benh',
  `environment_note` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong ghi',
  `inputs_used` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong dung phan/thuoc',
  `incident_status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'incident_status') STORED NOT NULL,
  `incident_status_code` varchar(50) DEFAULT NULL COMMENT 'NULL = khong phai su co',
  `note` varchar(2000) NOT NULL,
  `photos` json DEFAULT NULL COMMENT 'NULL = khong co anh; mang URL',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_farm_records_type` (`record_type_lk`,`record_type_code`),
  KEY `fk_farm_records_stage` (`stage_id`),
  KEY `fk_farm_records_parent` (`parent_record_id`),
  KEY `fk_farm_records_user` (`recorded_by`),
  KEY `fk_farm_records_incident` (`incident_status_lk`,`incident_status_code`),
  KEY `ix_farm_records_cycle` (`crop_cycle_id`,`recorded_at`),
  CONSTRAINT `fk_farm_records_cycle` FOREIGN KEY (`crop_cycle_id`) REFERENCES `crop_cycles` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_farm_records_incident` FOREIGN KEY (`incident_status_lk`, `incident_status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_farm_records_parent` FOREIGN KEY (`parent_record_id`) REFERENCES `farm_records` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_farm_records_stage` FOREIGN KEY (`stage_id`) REFERENCES `procedure_stages` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_farm_records_type` FOREIGN KEY (`record_type_lk`, `record_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_farm_records_user` FOREIGN KEY (`recorded_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_farm_records_moisture` CHECK (((`soil_moisture` is null) or (`soil_moisture` between 0 and 100))),
  CONSTRAINT `ck_farm_records_photos` CHECK (((`photos` is null) or (json_type(`photos`) = _utf8mb4'ARRAY')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Ghi nhan hoat dong, su co tren mua vu';

-- TABLE greenhouses
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `greenhouses` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `code` varchar(40) NOT NULL,
  `name` varchar(150) NOT NULL,
  `area_m2` decimal(10,2) NOT NULL,
  `description` varchar(1000) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'greenhouse_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_greenhouses_code` (`shop_id`,`code`),
  KEY `fk_greenhouses_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_greenhouses_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_greenhouses_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_greenhouses_area` CHECK ((`area_m2` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Nha kinh trong cay';

-- TABLE handovers
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `handovers` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `harvest_id` bigint unsigned NOT NULL,
  `handed_kg` decimal(12,3) NOT NULL,
  `handed_by` bigint unsigned NOT NULL,
  `handed_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `received_kg` decimal(12,3) DEFAULT NULL COMMENT 'NULL = kho chua nhan',
  `received_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = kho chua nhan',
  `received_at` datetime(3) DEFAULT NULL COMMENT 'NULL = kho chua nhan',
  `condition_note` varchar(1000) DEFAULT NULL COMMENT 'NULL = chua ghi tinh trang',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_handovers_harvest` (`harvest_id`),
  KEY `fk_handovers_handed_by` (`handed_by`),
  KEY `fk_handovers_received_by` (`received_by`),
  CONSTRAINT `fk_handovers_handed_by` FOREIGN KEY (`handed_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_handovers_harvest` FOREIGN KEY (`harvest_id`) REFERENCES `harvests` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_handovers_received_by` FOREIGN KEY (`received_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_handovers_handed` CHECK ((`handed_kg` > 0)),
  CONSTRAINT `ck_handovers_received` CHECK (((`received_kg` is null) or (`received_kg` >= 0))),
  CONSTRAINT `ck_handovers_together` CHECK ((((`received_kg` is null) = (`received_at` is null)) and ((`received_by` is null) = (`received_at` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Ban giao san pham tu trai sang kho';

-- TABLE harvest_proposals
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `harvest_proposals` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `crop_cycle_id` bigint unsigned NOT NULL,
  `proposed_by` bigint unsigned NOT NULL,
  `proposed_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `note` varchar(1000) NOT NULL,
  `decision_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'harvest_decision') STORED NOT NULL,
  `decision_code` varchar(50) DEFAULT NULL COMMENT 'NULL = dang cho quyet dinh',
  `decided_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = dang cho',
  `decided_at` datetime(3) DEFAULT NULL COMMENT 'NULL = dang cho',
  `decision_reason` varchar(1000) DEFAULT NULL COMMENT 'NULL = khong ly do (bat buoc khi tu choi)',
  `pending_guard` bigint unsigned GENERATED ALWAYS AS (if((`decision_code` is null),`crop_cycle_id`,NULL)) STORED,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_harvest_proposals_pending` (`pending_guard`),
  KEY `fk_harvest_proposals_cycle` (`crop_cycle_id`),
  KEY `fk_harvest_proposals_proposer` (`proposed_by`),
  KEY `fk_harvest_proposals_decision` (`decision_lk`,`decision_code`),
  KEY `fk_harvest_proposals_decider` (`decided_by`),
  CONSTRAINT `fk_harvest_proposals_cycle` FOREIGN KEY (`crop_cycle_id`) REFERENCES `crop_cycles` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvest_proposals_decider` FOREIGN KEY (`decided_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvest_proposals_decision` FOREIGN KEY (`decision_lk`, `decision_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvest_proposals_proposer` FOREIGN KEY (`proposed_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_harvest_proposals_decided` CHECK ((((`decision_code` is null) = (`decided_at` is null)) and ((`decided_by` is null) = (`decided_at` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='De xuat thu hoach cho mua vu va quyet dinh duyet';

-- TABLE harvests
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `harvests` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `crop_cycle_id` bigint unsigned NOT NULL,
  `proposal_id` bigint unsigned NOT NULL,
  `lot_id` bigint unsigned NOT NULL COMMENT 'lo nguon harvested; ung dung tao cung transaction',
  `harvested_on` date NOT NULL,
  `quantity_kg` decimal(12,3) NOT NULL,
  `harvested_by` bigint unsigned NOT NULL,
  `photos` json DEFAULT NULL COMMENT 'NULL = khong co anh; mang URL',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_harvests_lot` (`lot_id`),
  KEY `fk_harvests_cycle` (`crop_cycle_id`),
  KEY `fk_harvests_proposal` (`proposal_id`),
  KEY `fk_harvests_user` (`harvested_by`),
  CONSTRAINT `fk_harvests_cycle` FOREIGN KEY (`crop_cycle_id`) REFERENCES `crop_cycles` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvests_lot` FOREIGN KEY (`lot_id`) REFERENCES `lots` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvests_proposal` FOREIGN KEY (`proposal_id`) REFERENCES `harvest_proposals` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_harvests_user` FOREIGN KEY (`harvested_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_harvests_photos` CHECK (((`photos` is null) or (json_type(`photos`) = _utf8mb4'ARRAY'))),
  CONSTRAINT `ck_harvests_qty` CHECK ((`quantity_kg` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dot thu hoach da duyet, nguon cua lo thu hoach';

-- TABLE lookup_values
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `lookup_values` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `type_code` varchar(50) NOT NULL,
  `code` varchar(50) NOT NULL,
  `label` varchar(255) NOT NULL,
  `sort_order` int NOT NULL DEFAULT '0',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `meta` json DEFAULT NULL COMMENT 'NULL = khong co thuoc tinh hanh vi',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_lookup_values_type_code` (`type_code`,`code`),
  CONSTRAINT `ck_lookup_values_meta` CHECK (((`meta` is null) or (json_type(`meta`) = _utf8mb4'OBJECT')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Danh muc gia tri dung chung (trang thai, loai, ly do) kem co hanh vi trong meta';

-- TABLE lots
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `lots` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `lot_code` varchar(60) NOT NULL,
  `source_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'lot_source') STORED NOT NULL,
  `source_code` varchar(50) NOT NULL,
  `purchase_line_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = lo thu hoach (khong qua phieu mua)',
  `product_id` bigint unsigned NOT NULL,
  `harvested_on` date NOT NULL,
  `expires_on` date NOT NULL,
  `accepted_kg` decimal(12,3) NOT NULL,
  `unit_cost_per_kg` decimal(15,2) DEFAULT NULL COMMENT 'NULL = Shop Owner chua nhap gia (lo thu hoach); nhap 1 lan',
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'lot_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `locked_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua khoa',
  `qr_code` varchar(100) NOT NULL,
  `is_public_trace` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_lots_code` (`lot_code`),
  UNIQUE KEY `uq_lots_qr` (`qr_code`),
  UNIQUE KEY `uq_lots_purchase_line` (`purchase_line_id`),
  KEY `fk_lots_shop` (`shop_id`),
  KEY `fk_lots_source` (`source_lk`,`source_code`),
  KEY `fk_lots_status` (`status_lk`,`status_code`),
  KEY `ix_lots_product_exp` (`product_id`,`expires_on`),
  CONSTRAINT `fk_lots_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_lots_purchase_line` FOREIGN KEY (`purchase_line_id`) REFERENCES `purchase_receipt_lines` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_lots_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_lots_source` FOREIGN KEY (`source_lk`, `source_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_lots_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_lots_accepted` CHECK ((`accepted_kg` >= 0)),
  CONSTRAINT `ck_lots_cost` CHECK (((`unit_cost_per_kg` is null) or (`unit_cost_per_kg` >= 0))),
  CONSTRAINT `ck_lots_dates` CHECK ((`expires_on` >= `harvested_on`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Lo hang: don vi theo doi ton kho, gia von va han dung';

-- TABLE loyalty_transactions
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `loyalty_transactions` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `order_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = giao dich khong gan don (dieu chinh)',
  `txn_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'loyalty_txn_type') STORED NOT NULL,
  `txn_type_code` varchar(50) NOT NULL,
  `points` int NOT NULL COMMENT 'co dau: cong +, tru -',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_loyalty_order` (`order_id`),
  KEY `fk_loyalty_type` (`txn_type_lk`,`txn_type_code`),
  KEY `ix_loyalty_user` (`user_id`),
  CONSTRAINT `fk_loyalty_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_loyalty_type` FOREIGN KEY (`txn_type_lk`, `txn_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_loyalty_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_loyalty_points` CHECK ((`points` <> 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='So cai diem tich luy, khong sua';

-- TABLE notifications
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `notifications` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `user_id` bigint unsigned NOT NULL,
  `type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'notification_type') STORED NOT NULL,
  `type_code` varchar(50) NOT NULL,
  `title` varchar(200) NOT NULL,
  `body` varchar(1000) NOT NULL,
  `payload` json DEFAULT NULL COMMENT 'NULL = khong co lien ket (tham chieu da hinh)',
  `read_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua doc',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_notifications_type` (`type_lk`,`type_code`),
  KEY `ix_notifications_user_read` (`user_id`,`read_at`),
  CONSTRAINT `fk_notifications_type` FOREIGN KEY (`type_lk`, `type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_notifications_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Thong bao gui toi nguoi dung';

-- TABLE order_items
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `order_items` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `variant_id` bigint unsigned DEFAULT NULL,
  `combo_id` bigint unsigned DEFAULT NULL,
  `quantity` int NOT NULL,
  `unit_price_snapshot` decimal(15,2) NOT NULL,
  `discount_snapshot` decimal(15,2) NOT NULL DEFAULT '0.00' COMMENT 'tong giam cua dong (VND)',
  `net_paid_snapshot` decimal(15,2) NOT NULL COMMENT 'Tien hang thuc tra sau phan bo voucher va diem; khong gom ship',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_order_items_variant` (`order_id`,`variant_id`),
  UNIQUE KEY `uq_order_items_combo` (`order_id`,`combo_id`),
  KEY `fk_order_items_combo` (`combo_id`),
  KEY `fk_order_items_variant` (`variant_id`),
  CONSTRAINT `fk_order_items_combo` FOREIGN KEY (`combo_id`) REFERENCES `combos` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_order_items_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_order_items_variant` FOREIGN KEY (`variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_order_items_amounts` CHECK (((`unit_price_snapshot` >= 0) and (`discount_snapshot` >= 0) and (`net_paid_snapshot` >= 0) and (`net_paid_snapshot` <= ((`quantity` * `unit_price_snapshot`) - `discount_snapshot`)))),
  CONSTRAINT `ck_order_items_qty` CHECK ((`quantity` > 0)),
  CONSTRAINT `ck_order_items_target` CHECK (((`variant_id` is null) <> (`combo_id` is null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong don hang voi gia va so luong luc dat, khong sua';

-- TABLE order_refunds
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `order_refunds` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `complaint_id` bigint unsigned DEFAULT NULL,
  `amount` decimal(15,2) NOT NULL,
  `reason` varchar(500) NOT NULL,
  `status_code` varchar(20) NOT NULL DEFAULT 'approved',
  `approved_by` bigint unsigned NOT NULL,
  `approved_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `completed_by` bigint unsigned DEFAULT NULL,
  `completed_at` datetime(3) DEFAULT NULL,
  `transfer_ref` varchar(100) DEFAULT NULL,
  `proof_url` varchar(500) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `order_id` (`order_id`),
  UNIQUE KEY `complaint_id` (`complaint_id`),
  KEY `fk_or_approver` (`approved_by`),
  KEY `fk_or_completer` (`completed_by`),
  CONSTRAINT `fk_or_approver` FOREIGN KEY (`approved_by`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_or_complaint` FOREIGN KEY (`complaint_id`) REFERENCES `complaints` (`id`),
  CONSTRAINT `fk_or_completer` FOREIGN KEY (`completed_by`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_or_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`),
  CONSTRAINT `ck_or_amount` CHECK ((`amount` > 0)),
  CONSTRAINT `ck_or_complete` CHECK ((((`status_code` = _utf8mb4'approved') and (`completed_by` is null) and (`completed_at` is null) and (`transfer_ref` is null) and (`proof_url` is null)) or ((`status_code` = _utf8mb4'completed') and (`completed_by` is not null) and (`completed_at` is not null) and (`transfer_ref` is not null) and (`proof_url` is not null) and (char_length(trim(`transfer_ref`)) > 0) and (char_length(trim(`proof_url`)) > 0)))),
  CONSTRAINT `ck_or_state` CHECK ((`status_code` in (_utf8mb4'approved',_utf8mb4'completed')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- TABLE order_status_history
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `order_status_history` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `from_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'order_status') STORED NOT NULL,
  `from_code` varchar(50) DEFAULT NULL COMMENT 'NULL = luc tao don',
  `to_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'order_status') STORED NOT NULL,
  `to_code` varchar(50) NOT NULL,
  `changed_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = he thong',
  `reason` varchar(500) DEFAULT NULL COMMENT 'NULL = khong co ly do',
  `changed_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_osh_from` (`from_lk`,`from_code`),
  KEY `fk_osh_to` (`to_lk`,`to_code`),
  KEY `fk_osh_user` (`changed_by`),
  KEY `ix_osh_order_changed` (`order_id`,`changed_at`),
  CONSTRAINT `fk_osh_from` FOREIGN KEY (`from_lk`, `from_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_osh_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_osh_to` FOREIGN KEY (`to_lk`, `to_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_osh_user` FOREIGN KEY (`changed_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Lich su doi trang thai don, khong sua';

-- TABLE orders
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `orders` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `order_no` varchar(40) NOT NULL,
  `user_id` bigint unsigned NOT NULL,
  `ship_to_name` varchar(150) NOT NULL,
  `ship_to_phone` varchar(20) NOT NULL,
  `ship_to_line` varchar(500) NOT NULL,
  `zone_id` bigint unsigned NOT NULL,
  `slot_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = vung khong dung khung gio',
  `delivery_date` date NOT NULL,
  `ship_fee_snapshot` decimal(15,2) NOT NULL,
  `voucher_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = khong dung voucher',
  `voucher_discount` decimal(15,2) NOT NULL DEFAULT '0.00',
  `points_used` int NOT NULL DEFAULT '0',
  `points_discount` decimal(15,2) NOT NULL DEFAULT '0.00',
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'order_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `status_reason` varchar(500) DEFAULT NULL COMMENT 'ly do cua lan chuyen trang thai gan nhat; NULL = khong co',
  `status_changed_by` bigint unsigned DEFAULT NULL COMMENT 'nguoi thuc hien lan chuyen gan nhat; NULL = he thong',
  `payment_method_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'payment_method') STORED NOT NULL,
  `payment_method_code` varchar(50) NOT NULL,
  `payment_status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'payment_status') STORED NOT NULL,
  `payment_status_code` varchar(50) NOT NULL,
  `payment_due_at` datetime(3) DEFAULT NULL COMMENT 'NULL = khong co han thanh toan (COD)',
  `idempotency_key` varchar(100) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_orders_no` (`order_no`),
  UNIQUE KEY `uq_orders_idem` (`idempotency_key`),
  KEY `fk_orders_shop` (`shop_id`),
  KEY `fk_orders_zone` (`zone_id`),
  KEY `fk_orders_slot` (`slot_id`),
  KEY `fk_orders_voucher` (`voucher_id`),
  KEY `fk_orders_changed_by` (`status_changed_by`),
  KEY `fk_orders_status` (`status_lk`,`status_code`),
  KEY `fk_orders_pay_method` (`payment_method_lk`,`payment_method_code`),
  KEY `fk_orders_pay_status` (`payment_status_lk`,`payment_status_code`),
  KEY `ix_orders_status_date_slot` (`status_code`,`delivery_date`,`slot_id`),
  KEY `ix_orders_user_created` (`user_id`,`created_at`),
  CONSTRAINT `fk_orders_changed_by` FOREIGN KEY (`status_changed_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_pay_method` FOREIGN KEY (`payment_method_lk`, `payment_method_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_pay_status` FOREIGN KEY (`payment_status_lk`, `payment_status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_slot` FOREIGN KEY (`slot_id`) REFERENCES `delivery_slots` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_voucher` FOREIGN KEY (`voucher_id`) REFERENCES `vouchers` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_orders_zone` FOREIGN KEY (`zone_id`) REFERENCES `delivery_zones` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_orders_amounts` CHECK (((`ship_fee_snapshot` >= 0) and (`voucher_discount` >= 0) and (`points_discount` >= 0) and (`points_used` >= 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Don hang va snapshot giao hang, phi, giam gia';

-- TABLE payment_transactions
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `payment_transactions` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `gateway_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'payment_gateway') STORED NOT NULL,
  `gateway_code` varchar(30) NOT NULL,
  `gateway_txn_ref` varchar(100) NOT NULL,
  `amount` decimal(15,2) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'txn_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `signature_valid` tinyint(1) DEFAULT NULL COMMENT 'NULL = chua nhan IPN',
  `exception_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'txn_exception') STORED NOT NULL,
  `exception_code` varchar(50) DEFAULT NULL COMMENT 'NULL = binh thuong',
  `handled_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua xu ly ngoai le',
  `handled_note` varchar(500) DEFAULT NULL COMMENT 'NULL = chua xu ly ngoai le',
  `handled_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua xu ly ngoai le',
  `payload` json DEFAULT NULL COMMENT 'NULL = chua nhan IPN',
  `expires_at` datetime(3) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_payment_transactions_ref` (`gateway_code`,`gateway_txn_ref`),
  KEY `fk_payment_transactions_order` (`order_id`),
  KEY `fk_payment_transactions_gateway` (`gateway_lk`,`gateway_code`),
  KEY `fk_payment_transactions_status` (`status_lk`,`status_code`),
  KEY `fk_payment_transactions_exception` (`exception_lk`,`exception_code`),
  KEY `fk_payment_transactions_handler` (`handled_by`),
  CONSTRAINT `fk_payment_transactions_exception` FOREIGN KEY (`exception_lk`, `exception_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_payment_transactions_gateway` FOREIGN KEY (`gateway_lk`, `gateway_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_payment_transactions_handler` FOREIGN KEY (`handled_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_payment_transactions_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_payment_transactions_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_payment_transactions_amount` CHECK ((`amount` >= 0)),
  CONSTRAINT `ck_payment_transactions_handled` CHECK (((`handled_at` is null) or (`handled_note` is not null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Giao dich thanh toan qua cong thanh toan va ngoai le doi soat';

-- TABLE plant_types
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `plant_types` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `name` varchar(150) NOT NULL,
  `shelf_life_days` int NOT NULL COMMENT 'han dung MAC DINH khi nhap lo',
  `description` varchar(500) DEFAULT NULL COMMENT 'NULL = chua mo ta',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_plant_types_name` (`name`),
  CONSTRAINT `ck_plant_types_shelf` CHECK ((`shelf_life_days` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Loai cay trong va han su dung mac dinh';

-- TABLE plant_varieties
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `plant_varieties` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `plant_type_id` bigint unsigned NOT NULL,
  `name` varchar(150) NOT NULL,
  `traits` varchar(1000) NOT NULL,
  `expected_growth_days` int NOT NULL,
  `suitable_conditions` varchar(1000) NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_plant_varieties_name` (`plant_type_id`,`name`),
  CONSTRAINT `fk_plant_varieties_type` FOREIGN KEY (`plant_type_id`) REFERENCES `plant_types` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_plant_varieties_days` CHECK ((`expected_growth_days` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Giong cay thuoc mot loai cay';

-- TABLE procedure_stages
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `procedure_stages` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `procedure_id` bigint unsigned NOT NULL,
  `seq` int NOT NULL,
  `name` varchar(150) NOT NULL,
  `expected_days` int NOT NULL,
  `watering_guide` varchar(1000) NOT NULL,
  `fertilizing_guide` varchar(1000) NOT NULL,
  `pest_guide` varchar(1000) NOT NULL,
  `environment_guide` varchar(1000) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_procedure_stages_seq` (`procedure_id`,`seq`),
  CONSTRAINT `fk_procedure_stages_procedure` FOREIGN KEY (`procedure_id`) REFERENCES `cultivation_procedures` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `ck_procedure_stages_days` CHECK (((`expected_days` > 0) and (`seq` > 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Giai doan cua quy trinh canh tac';

-- TABLE product_images
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `product_images` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `product_id` bigint unsigned NOT NULL,
  `url` varchar(500) NOT NULL,
  `is_primary` tinyint(1) NOT NULL DEFAULT '0',
  `sort_order` int NOT NULL DEFAULT '0',
  `primary_guard` bigint unsigned GENERATED ALWAYS AS (if(`is_primary`,`product_id`,NULL)) VIRTUAL COMMENT 'VIRTUAL: product_id co FK CASCADE, STORED khong cho phep',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_product_images_primary` (`primary_guard`),
  KEY `fk_product_images_product` (`product_id`),
  CONSTRAINT `fk_product_images_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Anh san pham, co mot anh chinh';

-- TABLE product_seasons
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `product_seasons` (
  `product_id` bigint unsigned NOT NULL,
  `season_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'season') STORED NOT NULL,
  `season_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`product_id`,`season_code`),
  KEY `fk_product_seasons_season` (`season_lk`,`season_code`),
  CONSTRAINT `fk_product_seasons_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_product_seasons_season` FOREIGN KEY (`season_lk`, `season_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Mua vu cua san pham';

-- TABLE product_variants
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `product_variants` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `product_id` bigint unsigned NOT NULL,
  `sku` varchar(60) NOT NULL,
  `quantity` decimal(12,3) NOT NULL,
  `weight_unit_id` bigint unsigned NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'variant_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_product_variants_sku` (`sku`),
  UNIQUE KEY `uq_product_variants_spec` (`product_id`,`quantity`,`weight_unit_id`),
  KEY `fk_product_variants_unit` (`weight_unit_id`),
  KEY `fk_product_variants_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_product_variants_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_product_variants_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_product_variants_unit` FOREIGN KEY (`weight_unit_id`) REFERENCES `weight_units` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_product_variants_qty` CHECK ((`quantity` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Bien the ban theo quy cach khoi luong cua san pham';

-- TABLE products
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `products` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `category_id` bigint unsigned NOT NULL,
  `plant_type_id` bigint unsigned NOT NULL,
  `name` varchar(200) NOT NULL,
  `description` text NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'product_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_products_name` (`category_id`,`name`),
  KEY `fk_products_shop` (`shop_id`),
  KEY `fk_products_plant_type` (`plant_type_id`),
  KEY `fk_products_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_products_category` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_products_plant_type` FOREIGN KEY (`plant_type_id`) REFERENCES `plant_types` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_products_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_products_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='San pham ban';

-- TABLE purchase_receipt_lines
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `purchase_receipt_lines` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `receipt_id` bigint unsigned NOT NULL,
  `product_id` bigint unsigned NOT NULL,
  `quantity_kg` decimal(12,3) NOT NULL,
  `unit_price_per_kg` decimal(15,2) NOT NULL,
  `harvested_on` date NOT NULL,
  `expires_on` date NOT NULL,
  `supplier_lot_code` varchar(60) DEFAULT NULL COMMENT 'NULL = NCC khong cap ma lo',
  `passed_kg` decimal(12,3) DEFAULT NULL COMMENT 'NULL = chua kiem',
  `failed_kg` decimal(12,3) DEFAULT NULL COMMENT 'NULL = chua kiem',
  `fail_reason` varchar(500) DEFAULT NULL COMMENT 'NULL = khong co hang loi',
  `checked_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua kiem',
  `checked_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua kiem',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_prl_receipt` (`receipt_id`),
  KEY `fk_prl_product` (`product_id`),
  KEY `fk_prl_checked_by` (`checked_by`),
  CONSTRAINT `fk_prl_checked_by` FOREIGN KEY (`checked_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_prl_product` FOREIGN KEY (`product_id`) REFERENCES `products` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_prl_receipt` FOREIGN KEY (`receipt_id`) REFERENCES `purchase_receipts` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_prl_dates` CHECK ((`expires_on` >= `harvested_on`)),
  CONSTRAINT `ck_prl_fail_reason` CHECK (((`failed_kg` is null) or (`failed_kg` = 0) or (`fail_reason` is not null))),
  CONSTRAINT `ck_prl_price` CHECK ((`unit_price_per_kg` >= 0)),
  CONSTRAINT `ck_prl_qc_nonneg` CHECK ((((`passed_kg` is null) or (`passed_kg` >= 0)) and ((`failed_kg` is null) or (`failed_kg` >= 0)))),
  CONSTRAINT `ck_prl_qc_sum` CHECK (((`passed_kg` is null) or ((`passed_kg` + `failed_kg`) <= `quantity_kg`))),
  CONSTRAINT `ck_prl_qc_together` CHECK ((((`passed_kg` is null) = (`failed_kg` is null)) and ((`passed_kg` is null) = (`checked_at` is null)) and ((`checked_by` is null) = (`checked_at` is null)))),
  CONSTRAINT `ck_prl_quantity` CHECK ((`quantity_kg` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong phieu nhap: so luong, gia, ket qua kiem dinh';

-- TABLE purchase_receipts
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `purchase_receipts` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `supplier_id` bigint unsigned NOT NULL,
  `receipt_no` varchar(40) NOT NULL,
  `receipt_date` date NOT NULL,
  `created_by` bigint unsigned NOT NULL,
  `note` varchar(500) DEFAULT NULL COMMENT 'NULL = khong ghi chu',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `document_url` varchar(500) DEFAULT NULL,
  `supplier_delivered_on` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_purchase_receipts_no` (`receipt_no`),
  KEY `fk_purchase_receipts_shop` (`shop_id`),
  KEY `fk_purchase_receipts_supplier` (`supplier_id`),
  KEY `fk_purchase_receipts_user` (`created_by`),
  CONSTRAINT `fk_purchase_receipts_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_purchase_receipts_supplier` FOREIGN KEY (`supplier_id`) REFERENCES `suppliers` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_purchase_receipts_user` FOREIGN KEY (`created_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_purchase_receipts_document_https` CHECK (((`document_url` is null) or (left(cast(`document_url` as char charset binary),8) = _binary'https://')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Phieu nhap hang tu nha cung cap';

-- TABLE reviews
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `reviews` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_item_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = dong tra loi (phan hoi)',
  `parent_review_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = danh gia goc',
  `author_id` bigint unsigned NOT NULL,
  `rating` tinyint DEFAULT NULL COMMENT 'NULL = dong tra loi',
  `content` varchar(2000) NOT NULL,
  `photos` json DEFAULT NULL COMMENT 'NULL = khong co anh; mang URL',
  `is_hidden` tinyint(1) NOT NULL DEFAULT '0',
  `deleted_at` datetime(3) DEFAULT NULL COMMENT 'Khach xoa mem danh gia',
  `moderated_by` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua kiem duyet',
  `moderation_reason` varchar(500) DEFAULT NULL COMMENT 'NULL = khong an (bat buoc khi an)',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_reviews_item` (`order_item_id`),
  UNIQUE KEY `uq_reviews_reply` (`parent_review_id`),
  KEY `fk_reviews_author` (`author_id`),
  KEY `fk_reviews_moderator` (`moderated_by`),
  CONSTRAINT `fk_reviews_author` FOREIGN KEY (`author_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_reviews_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_items` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_reviews_moderator` FOREIGN KEY (`moderated_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_reviews_parent` FOREIGN KEY (`parent_review_id`) REFERENCES `reviews` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_reviews_hidden` CHECK (((`is_hidden` = 0) or ((`moderation_reason` is not null) and (`moderated_by` is not null)))),
  CONSTRAINT `ck_reviews_photos` CHECK (((`photos` is null) or (json_type(`photos`) = _utf8mb4'ARRAY'))),
  CONSTRAINT `ck_reviews_shape` CHECK ((((`parent_review_id` is null) and (`order_item_id` is not null) and (`rating` is not null) and (`rating` between 1 and 5)) or ((`parent_review_id` is not null) and (`order_item_id` is null) and (`rating` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Danh gia san pham cua khach';

-- TABLE roles
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `roles` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `code` varchar(50) NOT NULL,
  `name` varchar(100) NOT NULL,
  `description` varchar(255) DEFAULT NULL COMMENT 'NULL = chua co mo ta',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_roles_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Vai tro he thong gan cho tai khoan';

-- TABLE shipment_returns
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `shipment_returns` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shipment_id` bigint unsigned NOT NULL,
  `received_by` bigint unsigned NOT NULL,
  `received_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `note` varchar(500) NOT NULL,
  `line_details` json NOT NULL,
  `stock_document_id` bigint unsigned DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `shipment_id` (`shipment_id`),
  UNIQUE KEY `stock_document_id` (`stock_document_id`),
  KEY `fk_sr_actor` (`received_by`),
  CONSTRAINT `fk_sr_actor` FOREIGN KEY (`received_by`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_sr_document` FOREIGN KEY (`stock_document_id`) REFERENCES `stock_documents` (`id`),
  CONSTRAINT `fk_sr_shipment` FOREIGN KEY (`shipment_id`) REFERENCES `shipments` (`id`),
  CONSTRAINT `ck_sr_lines` CHECK (((json_type(`line_details`) = _utf8mb4'ARRAY') and (json_length(`line_details`) > 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- TABLE shipments
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `shipments` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `order_id` bigint unsigned NOT NULL,
  `tracking_no` varchar(60) NOT NULL,
  `delivery_staff_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = chua phan cong',
  `assigned_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua phan cong',
  `handed_over_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua ban giao cho shipper',
  `rescheduled_at` datetime(3) DEFAULT NULL COMMENT 'Lich giao lai neu co',
  `returned_at` datetime(3) DEFAULT NULL COMMENT 'Kho xac nhan nhan hang hoan',
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'shipment_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_shipments_order` (`order_id`),
  UNIQUE KEY `uq_shipments_tracking` (`tracking_no`),
  KEY `ix_shipments_staff_status` (`delivery_staff_id`,`status_code`),
  KEY `fk_shipments_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_shipments_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_shipments_staff` FOREIGN KEY (`delivery_staff_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_shipments_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_shipments_assigned` CHECK (((`delivery_staff_id` is null) = (`assigned_at` is null))),
  CONSTRAINT `ck_shipments_handover` CHECK (((`handed_over_at` is null) or ((`assigned_at` is not null) and (`handed_over_at` >= `assigned_at`)))),
  CONSTRAINT `ck_shipments_reschedule` CHECK (((`status_code` <> _utf8mb4'rescheduled') or (`rescheduled_at` is not null))),
  CONSTRAINT `ck_shipments_return` CHECK (((`status_code` <> _utf8mb4'returned') or ((`returned_at` is not null) and (`handed_over_at` is not null) and (`returned_at` >= `handed_over_at`))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Van don giao cho don hang';

-- TABLE shops
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `shops` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `name` varchar(150) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `address` varchar(500) NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_shops_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Cua hang: don vi so huu du lieu va cau hinh';

-- TABLE stock_document_lines
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `stock_document_lines` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `document_id` bigint unsigned NOT NULL,
  `lot_id` bigint unsigned NOT NULL,
  `variant_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = dong theo kg cua lo chua dong goi (hao hut)',
  `quantity_delta` int NOT NULL DEFAULT '0',
  `kg_delta` decimal(12,3) NOT NULL DEFAULT '0.000',
  `unit_cost_snapshot` decimal(15,2) NOT NULL,
  `unit_price_snapshot` decimal(15,2) DEFAULT NULL COMMENT 'NULL = khong phai dong xuat ban',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  KEY `fk_sdl_document` (`document_id`),
  KEY `fk_sdl_variant` (`variant_id`),
  KEY `ix_sdl_lot_variant` (`lot_id`,`variant_id`),
  CONSTRAINT `fk_sdl_document` FOREIGN KEY (`document_id`) REFERENCES `stock_documents` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_sdl_lot` FOREIGN KEY (`lot_id`) REFERENCES `lots` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_sdl_variant` FOREIGN KEY (`variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_sdl_nonzero` CHECK (((`quantity_delta` <> 0) or (`kg_delta` <> 0))),
  CONSTRAINT `ck_sdl_snapshots` CHECK (((`unit_cost_snapshot` >= 0) and ((`unit_price_snapshot` is null) or (`unit_price_snapshot` >= 0))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Dong phieu kho: bien dong so luong va kg theo lo; so cai ton kho, khong sua';

-- TABLE stock_documents
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `stock_documents` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `doc_no` varchar(40) NOT NULL,
  `doc_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'stock_doc_type') STORED NOT NULL,
  `doc_type_code` varchar(50) NOT NULL,
  `order_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = phieu khong gan don',
  `reason` varchar(500) DEFAULT NULL COMMENT 'NULL = loai phieu khong can ly do',
  `created_by` bigint unsigned NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_stock_documents_no` (`doc_no`),
  KEY `fk_stock_documents_shop` (`shop_id`),
  KEY `fk_stock_documents_type` (`doc_type_lk`,`doc_type_code`),
  KEY `fk_stock_documents_order` (`order_id`),
  KEY `fk_stock_documents_user` (`created_by`),
  KEY `ix_stock_documents_type_created` (`doc_type_code`,`created_at`),
  CONSTRAINT `fk_stock_documents_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_stock_documents_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_stock_documents_type` FOREIGN KEY (`doc_type_lk`, `doc_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_stock_documents_user` FOREIGN KEY (`created_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Phieu kho: nhap, giu cho, xuat, dong goi, dieu chinh; khong sua';

-- TABLE suppliers
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `suppliers` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `name` varchar(200) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `address` varchar(500) NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  `contract_url` varchar(500) DEFAULT NULL,
  `contract_signed_on` date DEFAULT NULL,
  `contract_valid_to` date DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_suppliers_phone` (`shop_id`,`phone`),
  CONSTRAINT `fk_suppliers_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_suppliers_contract_dates` CHECK (((`contract_signed_on` is null) or (`contract_valid_to` is null) or (`contract_valid_to` >= `contract_signed_on`))),
  CONSTRAINT `ck_suppliers_contract_https` CHECK (((`contract_url` is null) or (left(cast(`contract_url` as char charset binary),8) = _binary'https://')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Nha cung cap nguyen lieu';

-- TABLE user_roles
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `user_roles` (
  `user_id` bigint unsigned NOT NULL,
  `role_id` bigint unsigned NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`user_id`,`role_id`),
  KEY `fk_user_roles_role` (`role_id`),
  CONSTRAINT `fk_user_roles_role` FOREIGN KEY (`role_id`) REFERENCES `roles` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_user_roles_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Gan vai tro cho tai khoan (nhieu-nhieu)';

-- TABLE users
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `users` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = khach hang, khong thuoc shop',
  `full_name` varchar(150) NOT NULL,
  `email` varchar(255) NOT NULL,
  `phone` varchar(20) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `avatar_url` varchar(500) DEFAULT NULL COMMENT 'NULL = chua co anh',
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'user_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `email_verified_at` datetime(3) DEFAULT NULL COMMENT 'NULL = chua kich hoat',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_users_email` (`email`),
  UNIQUE KEY `uq_users_phone` (`phone`),
  KEY `fk_users_shop` (`shop_id`),
  KEY `fk_users_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_users_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_users_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Tai khoan nguoi dung (khach, nhan vien, chu shop)';

-- TABLE variant_prices
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `variant_prices` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `variant_id` bigint unsigned NOT NULL,
  `price` decimal(15,2) NOT NULL,
  `effective_from` datetime(3) NOT NULL,
  `changed_by` bigint unsigned NOT NULL,
  `reason` varchar(500) DEFAULT NULL COMMENT 'NULL = khong ghi ly do',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_variant_prices_from` (`variant_id`,`effective_from`),
  KEY `fk_variant_prices_user` (`changed_by`),
  CONSTRAINT `fk_variant_prices_user` FOREIGN KEY (`changed_by`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_variant_prices_variant` FOREIGN KEY (`variant_id`) REFERENCES `product_variants` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_variant_prices_price` CHECK ((`price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Lich su gia ban theo bien the, khong sua';

-- TABLE vouchers
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `vouchers` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `shop_id` bigint unsigned NOT NULL,
  `code` varchar(50) NOT NULL,
  `name` varchar(200) NOT NULL,
  `discount_type_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'discount_type') STORED NOT NULL,
  `discount_type_code` varchar(50) NOT NULL,
  `discount_value` decimal(15,2) NOT NULL,
  `max_discount` decimal(15,2) DEFAULT NULL COMMENT 'NULL = khong tran giam',
  `min_order_value` decimal(15,2) NOT NULL DEFAULT '0.00',
  `total_quantity` int NOT NULL,
  `recipient_user_id` bigint unsigned DEFAULT NULL COMMENT 'NULL = voucher cong khai; khac NULL = voucher rieng',
  `starts_at` datetime(3) NOT NULL,
  `ends_at` datetime(3) NOT NULL,
  `status_lk` varchar(50) GENERATED ALWAYS AS (_utf8mb4'voucher_status') STORED NOT NULL,
  `status_code` varchar(50) NOT NULL,
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_vouchers_code` (`shop_id`,`code`),
  KEY `fk_vouchers_recipient` (`recipient_user_id`),
  KEY `fk_vouchers_type` (`discount_type_lk`,`discount_type_code`),
  KEY `fk_vouchers_status` (`status_lk`,`status_code`),
  CONSTRAINT `fk_vouchers_recipient` FOREIGN KEY (`recipient_user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_vouchers_shop` FOREIGN KEY (`shop_id`) REFERENCES `shops` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_vouchers_status` FOREIGN KEY (`status_lk`, `status_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_vouchers_type` FOREIGN KEY (`discount_type_lk`, `discount_type_code`) REFERENCES `lookup_values` (`type_code`, `code`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `ck_vouchers_max` CHECK (((`max_discount` is null) or (`max_discount` > 0))),
  CONSTRAINT `ck_vouchers_min` CHECK ((`min_order_value` >= 0)),
  CONSTRAINT `ck_vouchers_period` CHECK ((`ends_at` > `starts_at`)),
  CONSTRAINT `ck_vouchers_qty` CHECK ((`total_quantity` >= 0)),
  CONSTRAINT `ck_vouchers_recipient_qty` CHECK (((`recipient_user_id` is null) or (`total_quantity` = 1))),
  CONSTRAINT `ck_vouchers_value` CHECK ((`discount_value` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Ma giam gia va dieu kien ap dung';

-- TABLE weight_units
SET SESSION sql_mode = @export_sql_mode;
CREATE TABLE `weight_units` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `code` varchar(20) NOT NULL,
  `name` varchar(50) NOT NULL,
  `factor_to_kg` decimal(12,6) NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `created_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  `updated_at` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_weight_units_code` (`code`),
  UNIQUE KEY `uq_weight_units_name` (`name`),
  CONSTRAINT `ck_weight_units_factor` CHECK ((`factor_to_kg` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Don vi khoi luong va he so quy doi ra kg';

-- FUNCTION fn_lot_on_hand
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_lot_on_hand`(p_lot_id BIGINT UNSIGNED, p_variant_id BIGINT UNSIGNED) RETURNS bigint
    READS SQL DATA
BEGIN
  DECLARE v BIGINT DEFAULT 0;
  SELECT COALESCE(SUM(l.quantity_delta), 0) INTO v
    FROM stock_document_lines l
    JOIN stock_documents d ON d.id = l.document_id
    JOIN lookup_values lv ON lv.type_code = d.doc_type_lk AND lv.code = d.doc_type_code
   WHERE l.lot_id = p_lot_id AND l.variant_id = p_variant_id
     AND JSON_UNQUOTE(JSON_EXTRACT(lv.meta, '$.affects_on_hand')) = 'true';
  RETURN v;
END$$
DELIMITER ;

-- FUNCTION fn_lot_raw_kg
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_lot_raw_kg`(p_lot_id BIGINT UNSIGNED) RETURNS decimal(12,3)
    READS SQL DATA
BEGIN
  DECLARE v_acc DECIMAL(12,3) DEFAULT 0;
  DECLARE v_packed DECIMAL(12,3) DEFAULT 0;
  DECLARE v_loss DECIMAL(12,3) DEFAULT 0;
  SELECT accepted_kg INTO v_acc FROM lots WHERE id = p_lot_id;
  SELECT COALESCE(SUM(l.kg_delta), 0) INTO v_packed
    FROM stock_document_lines l
    JOIN stock_documents d ON d.id = l.document_id
    JOIN lookup_values lv ON lv.type_code = d.doc_type_lk AND lv.code = d.doc_type_code
   WHERE l.lot_id = p_lot_id AND JSON_UNQUOTE(JSON_EXTRACT(lv.meta, '$.packs_kg')) = 'true';
  SELECT COALESCE(SUM(l.kg_delta), 0) INTO v_loss
    FROM stock_document_lines l
    JOIN stock_documents d ON d.id = l.document_id
    JOIN lookup_values lv ON lv.type_code = d.doc_type_lk AND lv.code = d.doc_type_code
   WHERE l.lot_id = p_lot_id AND l.variant_id IS NULL
     AND COALESCE(JSON_UNQUOTE(JSON_EXTRACT(lv.meta, '$.packs_kg')), 'false') <> 'true';
  RETURN v_acc - v_packed + v_loss;
END$$
DELIMITER ;

-- FUNCTION fn_lot_reserved
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_lot_reserved`(p_lot_id BIGINT UNSIGNED, p_variant_id BIGINT UNSIGNED) RETURNS bigint
    READS SQL DATA
BEGIN
  DECLARE v BIGINT DEFAULT 0;
  SELECT COALESCE(SUM(l.quantity_delta), 0) INTO v
    FROM stock_document_lines l
    JOIN stock_documents d ON d.id = l.document_id
    JOIN lookup_values lv ON lv.type_code = d.doc_type_lk AND lv.code = d.doc_type_code
   WHERE l.lot_id = p_lot_id AND l.variant_id = p_variant_id
     AND JSON_UNQUOTE(JSON_EXTRACT(lv.meta, '$.affects_reserved')) = 'true';
  RETURN v;
END$$
DELIMITER ;

-- FUNCTION fn_meta_flag
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_meta_flag`(p_type VARCHAR(50), p_code VARCHAR(50), p_key VARCHAR(50)) RETURNS tinyint
    READS SQL DATA
BEGIN
  DECLARE v_flag TINYINT DEFAULT 0;
  SELECT COALESCE(JSON_UNQUOTE(JSON_EXTRACT(meta, CONCAT('$.', p_key))) = 'true', 0) INTO v_flag
    FROM lookup_values WHERE type_code = p_type AND code = p_code;
  RETURN COALESCE(v_flag, 0);
END$$
DELIMITER ;

-- FUNCTION fn_setting_decimal
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_setting_decimal`(p_shop_id BIGINT UNSIGNED, p_key VARCHAR(100)) RETURNS decimal(20,4)
    READS SQL DATA
BEGIN
  RETURN CAST(fn_setting_text(p_shop_id, p_key) AS DECIMAL(20,4));
END$$
DELIMITER ;

-- FUNCTION fn_setting_int
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_setting_int`(p_shop_id BIGINT UNSIGNED, p_key VARCHAR(100)) RETURNS bigint
    READS SQL DATA
BEGIN
  RETURN CAST(fn_setting_text(p_shop_id, p_key) AS SIGNED);
END$$
DELIMITER ;

-- FUNCTION fn_setting_text
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE FUNCTION `fn_setting_text`(p_shop_id BIGINT UNSIGNED, p_key VARCHAR(100)) RETURNS varchar(1000) CHARSET utf8mb4
    READS SQL DATA
BEGIN
  DECLARE v_val VARCHAR(1000) DEFAULT NULL;
  SELECT value_text INTO v_val FROM app_settings WHERE shop_id = p_shop_id AND setting_key = p_key;
  IF v_val IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'SETTING_MISSING: thieu khoa app_settings';
  END IF;
  RETURN v_val;
END$$
DELIMITER ;

-- PROCEDURE sp_assert_immutable
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE PROCEDURE `sp_assert_immutable`(IN p_table VARCHAR(64))
BEGIN
  DECLARE v_msg VARCHAR(128) DEFAULT NULL;
  SET v_msg = CONCAT('IMMUTABLE_ROW: ', p_table, ' chi them, khong sua/xoa');
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = v_msg;
END$$
DELIMITER ;

-- VIEW v_active_campaigns
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_active_campaigns` AS select `campaigns`.`id` AS `campaign_id`,`campaigns`.`shop_id` AS `shop_id`,`campaigns`.`name` AS `name`,`campaigns`.`banner_url` AS `banner_url`,`campaigns`.`starts_at` AS `starts_at`,`campaigns`.`ends_at` AS `ends_at` from `campaigns` where ((`fn_meta_flag`(`campaigns`.`status_lk`,`campaigns`.`status_code`,'is_live') = 1) and (now(3) between `campaigns`.`starts_at` and `campaigns`.`ends_at`));

-- VIEW v_complaint_stats
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_complaint_stats` AS select `complaints`.`reason_code` AS `reason_code`,`complaints`.`status_code` AS `status_code`,count(0) AS `complaint_count`,coalesce(sum((case when ((`complaints`.`compensated_at` is not null) and (`complaints`.`resolution_type_code` = 'refund')) then `complaints`.`refund_amount` else 0 end)),0) AS `total_refund` from `complaints` group by `complaints`.`reason_code`,`complaints`.`status_code`;

-- VIEW v_crop_progress
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_crop_progress` AS select `cc`.`id` AS `crop_cycle_id`,`cc`.`greenhouse_id` AS `greenhouse_id`,`cc`.`status_code` AS `status_code`,`cc`.`start_date` AS `start_date`,`cc`.`expected_harvest_date` AS `expected_harvest_date`,(to_days(curdate()) - to_days(`cc`.`start_date`)) AS `elapsed_days`,(to_days(`cc`.`expected_harvest_date`) - to_days(`cc`.`start_date`)) AS `planned_days`,least(100,greatest(0,round(((100 * (to_days(curdate()) - to_days(`cc`.`start_date`))) / (to_days(`cc`.`expected_harvest_date`) - to_days(`cc`.`start_date`))),1))) AS `progress_pct`,(select `s`.`name` from (select `procedure_stages`.`procedure_id` AS `procedure_id`,`procedure_stages`.`seq` AS `seq`,`procedure_stages`.`name` AS `name`,sum(`procedure_stages`.`expected_days`) OVER (PARTITION BY `procedure_stages`.`procedure_id` ORDER BY `procedure_stages`.`seq` )  AS `cum_days` from `procedure_stages`) `s` where ((`s`.`procedure_id` = `cc`.`procedure_id`) and (`s`.`cum_days` > (to_days(curdate()) - to_days(`cc`.`start_date`)))) order by `s`.`seq` limit 1) AS `current_stage` from `crop_cycles` `cc`;

-- VIEW v_current_prices
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_current_prices` AS select `vp`.`variant_id` AS `variant_id`,`vp`.`price` AS `price`,`vp`.`effective_from` AS `effective_from` from (`variant_prices` `vp` join (select `variant_prices`.`variant_id` AS `variant_id`,max(`variant_prices`.`effective_from`) AS `effective_from` from `variant_prices` where (`variant_prices`.`effective_from` <= now(3)) group by `variant_prices`.`variant_id`) `cur` on(((`cur`.`variant_id` = `vp`.`variant_id`) and (`cur`.`effective_from` = `vp`.`effective_from`))));

-- VIEW v_handover_diffs
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_handover_diffs` AS select `handovers`.`id` AS `handover_id`,`handovers`.`harvest_id` AS `harvest_id`,`handovers`.`handed_kg` AS `handed_kg`,`handovers`.`received_kg` AS `received_kg`,(`handovers`.`received_kg` - `handovers`.`handed_kg`) AS `diff_kg` from `handovers`;

-- VIEW v_loyalty_balances
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_loyalty_balances` AS select `loyalty_transactions`.`user_id` AS `user_id`,sum(`loyalty_transactions`.`points`) AS `balance` from `loyalty_transactions` group by `loyalty_transactions`.`user_id`;

-- VIEW v_order_totals
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_order_totals` AS select `o`.`id` AS `order_id`,coalesce(sum(((`oi`.`quantity` * `oi`.`unit_price_snapshot`) - `oi`.`discount_snapshot`)),0) AS `subtotal`,`o`.`ship_fee_snapshot` AS `ship_fee_snapshot`,`o`.`voucher_discount` AS `voucher_discount`,`o`.`points_discount` AS `points_discount`,(((coalesce(sum(((`oi`.`quantity` * `oi`.`unit_price_snapshot`) - `oi`.`discount_snapshot`)),0) + `o`.`ship_fee_snapshot`) - `o`.`voucher_discount`) - `o`.`points_discount`) AS `total` from (`orders` `o` left join `order_items` `oi` on((`oi`.`order_id` = `o`.`id`))) group by `o`.`id`,`o`.`ship_fee_snapshot`,`o`.`voucher_discount`,`o`.`points_discount`;

-- VIEW v_product_ratings
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_product_ratings` AS select `pv`.`product_id` AS `product_id`,round(avg(`r`.`rating`),2) AS `avg_rating`,count(0) AS `review_count` from ((`reviews` `r` join `order_items` `oi` on((`oi`.`id` = `r`.`order_item_id`))) join `product_variants` `pv` on((`pv`.`id` = `oi`.`variant_id`))) where ((`r`.`parent_review_id` is null) and (`r`.`is_hidden` = 0) and (`r`.`deleted_at` is null)) group by `pv`.`product_id`;

-- VIEW v_public_trace
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_public_trace` AS select `lt`.`qr_code` AS `qr_code`,`lt`.`lot_code` AS `lot_code`,`p`.`name` AS `product_name`,`lt`.`harvested_on` AS `harvested_on`,`lt`.`expires_on` AS `expires_on`,`g`.`code` AS `greenhouse_code`,`g`.`name` AS `greenhouse_name`,`pv`.`name` AS `variety_name`,`cc`.`start_date` AS `planted_on` from (((((`lots` `lt` join `products` `p` on((`p`.`id` = `lt`.`product_id`))) join `harvests` `h` on((`h`.`lot_id` = `lt`.`id`))) join `crop_cycles` `cc` on((`cc`.`id` = `h`.`crop_cycle_id`))) join `greenhouses` `g` on((`g`.`id` = `cc`.`greenhouse_id`))) join `plant_varieties` `pv` on((`pv`.`id` = `cc`.`variety_id`))) where (`lt`.`is_public_trace` = 1);

-- VIEW v_revenue_by_day
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_revenue_by_day` AS select `o`.`shop_id` AS `shop_id`,`o`.`delivery_date` AS `day`,sum((`t`.`total` - coalesce(`r`.`refund`,0))) AS `revenue`,coalesce(sum(`cg`.`cost`),0) AS `cost`,(sum((`t`.`total` - coalesce(`r`.`refund`,0))) - coalesce(sum(`cg`.`cost`),0)) AS `profit` from (((`orders` `o` join `v_order_totals` `t` on((`t`.`order_id` = `o`.`id`))) left join (select `complaints`.`order_id` AS `order_id`,sum(`complaints`.`refund_amount`) AS `refund` from `complaints` where ((`complaints`.`compensated_at` is not null) and (`complaints`.`resolution_type_code` = 'refund')) group by `complaints`.`order_id`) `r` on((`r`.`order_id` = `o`.`id`))) left join (select `d`.`order_id` AS `order_id`,sum((-(`l`.`quantity_delta`) * `l`.`unit_cost_snapshot`)) AS `cost` from (`stock_document_lines` `l` join `stock_documents` `d` on((`d`.`id` = `l`.`document_id`))) where ((`d`.`doc_type_code` = 'issue') and (`d`.`order_id` is not null)) group by `d`.`order_id`) `cg` on((`cg`.`order_id` = `o`.`id`))) where (`o`.`status_code` = 'completed') group by `o`.`shop_id`,`o`.`delivery_date`;

-- VIEW v_slot_usage
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_slot_usage` AS select `o`.`slot_id` AS `slot_id`,`o`.`delivery_date` AS `delivery_date`,count(0) AS `order_count`,coalesce(`s`.`max_orders`,`fn_setting_int`(`s`.`shop_id`,'max_orders_per_slot')) AS `max_orders` from (`orders` `o` join `delivery_slots` `s` on((`s`.`id` = `o`.`slot_id`))) where (`fn_meta_flag`(`o`.`status_lk`,`o`.`status_code`,'holds_slot') = 1) group by `o`.`slot_id`,`o`.`delivery_date`,`s`.`max_orders`,`s`.`shop_id`;

-- VIEW v_stock_by_lot_variant
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_stock_by_lot_variant` AS select `l`.`lot_id` AS `lot_id`,`l`.`variant_id` AS `variant_id`,coalesce(sum(if((json_unquote(json_extract(`lv`.`meta`,'$.affects_on_hand')) = 'true'),`l`.`quantity_delta`,0)),0) AS `on_hand`,coalesce(sum(if((json_unquote(json_extract(`lv`.`meta`,'$.affects_reserved')) = 'true'),`l`.`quantity_delta`,0)),0) AS `reserved`,(coalesce(sum(if((json_unquote(json_extract(`lv`.`meta`,'$.affects_on_hand')) = 'true'),`l`.`quantity_delta`,0)),0) - coalesce(sum(if((json_unquote(json_extract(`lv`.`meta`,'$.affects_reserved')) = 'true'),`l`.`quantity_delta`,0)),0)) AS `available` from ((`stock_document_lines` `l` join `stock_documents` `d` on((`d`.`id` = `l`.`document_id`))) join `lookup_values` `lv` on(((`lv`.`type_code` = `d`.`doc_type_lk`) and (`lv`.`code` = `d`.`doc_type_code`)))) where (`l`.`variant_id` is not null) group by `l`.`lot_id`,`l`.`variant_id`;

-- VIEW v_voucher_usage
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_voucher_usage` AS select `vc`.`id` AS `voucher_id`,`vc`.`total_quantity` AS `total_quantity`,count(`o`.`id`) AS `used_count`,(`vc`.`total_quantity` - count(`o`.`id`)) AS `remaining` from (`vouchers` `vc` left join `orders` `o` on(((`o`.`voucher_id` = `vc`.`id`) and (`fn_meta_flag`(`o`.`status_lk`,`o`.`status_code`,'counts_voucher_usage') = 1)))) group by `vc`.`id`,`vc`.`total_quantity`;

-- VIEW v_zone_effective
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_zone_effective` AS with recursive `chain` (`zone_id`,`anc_id`,`depth`) as (select `delivery_zones`.`id` AS `id`,`delivery_zones`.`id` AS `id`,0 AS `0` from `delivery_zones` union all select `c`.`zone_id` AS `zone_id`,`z`.`parent_id` AS `parent_id`,(`c`.`depth` + 1) AS `c.depth + 1` from (`chain` `c` join `delivery_zones` `z` on((`z`.`id` = `c`.`anc_id`))) where (`z`.`parent_id` is not null)) select `z`.`id` AS `zone_id`,`z`.`shop_id` AS `shop_id`,`z`.`parent_id` AS `parent_id`,`z`.`name` AS `name`,`z`.`is_active` AS `is_active`,(select `a`.`ship_fee` from (`chain` `c` join `delivery_zones` `a` on((`a`.`id` = `c`.`anc_id`))) where ((`c`.`zone_id` = `z`.`id`) and (`a`.`ship_fee` is not null)) order by `c`.`depth` limit 1) AS `ship_fee`,coalesce((select `a`.`free_ship_threshold` from (`chain` `c` join `delivery_zones` `a` on((`a`.`id` = `c`.`anc_id`))) where ((`c`.`zone_id` = `z`.`id`) and (`a`.`free_ship_threshold` is not null)) order by `c`.`depth` limit 1),`fn_setting_decimal`(`z`.`shop_id`,'free_ship_threshold')) AS `free_ship_threshold`,(select `a`.`uses_time_slots` from (`chain` `c` join `delivery_zones` `a` on((`a`.`id` = `c`.`anc_id`))) where ((`c`.`zone_id` = `z`.`id`) and (`a`.`uses_time_slots` is not null)) order by `c`.`depth` limit 1) AS `uses_time_slots`,(select `a`.`lead_time_days` from (`chain` `c` join `delivery_zones` `a` on((`a`.`id` = `c`.`anc_id`))) where ((`c`.`zone_id` = `z`.`id`) and (`a`.`lead_time_days` is not null)) order by `c`.`depth` limit 1) AS `lead_time_days` from `delivery_zones` `z`;

-- VIEW v_cart_price_changes
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_cart_price_changes` AS select `ci`.`cart_id` AS `cart_id`,`ci`.`variant_id` AS `variant_id`,`ci`.`unit_price_when_added` AS `unit_price_when_added`,`cp`.`price` AS `current_price`,(`cp`.`price` - `ci`.`unit_price_when_added`) AS `price_diff` from (`cart_items` `ci` join `v_current_prices` `cp` on((`cp`.`variant_id` = `ci`.`variant_id`))) where (`cp`.`price` <> `ci`.`unit_price_when_added`);

-- VIEW v_combo_vs_retail
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_combo_vs_retail` AS select `c`.`id` AS `combo_id`,`c`.`shop_id` AS `shop_id`,`c`.`name` AS `name`,`c`.`price` AS `combo_price`,sum((`ci`.`quantity` * `cp`.`price`)) AS `retail_total`,(sum((`ci`.`quantity` * `cp`.`price`)) - `c`.`price`) AS `saving` from ((`combos` `c` join `combo_items` `ci` on((`ci`.`combo_id` = `c`.`id`))) join `v_current_prices` `cp` on((`cp`.`variant_id` = `ci`.`variant_id`))) group by `c`.`id`,`c`.`shop_id`,`c`.`name`,`c`.`price`;

-- VIEW v_expiring_lots
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_expiring_lots` AS select `lt`.`id` AS `lot_id`,`lt`.`shop_id` AS `shop_id`,`lt`.`lot_code` AS `lot_code`,`lt`.`product_id` AS `product_id`,`lt`.`expires_on` AS `expires_on`,(to_days(`lt`.`expires_on`) - to_days(curdate())) AS `days_left` from `lots` `lt` where (((to_days(`lt`.`expires_on`) - to_days(curdate())) <= `fn_setting_int`(`lt`.`shop_id`,'expiry_warning_days')) and exists(select 1 from `v_stock_by_lot_variant` `s` where ((`s`.`lot_id` = `lt`.`id`) and (`s`.`on_hand` > 0))));

-- VIEW v_low_stock
SET SESSION sql_mode = @export_sql_mode;
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
CREATE ALGORITHM=UNDEFINED SQL SECURITY DEFINER VIEW `v_low_stock` AS select `v`.`variant_id` AS `variant_id`,`p`.`shop_id` AS `shop_id`,sum(`v`.`available`) AS `available`,`fn_setting_int`(`p`.`shop_id`,'low_stock_threshold') AS `threshold` from ((`v_stock_by_lot_variant` `v` join `product_variants` `pv` on((`pv`.`id` = `v`.`variant_id`))) join `products` `p` on((`p`.`id` = `pv`.`product_id`))) group by `v`.`variant_id`,`p`.`shop_id` having (sum(`v`.`available`) <= `fn_setting_int`(`p`.`shop_id`,'low_stock_threshold'));

-- TRIGGER trg_complaint_items_bi
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_complaint_items_bi` BEFORE INSERT ON `complaint_items` FOR EACH ROW BEGIN
  DECLARE v_order BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_item_order BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_qty INT DEFAULT NULL;
  DECLARE v_status VARCHAR(50) DEFAULT NULL;
  SELECT order_id, status_code INTO v_order, v_status FROM complaints WHERE id = NEW.complaint_id;
  SELECT order_id, quantity INTO v_item_order, v_qty FROM order_items WHERE id = NEW.order_item_id;
  IF v_order IS NULL OR v_item_order IS NULL OR v_order <> v_item_order THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_ITEM_INVALID: dong khong thuoc don khieu nai';
  END IF;
  IF NEW.quantity > v_qty THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_ITEM_QTY: vuot so luong da dat';
  END IF;
  IF v_status <> 'submitted' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_ITEM_REQUIRES_SUBMITTED';
  END IF;
  SET NEW.blocks_new_claim = 1;
END$$
DELIMITER ;

-- TRIGGER trg_complaint_items_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_complaint_items_bu` BEFORE UPDATE ON `complaint_items` FOR EACH ROW BEGIN
  IF NOT (NEW.complaint_id <=> OLD.complaint_id AND NEW.order_item_id <=> OLD.order_item_id AND NEW.quantity <=> OLD.quantity) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_ITEM_IMMUTABLE';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_complaints_bi
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_complaints_bi` BEFORE INSERT ON `complaints` FOR EACH ROW BEGIN
  DECLARE v_owner BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_shop BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_delivered DATETIME(3) DEFAULT NULL;
  SELECT user_id, shop_id INTO v_owner, v_shop FROM orders WHERE id = NEW.order_id;
  SELECT MIN(changed_at) INTO v_delivered FROM order_status_history
    WHERE order_id = NEW.order_id AND to_code = 'delivered';
  IF v_owner IS NULL OR v_owner <> NEW.user_id OR v_delivered IS NULL OR
     NOW(3) > TIMESTAMPADD(HOUR, fn_setting_int(v_shop,'complaint_window_hours'), v_delivered) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_NOT_ELIGIBLE';
  END IF;
  IF NEW.status_code <> 'submitted' OR NEW.resolution_type_code IS NOT NULL OR NEW.compensated_at IS NOT NULL OR NEW.resolved_at IS NOT NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_INITIAL_STATUS';
  END IF;
  IF NEW.reason_code IN ('damaged','spoiled') AND JSON_LENGTH(NEW.photos) = 0 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_PHOTO_REQUIRED';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_complaints_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_complaints_bu` BEFORE UPDATE ON `complaints` FOR EACH ROW BEGIN
  DECLARE v_cap DECIMAL(15,2) DEFAULT 0;
  DECLARE v_recipient BIGINT UNSIGNED DEFAULT NULL;
  IF OLD.status_code IN ('resolved','rejected','withdrawn') AND NEW.status_code <> OLD.status_code THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPLAINT_CLOSED';
  END IF;
  IF OLD.compensated_at IS NOT NULL AND NOT (NEW.compensated_at <=> OLD.compensated_at AND NEW.refund_amount <=> OLD.refund_amount AND NEW.resolution_type_code <=> OLD.resolution_type_code AND NEW.compensation_voucher_id <=> OLD.compensation_voucher_id) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPENSATION_ALREADY_DONE';
  END IF;
  IF NEW.status_code = 'resolved' AND NEW.resolution_type_code = 'compensation_voucher' THEN
    SELECT recipient_user_id INTO v_recipient FROM vouchers WHERE id = NEW.compensation_voucher_id;
    IF v_recipient IS NULL OR v_recipient <> NEW.user_id THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'COMPENSATION_VOUCHER_RECIPIENT_INVALID';
    END IF;
  END IF;
  IF NEW.refund_amount IS NOT NULL THEN
    SELECT COALESCE(SUM(FLOOR(ci.quantity * oi.net_paid_snapshot * 100 / oi.quantity) / 100), 0) INTO v_cap
    FROM complaint_items ci JOIN order_items oi ON oi.id = ci.order_item_id WHERE ci.complaint_id = OLD.id;
    IF NEW.refund_amount > v_cap THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'REFUND_EXCEEDS_PAID';
    END IF;
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_complaints_au
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_complaints_au` AFTER UPDATE ON `complaints` FOR EACH ROW BEGIN
  IF NEW.status_code <> OLD.status_code THEN
    UPDATE complaint_items SET blocks_new_claim = (NEW.status_code NOT IN ('rejected','withdrawn'))
     WHERE complaint_id = NEW.id;
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_lots_bi
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_lots_bi` BEFORE INSERT ON `lots` FOR EACH ROW BEGIN
  DECLARE v_passed DECIMAL(12,3) DEFAULT NULL;
  DECLARE v_line_product BIGINT UNSIGNED DEFAULT NULL;
  IF NEW.purchase_line_id IS NOT NULL THEN
    SELECT product_id INTO v_line_product FROM purchase_receipt_lines WHERE id = NEW.purchase_line_id;
    IF v_line_product IS NOT NULL AND v_line_product <> NEW.product_id THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_PRODUCT_MISMATCH: san pham cua lo khac san pham cua dong nhap hang';
    END IF;
  END IF;
  IF fn_meta_flag('lot_source', NEW.source_code, 'requires_purchase_line') THEN
    IF NEW.purchase_line_id IS NULL THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_REQUIRES_PURCHASE_LINE: nguon nay can dong phieu mua';
    END IF;
    SELECT passed_kg INTO v_passed FROM purchase_receipt_lines WHERE id = NEW.purchase_line_id;
    IF v_passed IS NULL OR NEW.accepted_kg > v_passed THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_EXCEEDS_PASSED: accepted_kg > passed_kg cua dong phieu (hoac chua kiem)';
    END IF;
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_lots_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_lots_bu` BEFORE UPDATE ON `lots` FOR EACH ROW BEGIN
  IF OLD.unit_cost_per_kg IS NOT NULL AND NOT (NEW.unit_cost_per_kg <=> OLD.unit_cost_per_kg) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'IMMUTABLE_COLUMN: lots.unit_cost_per_kg da nhap';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_loyalty_transactions_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_loyalty_transactions_bu` BEFORE UPDATE ON `loyalty_transactions` FOR EACH ROW CALL sp_assert_immutable('loyalty_transactions')$$
DELIMITER ;

-- TRIGGER trg_loyalty_transactions_bd
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_loyalty_transactions_bd` BEFORE DELETE ON `loyalty_transactions` FOR EACH ROW CALL sp_assert_immutable('loyalty_transactions')$$
DELIMITER ;

-- TRIGGER trg_order_items_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_order_items_bu` BEFORE UPDATE ON `order_items` FOR EACH ROW BEGIN
  IF NOT (NEW.order_id <=> OLD.order_id AND NEW.variant_id <=> OLD.variant_id AND NEW.combo_id <=> OLD.combo_id AND NEW.quantity <=> OLD.quantity
          AND NEW.unit_price_snapshot <=> OLD.unit_price_snapshot AND NEW.discount_snapshot <=> OLD.discount_snapshot AND NEW.net_paid_snapshot <=> OLD.net_paid_snapshot) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'IMMUTABLE_COLUMN: order_items gia/so luong da chot';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_orders_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_orders_bu` BEFORE UPDATE ON `orders` FOR EACH ROW BEGIN
  IF NOT (NEW.order_no <=> OLD.order_no AND NEW.idempotency_key <=> OLD.idempotency_key
          AND NEW.ship_to_name <=> OLD.ship_to_name AND NEW.ship_to_phone <=> OLD.ship_to_phone
          AND NEW.ship_to_line <=> OLD.ship_to_line AND NEW.ship_fee_snapshot <=> OLD.ship_fee_snapshot
          AND NEW.user_id <=> OLD.user_id AND NEW.voucher_id <=> OLD.voucher_id
          AND NEW.voucher_discount <=> OLD.voucher_discount AND NEW.points_used <=> OLD.points_used
          AND NEW.points_discount <=> OLD.points_discount) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'IMMUTABLE_COLUMN: orders snapshot giao hang/phi ship/ma don';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_orders_ai
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_orders_ai` AFTER INSERT ON `orders` FOR EACH ROW BEGIN
  INSERT INTO order_status_history (order_id, from_code, to_code, changed_by, reason)
  VALUES (NEW.id, NULL, NEW.status_code, NEW.status_changed_by, NEW.status_reason);
END$$
DELIMITER ;

-- TRIGGER trg_orders_au
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_orders_au` AFTER UPDATE ON `orders` FOR EACH ROW BEGIN
  IF NEW.status_code <> OLD.status_code THEN
    INSERT INTO order_status_history (order_id, from_code, to_code, changed_by, reason)
    VALUES (NEW.id, OLD.status_code, NEW.status_code, NEW.status_changed_by,
      IF(NEW.status_reason IS NOT NULL AND (OLD.status_reason IS NULL OR NEW.status_reason <> OLD.status_reason), NEW.status_reason, NULL));
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_product_variants_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_product_variants_bu` BEFORE UPDATE ON `product_variants` FOR EACH ROW BEGIN
  IF NOT (NEW.sku <=> OLD.sku) THEN  -- [D36]
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'IMMUTABLE_COLUMN: product_variants.sku';
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_reviews_bi
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_reviews_bi` BEFORE INSERT ON `reviews` FOR EACH ROW BEGIN
  DECLARE v_owner BIGINT UNSIGNED DEFAULT NULL;
  DECLARE v_status VARCHAR(50) DEFAULT NULL;
  DECLARE v_parent BIGINT UNSIGNED DEFAULT NULL;
  IF NEW.parent_review_id IS NULL THEN
    SELECT o.user_id, o.status_code INTO v_owner, v_status
      FROM order_items oi JOIN orders o ON o.id = oi.order_id
      WHERE oi.id = NEW.order_item_id AND oi.variant_id IS NOT NULL;
    IF v_owner IS NULL OR v_owner <> NEW.author_id OR v_status IS NULL OR v_status <> 'completed' THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'REVIEW_NOT_ELIGIBLE';
    END IF;
  ELSE
    SELECT order_item_id INTO v_parent FROM reviews WHERE id = NEW.parent_review_id;
    IF v_parent IS NULL THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'REVIEW_REPLY_MUST_TARGET_ROOT';
    END IF;
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_stock_document_lines_bi
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_stock_document_lines_bi` BEFORE INSERT ON `stock_document_lines` FOR EACH ROW BEGIN
  DECLARE v_doc_code VARCHAR(50);
  DECLARE v_lot_status VARCHAR(50);
  DECLARE v_cost DECIMAL(15,2);
  DECLARE v_on BIGINT;
  DECLARE v_res BIGINT;
  DECLARE v_aff_on TINYINT;
  DECLARE v_aff_res TINYINT;
  DECLARE v_lot_product BIGINT UNSIGNED;
  DECLARE v_var_product BIGINT UNSIGNED DEFAULT NULL;
  SELECT doc_type_code INTO v_doc_code FROM stock_documents WHERE id = NEW.document_id;
  SELECT status_code, unit_cost_per_kg, product_id INTO v_lot_status, v_cost, v_lot_product FROM lots WHERE id = NEW.lot_id;
  IF NEW.variant_id IS NOT NULL THEN
    SELECT product_id INTO v_var_product FROM product_variants WHERE id = NEW.variant_id;
    IF v_var_product <> v_lot_product THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_VARIANT_MISMATCH: bien the khac san pham cua lo';
    END IF;
  END IF;
  IF fn_meta_flag('lot_status', v_lot_status, 'blocks_issue') AND fn_meta_flag('stock_doc_type', v_doc_code, 'respects_lot_lock') THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_BLOCKED: lo khong cho phep loai phieu nay';
  END IF;
  IF fn_meta_flag('stock_doc_type', v_doc_code, 'packs_kg') THEN
    IF v_cost IS NULL THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'LOT_NO_COST: lo chua co gia nhap, khong dong goi duoc';
    END IF;
    IF fn_lot_raw_kg(NEW.lot_id) - NEW.kg_delta < 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'PACK_EXCEEDS_LOT: kg dong goi vuot kg con lai cua lo';
    END IF;
  END IF;
  IF NEW.variant_id IS NULL THEN
    IF NEW.kg_delta < 0 AND fn_lot_raw_kg(NEW.lot_id) + NEW.kg_delta < 0 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'STOCK_INSUFFICIENT: hao hut vuot kg con lai cua lo';
    END IF;
  ELSE
    SET v_aff_on = fn_meta_flag('stock_doc_type', v_doc_code, 'affects_on_hand');
    SET v_aff_res = fn_meta_flag('stock_doc_type', v_doc_code, 'affects_reserved');
    IF v_aff_on OR v_aff_res THEN
      SET v_on = fn_lot_on_hand(NEW.lot_id, NEW.variant_id) + IF(v_aff_on, NEW.quantity_delta, 0);
      SET v_res = fn_lot_reserved(NEW.lot_id, NEW.variant_id) + IF(v_aff_res, NEW.quantity_delta, 0);
      IF v_on < 0 OR v_res < 0 OR v_on < v_res THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'STOCK_INSUFFICIENT: vuot ton kha dung';
      END IF;
    END IF;
  END IF;
END$$
DELIMITER ;

-- TRIGGER trg_stock_document_lines_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_stock_document_lines_bu` BEFORE UPDATE ON `stock_document_lines` FOR EACH ROW CALL sp_assert_immutable('stock_document_lines')$$
DELIMITER ;

-- TRIGGER trg_stock_document_lines_bd
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_stock_document_lines_bd` BEFORE DELETE ON `stock_document_lines` FOR EACH ROW CALL sp_assert_immutable('stock_document_lines')$$
DELIMITER ;

-- TRIGGER trg_stock_documents_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_stock_documents_bu` BEFORE UPDATE ON `stock_documents` FOR EACH ROW CALL sp_assert_immutable('stock_documents')$$
DELIMITER ;

-- TRIGGER trg_stock_documents_bd
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_stock_documents_bd` BEFORE DELETE ON `stock_documents` FOR EACH ROW CALL sp_assert_immutable('stock_documents')$$
DELIMITER ;

-- TRIGGER trg_variant_prices_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_variant_prices_bu` BEFORE UPDATE ON `variant_prices` FOR EACH ROW CALL sp_assert_immutable('variant_prices')$$
DELIMITER ;

-- TRIGGER trg_variant_prices_bd
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_variant_prices_bd` BEFORE DELETE ON `variant_prices` FOR EACH ROW CALL sp_assert_immutable('variant_prices')$$
DELIMITER ;

-- TRIGGER trg_weight_units_bu
SET SESSION sql_mode = 'ONLY_FULL_GROUP_BY,STRICT_TRANS_TABLES,NO_ZERO_IN_DATE,NO_ZERO_DATE,ERROR_FOR_DIVISION_BY_ZERO,NO_ENGINE_SUBSTITUTION';
SET NAMES 'utf8mb4' COLLATE 'utf8mb4_0900_ai_ci';
DELIMITER $$
CREATE TRIGGER `trg_weight_units_bu` BEFORE UPDATE ON `weight_units` FOR EACH ROW BEGIN
  IF NEW.factor_to_kg <> OLD.factor_to_kg AND EXISTS (SELECT 1 FROM product_variants WHERE weight_unit_id = OLD.id) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'UNIT_IN_USE: khong doi factor_to_kg khi da co bien the dung';
  END IF;
END$$
DELIMITER ;

SET SESSION sql_mode = @export_sql_mode;
SET SESSION time_zone = @export_time_zone;
SET SESSION foreign_key_checks = @export_foreign_key_checks;
SET SESSION character_set_client = @export_character_set_client;
SET SESSION character_set_results = @export_character_set_results;
SET SESSION collation_connection = @export_collation_connection;
-- End of schema export.
