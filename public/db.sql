-- Silent Browser Production Database Schema
-- Target Database: u562139744_browserapi (MariaDB / MySQL 8+ utf8mb4)

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `users` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `public_uid` CHAR(16) NOT NULL,
  `email` VARCHAR(190) NOT NULL,
  `display_name` VARCHAR(120) NOT NULL DEFAULT '',
  `password_hash` VARCHAR(255) NOT NULL,
  `app_version` VARCHAR(32) NOT NULL DEFAULT '0.0.8',
  `two_factor_enabled` TINYINT(1) NOT NULL DEFAULT 0,
  `two_factor_method` VARCHAR(32) NOT NULL DEFAULT 'email',
  `two_factor_secret_enc` TEXT NULL,
  `two_factor_updated_at` TIMESTAMP NULL DEFAULT NULL,
  `security_alerts` TINYINT(1) NOT NULL DEFAULT 1,
  `biometric_enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `password_changed_at` TIMESTAMP NULL DEFAULT NULL,
  `theme_preference` VARCHAR(16) NOT NULL DEFAULT 'white',
  `theme_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0,
  `news_feed_enabled` TINYINT(1) NOT NULL DEFAULT 0,
  `news_feed_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0,
  `status` ENUM('active', 'suspended', 'pending') NOT NULL DEFAULT 'active',
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `last_login_at` TIMESTAMP NULL DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_users_public_uid` (`public_uid`),
  UNIQUE KEY `uq_users_email` (`email`),
  KEY `idx_users_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Idempotent column upgrades for pre-existing users tables (MariaDB 10.5+ / MySQL 8+)
ALTER TABLE `users`
  ADD COLUMN IF NOT EXISTS `app_version` VARCHAR(32) NOT NULL DEFAULT '0.0.8' AFTER `password_hash`,
  ADD COLUMN IF NOT EXISTS `two_factor_enabled` TINYINT(1) NOT NULL DEFAULT 0 AFTER `app_version`,
  ADD COLUMN IF NOT EXISTS `two_factor_method` VARCHAR(32) NOT NULL DEFAULT 'email' AFTER `two_factor_enabled`,
  ADD COLUMN IF NOT EXISTS `two_factor_secret_enc` TEXT NULL AFTER `two_factor_method`,
  ADD COLUMN IF NOT EXISTS `two_factor_updated_at` TIMESTAMP NULL DEFAULT NULL AFTER `two_factor_secret_enc`,
  ADD COLUMN IF NOT EXISTS `security_alerts` TINYINT(1) NOT NULL DEFAULT 1 AFTER `two_factor_updated_at`,
  ADD COLUMN IF NOT EXISTS `biometric_enabled` TINYINT(1) NOT NULL DEFAULT 1 AFTER `security_alerts`,
  ADD COLUMN IF NOT EXISTS `password_changed_at` TIMESTAMP NULL DEFAULT NULL AFTER `biometric_enabled`,
  ADD COLUMN IF NOT EXISTS `theme_preference` VARCHAR(16) NOT NULL DEFAULT 'white' AFTER `password_changed_at`,
  ADD COLUMN IF NOT EXISTS `theme_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER `theme_preference`,
  ADD COLUMN IF NOT EXISTS `news_feed_enabled` TINYINT(1) NOT NULL DEFAULT 0 AFTER `theme_updated_at`,
  ADD COLUMN IF NOT EXISTS `news_feed_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER `news_feed_enabled`;

CREATE TABLE IF NOT EXISTS `user_sessions` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `token_hash` CHAR(64) NOT NULL,
  `device_id` VARCHAR(128) NOT NULL DEFAULT '',
  `device_name` VARCHAR(160) NOT NULL DEFAULT '',
  `platform` ENUM('android', 'desktop', 'web') NOT NULL DEFAULT 'web',
  `ip_address` VARCHAR(45) NOT NULL DEFAULT '',
  `user_agent` VARCHAR(255) NOT NULL DEFAULT '',
  `expires_at` TIMESTAMP NOT NULL,
  `last_used_at` TIMESTAMP NULL DEFAULT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sessions_token_hash` (`token_hash`),
  KEY `idx_sessions_user_id` (`user_id`),
  KEY `idx_sessions_expires_at` (`expires_at`),
  CONSTRAINT `fk_sessions_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_2fa_codes` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NULL DEFAULT NULL,
  `email` VARCHAR(190) NOT NULL,
  `code` CHAR(6) NOT NULL,
  `purpose` ENUM('login', 'register', 'support_autoreply') NOT NULL DEFAULT 'login',
  `is_used` TINYINT(1) NOT NULL DEFAULT 0,
  `expires_at` TIMESTAMP NOT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_2fa_email_code` (`email`, `code`, `is_used`, `expires_at`),
  KEY `idx_2fa_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `browser_settings` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `theme_mode` VARCHAR(32) NOT NULL DEFAULT 'white',
  `search_engine` VARCHAR(32) NOT NULL DEFAULT 'silent',
  `adblock_enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `dnt_enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `gpc_enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `proxy_mode` ENUM('direct', 'system', 'http', 'https', 'socks5') NOT NULL DEFAULT 'direct',
  `proxy_host` VARCHAR(255) NOT NULL DEFAULT '',
  `proxy_port` INT UNSIGNED NOT NULL DEFAULT 0,
  `proxy_username` VARCHAR(190) NOT NULL DEFAULT '',
  `proxy_password_enc` TEXT NULL,
  `proxy_bypass` TEXT NULL,
  `settings_json` LONGTEXT NULL,
  `version` BIGINT UNSIGNED NOT NULL DEFAULT 1,
  `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_browser_settings_user` (`user_id`),
  CONSTRAINT `fk_settings_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `browsing_sync_items` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NOT NULL,
  `client_item_id` VARCHAR(128) NOT NULL,
  `item_type` ENUM('bookmark', 'history', 'tab', 'reading_list', 'note') NOT NULL,
  `title` VARCHAR(500) NOT NULL DEFAULT '',
  `url` TEXT NOT NULL,
  `folder_name` VARCHAR(160) NOT NULL DEFAULT '',
  `payload_json` LONGTEXT NULL,
  `device_id` VARCHAR(128) NOT NULL DEFAULT '',
  `is_deleted` TINYINT(1) NOT NULL DEFAULT 0,
  `version` BIGINT UNSIGNED NOT NULL DEFAULT 1,
  `client_updated_at` DATETIME NOT NULL,
  `synced_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sync_user_item` (`user_id`, `client_item_id`),
  KEY `idx_sync_user_type_ver` (`user_id`, `item_type`, `version`),
  KEY `idx_sync_user_synced_at` (`user_id`, `synced_at`),
  CONSTRAINT `fk_sync_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_audit_logs` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` BIGINT UNSIGNED NULL DEFAULT NULL,
  `event_type` VARCHAR(80) NOT NULL,
  `platform` ENUM('android', 'desktop', 'web', 'api', 'webhook') NOT NULL DEFAULT 'api',
  `ip_address` VARCHAR(45) NOT NULL DEFAULT '',
  `details_json` TEXT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_audit_user_created` (`user_id`, `created_at`),
  KEY `idx_audit_event` (`event_type`),
  CONSTRAINT `fk_audit_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_email_webhooks` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `event_id` VARCHAR(128) NOT NULL,
  `event_type` VARCHAR(80) NOT NULL DEFAULT 'unknown',
  `sender` VARCHAR(255) NULL DEFAULT NULL,
  `recipient` VARCHAR(255) NULL DEFAULT NULL,
  `subject` VARCHAR(500) NULL DEFAULT NULL,
  `message_id` VARCHAR(255) NULL DEFAULT NULL,
  `signature_verified` TINYINT(1) NOT NULL DEFAULT 0,
  `ip_address` VARCHAR(45) NOT NULL DEFAULT '0.0.0.0',
  `headers_json` LONGTEXT NULL,
  `payload_json` LONGTEXT NOT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_wh_event_id` (`event_id`),
  KEY `idx_wh_event_type` (`event_type`),
  KEY `idx_wh_recipient` (`recipient`),
  KEY `idx_wh_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_support_tickets` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `ticket_id` VARCHAR(32) NOT NULL,
  `source` ENUM('web_form', 'inbound_email') NOT NULL DEFAULT 'inbound_email',
  `webhook_event_id` VARCHAR(128) NULL DEFAULT NULL,
  `sender_email` VARCHAR(255) NOT NULL,
  `sender_name` VARCHAR(160) NULL DEFAULT NULL,
  `recipient_email` VARCHAR(255) NOT NULL DEFAULT 'support@silentbrowser.silentbot.online',
  `subject` VARCHAR(500) NOT NULL,
  `message_body` LONGTEXT NOT NULL,
  `original_message_id` VARCHAR(255) NULL DEFAULT NULL,
  `status` ENUM('open', 'replied', 'closed') NOT NULL DEFAULT 'open',
  `autoreply_sent` TINYINT(1) NOT NULL DEFAULT 0,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_id` (`ticket_id`),
  KEY `idx_ticket_sender` (`sender_email`),
  KEY `idx_ticket_status` (`status`),
  KEY `idx_ticket_created_at` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_portal_sections` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `section_key` VARCHAR(64) NOT NULL DEFAULT 'highlight',
  `title` VARCHAR(255) NOT NULL,
  `subtitle` VARCHAR(500) NOT NULL DEFAULT '',
  `url` TEXT NOT NULL,
  `badge_text` VARCHAR(40) NOT NULL DEFAULT 'PICK',
  `sort_order` INT NOT NULL DEFAULT 100,
  `is_active` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_portal_active_sort` (`is_active`, `sort_order`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_qr_handoff` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `session_code` CHAR(32) NOT NULL,
  `user_id` BIGINT UNSIGNED NULL DEFAULT NULL,
  `status` ENUM('pending', 'claimed', 'expired') NOT NULL DEFAULT 'pending',
  `device_hint` VARCHAR(160) NOT NULL DEFAULT '',
  `expires_at` TIMESTAMP NOT NULL,
  `claimed_at` TIMESTAMP NULL DEFAULT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_qr_session_code` (`session_code`),
  KEY `idx_qr_expires` (`expires_at`),
  CONSTRAINT `fk_qr_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_qr_sync_relay` (
  `session_id` VARCHAR(64) NOT NULL,
  `expires_at` BIGINT UNSIGNED NOT NULL,
  `salt_b64` VARCHAR(128) NOT NULL,
  `iv_b64` VARCHAR(64) NOT NULL,
  `ciphertext_b64` MEDIUMTEXT NOT NULL,
  `origin` VARCHAR(32) NOT NULL DEFAULT 'android',
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`session_id`),
  KEY `idx_qr_relay_expires` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_relay_nodes` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `node_code` VARCHAR(64) NOT NULL,
  `label` VARCHAR(120) NOT NULL,
  `region` VARCHAR(80) NOT NULL,
  `protocol` ENUM('http', 'https', 'socks5') NOT NULL DEFAULT 'socks5',
  `host` VARCHAR(255) NOT NULL,
  `port` INT UNSIGNED NOT NULL,
  `latency_ms` INT UNSIGNED NOT NULL DEFAULT 0,
  `is_active` TINYINT(1) NOT NULL DEFAULT 1,
  `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_relay_node_code` (`node_code`),
  KEY `idx_relay_active` (`is_active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `silent_browser_releases` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `platform` ENUM('android', 'desktop-win', 'desktop-mac', 'desktop-linux') NOT NULL,
  `version_name` VARCHAR(40) NOT NULL,
  `version_code` INT UNSIGNED NOT NULL DEFAULT 1,
  `download_url` TEXT NOT NULL,
  `sha256_hex` CHAR(64) NOT NULL DEFAULT '',
  `release_notes` TEXT NULL,
  `is_latest` TINYINT(1) NOT NULL DEFAULT 1,
  `published_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_releases_platform_latest` (`platform`, `is_latest`, `version_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Idempotent seed data for Relay Nodes, Portal Sections, and Releases
INSERT INTO `silent_browser_relay_nodes` (`node_code`, `label`, `region`, `protocol`, `host`, `port`, `latency_ms`, `is_active`)
VALUES
  ('CH-ZRH-01', 'Zurich Privacy Relay',    'Zurich, Switzerland',    'socks5', '185.220.101.42', 1080, 18, 1),
  ('NL-AMS-02', 'Amsterdam Privacy Relay', 'Amsterdam, Netherlands', 'socks5', '195.35.39.21',   1080, 24, 1),
  ('SE-ARN-03', 'Stockholm Stealth Relay', 'Stockholm, Sweden',      'socks5', '193.138.218.72', 1080, 31, 1),
  ('DE-FRA-04', 'Frankfurt HTTPS Relay',   'Frankfurt, Germany',     'https',  '149.202.180.9',  443,  22, 1),
  ('SG-SIN-05', 'Singapore Asia Node',     'Singapore',              'socks5', '103.253.41.88',  1080, 55, 1)
ON DUPLICATE KEY UPDATE
  `label` = VALUES(`label`),
  `region` = VALUES(`region`),
  `protocol` = VALUES(`protocol`),
  `host` = VALUES(`host`),
  `port` = VALUES(`port`),
  `latency_ms` = VALUES(`latency_ms`),
  `is_active` = VALUES(`is_active`);

INSERT INTO `silent_browser_portal_sections` (`section_key`, `title`, `subtitle`, `url`, `badge_text`, `sort_order`, `is_active`)
SELECT 'news', 'Latest Tech News', 'Real-time engineering stories from Hacker News and DEV Community with 16:9 media.', 'https://browser.silentbot.online/#live-feed', 'NEWS', 1, 1
WHERE NOT EXISTS (SELECT 1 FROM `silent_browser_portal_sections` WHERE `section_key` = 'news');

INSERT INTO `silent_browser_portal_sections` (`section_key`, `title`, `subtitle`, `url`, `badge_text`, `sort_order`, `is_active`)
SELECT 'github', 'Trending GitHub', 'Actively pushed high-star open-source repositories updated live via GitHub Search.', 'https://browser.silentbot.online/#live-feed', 'GITHUB', 2, 1
WHERE NOT EXISTS (SELECT 1 FROM `silent_browser_portal_sections` WHERE `section_key` = 'github');

INSERT INTO `silent_browser_portal_sections` (`section_key`, `title`, `subtitle`, `url`, `badge_text`, `sort_order`, `is_active`)
SELECT 'highlights', 'Web Highlights', 'Live open-source privacy tools, security advisories, and community highlights.', 'https://browser.silentbot.online/#live-feed', 'HIGHLIGHT', 3, 1
WHERE NOT EXISTS (SELECT 1 FROM `silent_browser_portal_sections` WHERE `section_key` = 'highlights');

INSERT INTO `silent_browser_releases` (`platform`, `version_name`, `version_code`, `download_url`, `sha256_hex`, `release_notes`, `is_latest`)
SELECT 'desktop-win', '0.0.8', 8, 'https://browser.silentbot.online/releases/SilentBrowser-Setup-0.0.8-x64.exe', '15a99555a95073b96c4cc5083bc8469838b75d29627f588ceb6b20d8bc44d9a5', 'Windows 10/11 x64 production installer & portable executable.', 1
WHERE NOT EXISTS (SELECT 1 FROM `silent_browser_releases` WHERE `platform` = 'desktop-win' AND `version_code` = 8);

INSERT INTO `silent_browser_releases` (`platform`, `version_name`, `version_code`, `download_url`, `sha256_hex`, `release_notes`, `is_latest`)
SELECT 'android', '0.8.0', 9, 'https://browser.silentbot.online/#downloads', '64353295d335228580e1837e906f9eeeeeb3c0550d65eeaea9459459a9ebbe6d', 'Android native build v0.8.0 (Build 9) with biometric lock, adblocker engine, and hardware panic wipe.', 1
WHERE NOT EXISTS (SELECT 1 FROM `silent_browser_releases` WHERE `platform` = 'android' AND `version_code` = 9);
