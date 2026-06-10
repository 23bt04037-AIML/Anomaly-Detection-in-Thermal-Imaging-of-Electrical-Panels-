package com.example.thermal;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

public class DetectionDAO {
    private static final Logger LOG = Logger.getLogger(DetectionDAO.class.getName());

    public static boolean saveDetection(Result result, int userId) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) { LOG.info("DB offline"); return false; }
        String sql = "INSERT INTO detections " +
                "(panel_id,filename,status,severity,fault_count,primary_fault," +
                "detected_classes,max_temperature,avg_temperature,anomaly_score,user_id) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1,  result.getPanelId());
            ps.setString(2,  result.getFilename());
            ps.setString(3,  result.getStatus());
            ps.setString(4,  result.getSeverity());
            ps.setInt(5,     result.getFaultCount());
            ps.setString(6,  result.getPrimaryFaultType());
            ps.setString(7,  result.getDetectedClassesSummary());
            ps.setDouble(8,  result.getMaxTemperature());
            ps.setDouble(9,  result.getAvgTemperature());
            ps.setDouble(10, result.getAnomalyScore());
            ps.setInt(11,    userId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) { LOG.warning("saveDetection: " + e.getMessage()); return false; }
    }

    public static List<Result> getAllDetections() {
        return fetchDetections("SELECT * FROM detections ORDER BY detection_time DESC LIMIT 500");
    }

    public static List<Result> getDetectionsByUser(int userId) {
        List<Result> list = new ArrayList<>();
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return list;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM detections WHERE user_id=? ORDER BY detection_time DESC")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) { LOG.warning(e.getMessage()); }
        return list;
    }

    public static boolean deleteDetection(int id) {
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return false;
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM detections WHERE id=?")) {
            ps.setInt(1, id); ps.executeUpdate(); return true;
        } catch (SQLException e) { return false; }
    }

    public static int[] getSummaryStats(int userId) {
        int[] stats = {0,0,0,0};
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return stats;
        String sql = "SELECT COUNT(*) total," +
                "SUM(CASE WHEN severity='CRITICAL' THEN 1 ELSE 0 END) critical," +
                "SUM(CASE WHEN severity='WARNING'  THEN 1 ELSE 0 END) warning," +
                "SUM(CASE WHEN severity='NORMAL'   THEN 1 ELSE 0 END) normal FROM detections WHERE user_id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                stats[0]=rs.getInt("total"); stats[1]=rs.getInt("critical");
                stats[2]=rs.getInt("warning"); stats[3]=rs.getInt("normal");
            }
        } catch (SQLException e) { LOG.warning(e.getMessage()); }
        return stats;
    }

    private static List<Result> fetchDetections(String sql) {
        List<Result> list = new ArrayList<>();
        Connection conn = DatabaseManager.getConnection();
        if (conn == null) return list;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapRow(rs));
        } catch (SQLException e) { LOG.warning(e.getMessage()); }
        return list;
    }

    private static Result mapRow(ResultSet rs) throws SQLException {
        Result r = new Result(rs.getString("status"), rs.getDouble("max_temperature"),
                rs.getTimestamp("detection_time").toLocalDateTime(),
                rs.getString("panel_id"), rs.getDouble("anomaly_score"));
        r.setFilename(rs.getString("filename"));
        r.setSeverity(rs.getString("severity"));
        r.setFaultCount(rs.getInt("fault_count"));
        r.setPrimaryFaultType(rs.getString("primary_fault"));
        r.setAvgTemperature(rs.getDouble("avg_temperature"));
        return r;
    }
}
