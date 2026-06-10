package com.example.thermal;

import java.sql.*;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public class UserDAO {

    private static final Logger LOG = Logger.getLogger(UserDAO.class.getName());

    /** Authenticate a user. Returns User object on success, null on failure. */
    public static User login(String username, String password) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) {
            // Offline mode: accept default admin only
            if ("admin".equals(username) && "admin123".equals(password)) {
                return new User(0, "admin", "admin");
            }
            return null;
        }

        String sql = "SELECT id, username, salt, password_hash, role FROM users WHERE username = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String salt   = rs.getString("salt");
                    String stored = rs.getString("password_hash");
                    String input  = DatabaseManager.hashPassword(salt, password);
                    if (stored.equals(input)) {
                        User u = new User(rs.getInt("id"), rs.getString("username"), rs.getString("role"));
                        updateLastLogin(conn, u.getId());
                        return u;
                    }
                }
            }
        } catch (SQLException e) {
            LOG.severe("Login error: " + e.getMessage());
        }
        return null;
    }

    /** Register a new user. Returns true on success. */
    public static boolean register(String username, String password, String role) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) { LOG.warning("DB offline – cannot register."); return false; }

        String salt = DatabaseManager.generateSalt();
        String hash = DatabaseManager.hashPassword(salt, password);

        String sql = "INSERT INTO users (username, password_hash, salt, role) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, hash);
            ps.setString(3, salt);
            ps.setString(4, role);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            LOG.warning("Register error: " + e.getMessage());
            return false;
        }
    }

    /** Change a user's password. */
    public static boolean changePassword(int userId, String newPassword) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return false;
        String salt = DatabaseManager.generateSalt();
        String hash = DatabaseManager.hashPassword(salt, newPassword);
        String sql  = "UPDATE users SET password_hash=?, salt=? WHERE id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, hash);
            ps.setString(2, salt);
            ps.setInt(3, userId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            LOG.warning("Change password error: " + e.getMessage());
            return false;
        }
    }

    /** Delete a user by ID. */
    public static boolean deleteUser(int userId) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return false;
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id=?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            LOG.warning("Delete user error: " + e.getMessage());
            return false;
        }
    }

    /** Get all users (for admin panel). */
    public static List<User> getAllUsers() {
        List<User> users = new ArrayList<>();
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return users;

        String sql = "SELECT id, username, role, created_at, last_login FROM users ORDER BY id";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                User u = new User(rs.getInt("id"), rs.getString("username"), rs.getString("role"));
                Timestamp ts = rs.getTimestamp("created_at");
                if (ts != null) u.setCreatedAt(ts.toLocalDateTime());
                Timestamp ll = rs.getTimestamp("last_login");
                if (ll != null) u.setLastLogin(ll.toLocalDateTime());
                users.add(u);
            }
        } catch (SQLException e) {
            LOG.warning("getAllUsers error: " + e.getMessage());
        }
        return users;
    }

    private static void updateLastLogin(Connection conn, int userId) {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET last_login=NOW() WHERE id=?")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        } catch (SQLException e) {
            LOG.warning("updateLastLogin: " + e.getMessage());
        }
    }

    /** Check if a username is already taken. */
    public static boolean usernameExists(String username) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return false;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM users WHERE username=?")) {
            ps.setString(1, username);
            ResultSet rs = ps.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            return false;
        }
    }
}
