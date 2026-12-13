import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * ResourceDAO — Handles all MySQL database operations for the resources (fleet) table.
 */
public class ResourceDAO {

    /**
     * Retrieves all rescue resources from MySQL.
     */
    public List<RescueRouteServlet.Resource> getAllResources() throws SQLException {
        List<RescueRouteServlet.Resource> list = new ArrayList<>();
        String sql = "SELECT r.resource_id, r.resource_code, r.resource_type, r.location, " +
                     "r.status, r.operator_username, r.current_emergency_id, e.emergency_code " +
                     "FROM resources r " +
                     "LEFT JOIN emergencies e ON r.current_emergency_id = e.emergency_id " +
                     "ORDER BY r.resource_id ASC";

        // Fixed query without user input: simple Statement is safe and clear
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {
                list.add(mapResource(rs));
            }
        }
        return list;
    }

    /**
     * Finds a resource by its code (e.g., 'AMB-01', 'FE-01').
     */
    public RescueRouteServlet.Resource findByCode(String code) throws SQLException {
        if (code == null || code.trim().isEmpty()) {
            return null;
        }

        String sql = "SELECT r.resource_id, r.resource_code, r.resource_type, r.location, " +
                     "r.status, r.operator_username, r.current_emergency_id, e.emergency_code " +
                     "FROM resources r " +
                     "LEFT JOIN emergencies e ON r.current_emergency_id = e.emergency_id " +
                     "WHERE LOWER(r.resource_code) = LOWER(?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, code.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapResource(rs);
                }
            }
        }
        return null;
    }

    /**
     * Inserts a new resource unit into MySQL with an auto-generated resource code.
     */
    public RescueRouteServlet.Resource addResource(RescueRouteServlet.ResourceType type, String location,
                                                   String operatorUsername) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM resources WHERE resource_type = ?";
        String insertSql = "INSERT INTO resources (resource_code, resource_type, location, status, operator_username) " +
                           "VALUES (?, ?, ?, 'AVAILABLE', ?)";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                int typeCount = 1;
                try (PreparedStatement psCount = con.prepareStatement(countSql)) {
                    psCount.setString(1, type.name());
                    try (ResultSet rs = psCount.executeQuery()) {
                        if (rs.next()) {
                            typeCount = rs.getInt(1) + 1;
                        }
                    }
                }

                String prefix;
                switch (type) {
                    case AMBULANCE:   prefix = "AMB-"; break;
                    case FIRE_ENGINE: prefix = "FE-"; break;
                    case RESCUE_TEAM: prefix = "RT-"; break;
                    default:          prefix = "RES-"; break;
                }
                String code = String.format("%s%02d", prefix, typeCount);
                String cleanOperator = (operatorUsername != null && !operatorUsername.trim().isEmpty())
                        ? operatorUsername.trim() : null;

                int dbId;
                try (PreparedStatement psInsert = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    psInsert.setString(1, code);
                    psInsert.setString(2, type.name());
                    psInsert.setString(3, location.trim());
                    psInsert.setString(4, cleanOperator);
                    psInsert.executeUpdate();

                    try (ResultSet keys = psInsert.getGeneratedKeys()) {
                        if (keys.next()) {
                            dbId = keys.getInt(1);
                        } else {
                            throw new SQLException("Failed to retrieve generated resource_id.");
                        }
                    }
                }

                con.commit();

                RescueRouteServlet.Resource res = new RescueRouteServlet.Resource(code, type, location.trim(), operatorUsername);
                res.setDatabaseId(dbId);
                return res;

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
    }

    private RescueRouteServlet.Resource mapResource(ResultSet rs) throws SQLException {
        int dbId = rs.getInt("resource_id");
        String code = rs.getString("resource_code");
        String typeStr = rs.getString("resource_type");
        String location = rs.getString("location");
        String statusStr = rs.getString("status");
        String operator = rs.getString("operator_username");
        String emgCode = rs.getString("emergency_code");

        RescueRouteServlet.ResourceType type = RescueRouteServlet.ResourceType.fromString(typeStr);
        RescueRouteServlet.Resource res = new RescueRouteServlet.Resource(code, type, location, operator);
        res.setDatabaseId(dbId);

        if ("ASSIGNED".equalsIgnoreCase(statusStr)) {
            res.setStatus(RescueRouteServlet.ResourceStatus.ASSIGNED);
        } else {
            res.setStatus(RescueRouteServlet.ResourceStatus.AVAILABLE);
        }

        res.setCurrentEmergencyId(emgCode);
        return res;
    }
}
