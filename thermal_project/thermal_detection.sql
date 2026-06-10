-- ============================================================
--  Thermal Panel Anomaly Detection System - MySQL Schema
--  Run this file in MySQL before starting the application:
--  mysql -u root -p < thermal_detection.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS thermal_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE thermal_db;

-- ============================================================
--  Table: users
-- ============================================================
CREATE TABLE IF NOT EXISTS users (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(128) NOT NULL,   -- SHA-256 hex digest
    salt          VARCHAR(64)  NOT NULL,
    role          ENUM('admin','user') NOT NULL DEFAULT 'user',
    created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_login    TIMESTAMP NULL
);

-- ============================================================
--  Table: detections
-- ============================================================
CREATE TABLE IF NOT EXISTS detections (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    panel_id         VARCHAR(50)  NOT NULL,
    filename         VARCHAR(255) NOT NULL,
    status           VARCHAR(20)  NOT NULL,   -- NORMAL / FAULT
    severity         VARCHAR(20)  NOT NULL,   -- NORMAL / WARNING / CRITICAL
    fault_count      INT          NOT NULL DEFAULT 0,
    primary_fault    VARCHAR(100) NOT NULL DEFAULT 'None',
    detected_classes TEXT,
    max_temperature  DOUBLE       NOT NULL DEFAULT 0.0,
    avg_temperature  DOUBLE       NOT NULL DEFAULT 0.0,
    anomaly_score    DOUBLE       NOT NULL DEFAULT 0.0,
    detection_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    user_id          INT          NOT NULL,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- ============================================================
--  Default admin account  (username: admin  password: admin123)
--  SHA-256("SALT_ADMIN" + "admin123")
-- ============================================================
INSERT IGNORE INTO users (username, password_hash, salt, role)
VALUES (
    'admin',
    SHA2(CONCAT('SALT_ADMIN', 'admin123'), 256),
    'SALT_ADMIN',
    'admin'
);

-- ============================================================
--  Indexes for faster history queries
-- ============================================================
CREATE INDEX IF NOT EXISTS idx_detections_panel    ON detections(panel_id);
CREATE INDEX IF NOT EXISTS idx_detections_severity ON detections(severity);
CREATE INDEX IF NOT EXISTS idx_detections_user     ON detections(user_id);

SELECT 'Database setup complete!' AS status;
