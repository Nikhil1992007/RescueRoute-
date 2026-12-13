import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * DisasterAlertDAO — Handles all MySQL database operations for the disaster_alerts table.
 */
public class DisasterAlertDAO {

    /**
     * Retrieves all published, active disaster alerts.
     */
    public List<RescueRouteServlet.DisasterAlert> getActiveAlerts() throws SQLException {
        return getAlerts(true);
    }

    /**
     * Retrieves all disaster alerts (active and historical) for Admin management.
     */
    public List<RescueRouteServlet.DisasterAlert> getAllAlerts() throws SQLException {
        return getAlerts(false);
    }

    private List<RescueRouteServlet.DisasterAlert> getAlerts(boolean activeOnly) throws SQLException {
        List<RescueRouteServlet.DisasterAlert> list = new ArrayList<>();
        String sql = "SELECT a.alert_id, a.alert_code, a.title, a.message, a.affected_location, " +
                     "a.severity, a.published_by, a.is_published, a.created_at, u.username AS author " +
                     "FROM disaster_alerts a " +
                     "LEFT JOIN users u ON a.published_by = u.user_id " +
                     (activeOnly ? "WHERE a.is_published = TRUE " : "") +
                     "ORDER BY a.alert_id DESC";

        // Fixed query without user input: simple Statement is safe and clear
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {
                list.add(mapAlert(rs));
            }
        }
        return list;
    }

    /**
     * Publishes a new disaster alert into MySQL.
     */
    public RescueRouteServlet.DisasterAlert publishAlert(String title, RescueRouteServlet.Severity severity,
                                                        String affectedArea, String message,
                                                        String publishedByUsername)
            throws SQLException, RescueRouteServlet.RescueRouteException {

        if (title == null || title.trim().isEmpty()) throw new RescueRouteServlet.RescueRouteException("Alert headline title is required.");
        if (severity == null) throw new RescueRouteServlet.RescueRouteException("Please select a valid alert severity.");
        if (affectedArea == null || affectedArea.trim().isEmpty()) throw new RescueRouteServlet.RescueRouteException("Affected area/location is required.");
        if (message == null || message.trim().isEmpty()) throw new RescueRouteServlet.RescueRouteException("Alert advisory message cannot be empty.");

        String findAdminSql = "SELECT user_id FROM users WHERE LOWER(username) = LOWER(?)";
        String countSql = "SELECT COUNT(*) FROM disaster_alerts";
        String insertSql = "INSERT INTO disaster_alerts (alert_code, title, message, affected_location, severity, published_by, is_published) " +
                           "VALUES (?, ?, ?, ?, ?, ?, TRUE)";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                int authorId = 1;
                String targetAuthor = (publishedByUsername != null) ? publishedByUsername.trim() : "admin";
                try (PreparedStatement psAdmin = con.prepareStatement(findAdminSql)) {
                    psAdmin.setString(1, targetAuthor);
                    try (ResultSet rs = psAdmin.executeQuery()) {
                        if (rs.next()) {
                            authorId = rs.getInt(1);
                        }
                    }
                }

                int count = 1;
                try (Statement st = con.createStatement();
                     ResultSet rs = st.executeQuery(countSql)) {
                    if (rs.next()) {
                        count = rs.getInt(1) + 1;
                    }
                }
                String code = String.format("ALT-%02d", count);

                int dbId;
                try (PreparedStatement psInsert = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    psInsert.setString(1, code);
                    psInsert.setString(2, title.trim());
                    psInsert.setString(3, message.trim());
                    psInsert.setString(4, affectedArea.trim());
                    psInsert.setString(5, severity.name());
                    psInsert.setInt(6, authorId);
                    psInsert.executeUpdate();

                    try (ResultSet keys = psInsert.getGeneratedKeys()) {
                        if (keys.next()) {
                            dbId = keys.getInt(1);
                        } else {
                            throw new SQLException("Failed to obtain generated alert_id.");
                        }
                    }
                }

                con.commit();

                RescueRouteServlet.DisasterAlert alert = new RescueRouteServlet.DisasterAlert(
                        code, title.trim(), severity, affectedArea.trim(), message.trim(), publishedByUsername
                );
                alert.setDatabaseId(dbId);
                return alert;

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
    }

    private RescueRouteServlet.DisasterAlert mapAlert(ResultSet rs) throws SQLException {
        int dbId = rs.getInt("alert_id");
        String code = rs.getString("alert_code");
        String title = rs.getString("title");
        String message = rs.getString("message");
        String area = rs.getString("affected_location");
        String sevStr = rs.getString("severity");
        boolean isPub = rs.getBoolean("is_published");
        String author = rs.getString("author");
        Timestamp createdAt = rs.getTimestamp("created_at");

        RescueRouteServlet.Severity severity = RescueRouteServlet.Severity.fromString(sevStr);
        RescueRouteServlet.DisasterAlert alert = new RescueRouteServlet.DisasterAlert(
                code, title, severity, area, message, author
        );
        alert.setDatabaseId(dbId);
        alert.setActive(isPub);
        if (createdAt != null) {
            alert.setPublishedAt(DBConnection.formatIst(createdAt, "MMM dd, HH:mm"));
        }
        return alert;
    }
}
