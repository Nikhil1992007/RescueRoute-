import java.sql.*;
import java.util.*;

/**
 * UserDAO — Handles all MySQL database operations for the users table.
 */
public class UserDAO {

    /**
     * Finds a user by username or email address.
     */
    public RescueRouteServlet.User findByIdentifier(String identifier) throws SQLException {
        if (identifier == null || identifier.trim().isEmpty()) {
            return null;
        }

        String sql = "SELECT u.user_id, u.user_code, u.full_name, u.username, u.email, " +
                     "u.aadhaar_number, u.password_hash, u.role, u.account_status, " +
                     "u.assigned_resource_id, u.created_at, r.resource_code AS assigned_unit_code " +
                     "FROM users u " +
                     "LEFT JOIN resources r ON u.assigned_resource_id = r.resource_id " +
                     "WHERE LOWER(u.username) = LOWER(?) OR LOWER(u.email) = LOWER(?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, identifier.trim());
            ps.setString(2, identifier.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapUser(rs);
                }
            }
        }
        return null;
    }

    /**
     * Finds a user by username.
     */
    public RescueRouteServlet.User findByUsername(String username) throws SQLException {
        return findByIdentifier(username);
    }

    /**
     * Checks if a username already exists in the users table.
     */
    public boolean usernameExists(String username) throws SQLException {
        if (username == null) {
            return false;
        }

        String sql = "SELECT 1 FROM users WHERE LOWER(username) = LOWER(?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, username.trim());

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Checks if an email already exists in the users table.
     */
    public boolean emailExists(String email) throws SQLException {
        if (email == null) {
            return false;
        }

        String sql = "SELECT 1 FROM users WHERE LOWER(email) = LOWER(?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, email.trim());

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Inserts a new user into MySQL and assigns a formatted user_code (e.g. CIT-101, RT-201).
     */
    public RescueRouteServlet.User createUser(String fullName, String username, String email,
                                              String maskedAadhaar, String passwordHash,
                                              RescueRouteServlet.UserRole role, boolean isActive) throws SQLException {
        String insertSql = "INSERT INTO users (user_code, full_name, username, email, aadhaar_number, " +
                           "password_hash, role, account_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        String updateCodeSql = "UPDATE users SET user_code = ? WHERE user_id = ?";

        String roleStr = (role != null) ? role.name() : "CITIZEN";
        String statusStr = isActive ? "ACTIVE" : "PENDING_APPROVAL";
        String prefix = (role == RescueRouteServlet.UserRole.CITIZEN) ? "CIT-" : "RT-";
        String tempCode = prefix + (System.currentTimeMillis() % 1000000000L);

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                int generatedId;

                try (PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, tempCode);
                    ps.setString(2, fullName.trim());
                    ps.setString(3, username.trim().toLowerCase());
                    ps.setString(4, email.trim().toLowerCase());
                    ps.setString(5, maskedAadhaar);
                    ps.setString(6, passwordHash);
                    ps.setString(7, roleStr);
                    ps.setString(8, statusStr);
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            generatedId = keys.getInt(1);
                        } else {
                            throw new SQLException("Creating user failed, no ID obtained.");
                        }
                    }
                }

                // Update user_code using the generated database ID
                String finalCode = prefix + (100 + generatedId);
                try (PreparedStatement psUpdate = con.prepareStatement(updateCodeSql)) {
                    psUpdate.setString(1, finalCode);
                    psUpdate.setInt(2, generatedId);
                    psUpdate.executeUpdate();
                }

                con.commit(); // Save both insert and update

                RescueRouteServlet.User u = new RescueRouteServlet.User(
                        finalCode, username.trim().toLowerCase(), email.trim().toLowerCase(),
                        passwordHash, role, fullName.trim(), maskedAadhaar, null, isActive
                );
                u.setDatabaseId(generatedId);
                return u;

            } catch (SQLException e) {
                con.rollback(); // Undo changes on error
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
    }

    /**
     * Approves a pending Rescue Team account and links it to a resource unit in a transaction.
     */
    public void approveRescueTeam(String username, String unitCode) throws SQLException, RescueRouteServlet.RescueRouteException {
        String findUnitSql = "SELECT resource_id, resource_code FROM resources WHERE LOWER(resource_code) = LOWER(?)";
        String updateUserSql = "UPDATE users SET account_status = 'ACTIVE', assigned_resource_id = ? " +
                               "WHERE LOWER(username) = LOWER(?) AND role = 'RESCUE_TEAM'";
        String updateResourceSql = "UPDATE resources SET operator_username = ? WHERE resource_id = ?";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                int resourceId = -1;
                try (PreparedStatement psUnit = con.prepareStatement(findUnitSql)) {
                    psUnit.setString(1, unitCode.trim());
                    try (ResultSet rs = psUnit.executeQuery()) {
                        if (rs.next()) {
                            resourceId = rs.getInt("resource_id");
                        }
                    }
                }

                if (resourceId == -1) {
                    throw new RescueRouteServlet.RescueRouteException("Resource unit [" + unitCode + "] does not exist in fleet.");
                }

                int userUpdated;
                try (PreparedStatement psUser = con.prepareStatement(updateUserSql)) {
                    psUser.setInt(1, resourceId);
                    psUser.setString(2, username.trim().toLowerCase());
                    userUpdated = psUser.executeUpdate();
                }

                if (userUpdated == 0) {
                    throw new RescueRouteServlet.RescueRouteException("Rescue team account [" + username + "] was not found or is not a Rescue Team.");
                }

                try (PreparedStatement psRes = con.prepareStatement(updateResourceSql)) {
                    psRes.setString(1, username.trim().toLowerCase());
                    psRes.setInt(2, resourceId);
                    psRes.executeUpdate();
                }

                con.commit();

            } catch (SQLException | RescueRouteServlet.RescueRouteException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
    }

    /**
     * Retrieves all Rescue Team accounts waiting for Admin approval.
     */
    public List<RescueRouteServlet.User> getPendingRescueTeams() throws SQLException {
        List<RescueRouteServlet.User> list = new ArrayList<>();
        String sql = "SELECT u.user_id, u.user_code, u.full_name, u.username, u.email, " +
                     "u.aadhaar_number, u.password_hash, u.role, u.account_status, " +
                     "u.assigned_resource_id, u.created_at, r.resource_code AS assigned_unit_code " +
                     "FROM users u " +
                     "LEFT JOIN resources r ON u.assigned_resource_id = r.resource_id " +
                     "WHERE u.role = 'RESCUE_TEAM' AND u.account_status = 'PENDING_APPROVAL' " +
                     "ORDER BY u.created_at ASC";

        // Fixed query without user input: simple Statement is safe and clear
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {
                list.add(mapUser(rs));
            }
        }
        return list;
    }

    private RescueRouteServlet.User mapUser(ResultSet rs) throws SQLException {
        int dbId = rs.getInt("user_id");
        String code = rs.getString("user_code");
        String fullName = rs.getString("full_name");
        String username = rs.getString("username");
        String email = rs.getString("email");
        String aadhaar = rs.getString("aadhaar_number");
        String passwordHash = rs.getString("password_hash");
        String roleStr = rs.getString("role");
        String statusStr = rs.getString("account_status");
        String assignedUnit = rs.getString("assigned_unit_code");
        Timestamp createdAt = rs.getTimestamp("created_at");

        RescueRouteServlet.UserRole role = RescueRouteServlet.UserRole.fromString(roleStr);
        boolean active = "ACTIVE".equalsIgnoreCase(statusStr);

        RescueRouteServlet.User u = new RescueRouteServlet.User(
                code, username, email, passwordHash, role, fullName, aadhaar, assignedUnit, active
        );
        u.setDatabaseId(dbId);
        if (createdAt != null) {
            u.setRegisteredAt(DBConnection.formatIst(createdAt, "MMM dd, HH:mm"));
        }
        return u;
    }
}
