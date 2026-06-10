package com.example.thermal;

import java.sql.*;
import java.util.logging.Logger;

/**
 * Manages the MySQL connection.
 * Reads connection details from system properties (set via -D flags)
 * or falls back to the defaults below.
 *
 * Usage:
 *   Connection c = DatabaseManager.getConnection();
 *
 * Set custom DB via VM args:
 *   -Ddb.url=jdbc:mysql://localhost:3306/thermal_db
 *   -Ddb.user=root
 *   -Ddb.password=yourpassword
 */
public class DatabaseManager {

    private static final Logger LOG = Logger.getLogger(DatabaseManager.class.getName());

    // ── Default connection settings ──────────────────────────────────────────
    private static final String DEFAULT_URL  = "jdbc:mysql://localhost:3306/thermal_detection"
            + "?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASS = "";           // Change to your MySQL password
    // ─────────────────────────────────────────────────────────────────────────

    private static Connection connection = null;
    private static boolean dbAvailable   = false;

    static {
        initConnection();
    }

    private static void initConnection() {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            String url  = System.getProperty("db.url",      DEFAULT_URL);
            String user = System.getProperty("db.user",     DEFAULT_USER);
            String pass = System.getProperty("db.password", DEFAULT_PASS);

            connection   = DriverManager.getConnection(url, user, pass);
            dbAvailable  = true;
            LOG.info("✅ MySQL connected: " + url);
            ensureTablesExist();
        } catch (Exception e) {
            dbAvailable = false;
            LOG.warning("⚠️  MySQL not available – running in offline mode. " + e.getMessage());
        }
    }

    public static Connection getConnection() {
        if (!dbAvailable) return null;
        try {
            // Reconnect if closed
            if (connection == null || connection.isClosed()) {
                initConnection();
            }
        } catch (SQLException e) {
            LOG.warning("Connection check failed: " + e.getMessage());
        }
        return connection;
    }

    public static boolean isAvailable() { return dbAvailable; }

    /** Create tables if they don't exist (fallback if user didn't run .sql file). */
    private static void ensureTablesExist() {
        try (Statement st = connection.createStatement()) {
            st.execute(
                "CREATE TABLE IF NOT EXISTS users (" +
                "  id            INT AUTO_INCREMENT PRIMARY KEY," +
                "  username      VARCHAR(50)  NOT NULL UNIQUE," +
                "  password_hash VARCHAR(128) NOT NULL," +
                "  salt          VARCHAR(64)  NOT NULL," +
                "  role          VARCHAR(10)  NOT NULL DEFAULT 'user'," +
                "  created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "  last_login    TIMESTAMP NULL)"
            );
            st.execute(
                "CREATE TABLE IF NOT EXISTS detections (" +
                "  id               INT AUTO_INCREMENT PRIMARY KEY," +
                "  panel_id         VARCHAR(50)  NOT NULL," +
                "  filename         VARCHAR(255) NOT NULL," +
                "  status           VARCHAR(20)  NOT NULL," +
                "  severity         VARCHAR(20)  NOT NULL," +
                "  fault_count      INT          NOT NULL DEFAULT 0," +
                "  primary_fault    VARCHAR(100) NOT NULL DEFAULT 'None'," +
                "  detected_classes TEXT," +
                "  max_temperature  DOUBLE       NOT NULL DEFAULT 0.0," +
                "  avg_temperature  DOUBLE       NOT NULL DEFAULT 0.0," +
                "  anomaly_score    DOUBLE       NOT NULL DEFAULT 0.0," +
                "  detection_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP," +
                "  user_id          INT          NOT NULL)"
            );

            // Insert default admin if none exists
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT IGNORE INTO users (username, password_hash, salt, role) VALUES (?,?,?,?)")) {
                String salt = "SALT_ADMIN";
                ps.setString(1, "admin");
                ps.setString(2, hashPassword(salt, "admin123"));
                ps.setString(3, salt);
                ps.setString(4, "admin");
                ps.executeUpdate();
            }
            LOG.info("Tables verified/created.");
        } catch (Exception e) {
            LOG.warning("Table creation failed: " + e.getMessage());
        }
    }

    /** SHA-256 password hash: hash(salt + password) */
    public static String hashPassword(String salt, String password) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest((salt + password).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Hashing failed", e);
        }
    }

    /** Generate a random 16-char salt. */
    public static String generateSalt() {
        java.util.Random rnd = new java.util.Random();
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    public static void closeConnection() {
        try {
            if (connection != null && !connection.isClosed()) connection.close();
        } catch (SQLException e) {
            LOG.warning("Close error: " + e.getMessage());
        }
    }
}
