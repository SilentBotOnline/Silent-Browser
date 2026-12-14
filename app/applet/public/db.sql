-- Silent Browser Production Database Schema (v0.0.8)
-- Target Database: u562139744_browserapi (MariaDB / MySQL 8+ utf8mb4)

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS `users` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT,
  `public_uid` CHAR(16) NOT NULL DEFAULT '',
  `email` VARCHAR(190) NOT NULL,
  `display_name` VARCHAR(120) NOT NULL DEFAULT '',
  `password_hash` VARCHAR(255) NOT NULL,
  `app_version` VARCHAR(32) NOT NULL DEFAULT '0.0.8',
  `two_factor_enabled` TINYINT(1) NOT NULL DEFAULT 0,
  `two_factor_method` VARCHAR(32) NOT NULL DEFAULT 'totp',
  `two_factor_secret_enc` VARCHAR(512) NULL,
  `two_factor_updated_at` TIMESTAMP NULL DEFAULT NULL,
  `status` ENUM('active', 'suspended', 'pending') NOT NULL DEFAULT 'active',
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `last_login_at` TIMESTAMP NULL DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_users_public_uid` (`public_uid`),
  UNIQUE KEY `uq_users_email` (`email`),
  KEY `idx_users_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_sessions` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` INT UNSIGNED NOT NULL,
  `token_hash` CHAR(64) NOT NULL,
  `device_id` VARCHAR(128) NOT NULL DEFAULT '',
  `device_name` VARCHAR(160) NOT NULL DEFAULT '',
  `platform` ENUM('android', 'desktop', 'web') NOT NULL DEFAULT 'web',
  `ip_address` VARCHAR(45) NOT NULL DEFAULT '',
  `user_agent` VARCHAR(255) NOT NULL DEFAULT '',
  `expires_at` DATETIME NOT NULL,
  `last_used_at` TIMESTAMP NULL DEFAULT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sessions_token_hash` (`token_hash`),
  KEY `idx_sessions_user_id` (`user_id`),
  CONSTRAINT `fk_user_sessions_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `user_2fa_codes` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id` INT UNSIGNED NULL DEFAULT NULL,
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
  `user_id` INT UNSIGNED NOT NULL,
  `theme_mode` VARCHAR(32) NOT NULL DEFAULT 'midnight',
  `search_engine` VARCHAR(32) NOT NULL DEFAULT 'duckduckgo',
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
  `user_id` INT UNSIGNED NOT NULL,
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
  `user_id` INT UNSIGNED NULL DEFAULT NULL,
  `event_type` VARCHAR(80) NOT NULL,
  `platform` ENUM('android', 'desktop', 'web', 'api') NOT NULL DEFAULT 'api',
  `ip_address` VARCHAR(45) NOT NULL DEFAULT '',
  `details_json` TEXT NULL,
  `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_audit_user_created` (`user_id`, `created_at`),
  KEY `idx_audit_event` (`event_type`),
  CONSTRAINT `fk_audit_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
