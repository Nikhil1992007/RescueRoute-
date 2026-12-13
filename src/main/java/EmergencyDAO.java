import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * EmergencyDAO — Handles all MySQL database operations for the emergencies table.
 */
public class EmergencyDAO {

    private static final String SELECT_EMERGENCY_SQL =
            "SELECT e.emergency_id, e.emergency_code, e.citizen_id, e.emergency_type, " +
            "e.location, e.severity, e.people_affected, e.description, e.status, " +
            "e.verification_status, e.preliminary_warning, e.verification_note, " +
            "e.verified_by, e.verified_at, e.assigned_resource_id, e.created_at, " +
            "u.username AS citizen_username, u.user_code AS citizen_code, " +
            "v.username AS verifier_username, " +
            "r.resource_code, r.resource_type, r.operator_username " +
            "FROM emergencies e " +
            "JOIN users u ON e.citizen_id = u.user_id " +
            "LEFT JOIN users v ON e.verified_by = v.user_id " +
            "LEFT JOIN resources r ON e.assigned_resource_id = r.resource_id ";

    /**
     * Retrieves all emergencies (for Admin view).
     */
    public List<RescueRouteServlet.EmergencyRequest> getAllEmergencies() throws SQLException {
        List<RescueRouteServlet.EmergencyRequest> list = new ArrayList<>();
        String sql = SELECT_EMERGENCY_SQL + "WHERE 1=1 ORDER BY e.emergency_id DESC";

        // Fixed query without user input: use simple Statement
        try (Connection con = DBConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {
                list.add(mapEmergency(rs));
            }
        }
        return list;
    }

    /**
     * Retrieves emergencies reported by a specific citizen.
     */
    public List<RescueRouteServlet.EmergencyRequest> getEmergenciesForCitizen(String citizenUsername) throws SQLException {
        if (citizenUsername == null) {
            return Collections.emptyList();
        }

        List<RescueRouteServlet.EmergencyRequest> list = new ArrayList<>();
        String sql = SELECT_EMERGENCY_SQL + "WHERE LOWER(u.username) = LOWER(?) ORDER BY e.emergency_id DESC";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, citizenUsername.trim());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapEmergency(rs));
                }
            }
        }
        return list;
    }

    /**
     * Retrieves emergencies assigned to a specific rescue team member or unit code.
     */
    public List<RescueRouteServlet.EmergencyRequest> getEmergenciesForRescueTeam(String teamUsername, String unitCode) throws SQLException {
        boolean hasTeam = teamUsername != null && !teamUsername.trim().isEmpty();
        boolean hasUnit = unitCode != null && !unitCode.trim().isEmpty();

        if (!hasTeam && !hasUnit) {
            return Collections.emptyList();
        }

        String sql;
        if (hasTeam && hasUnit) {
            sql = SELECT_EMERGENCY_SQL +
                  "WHERE (LOWER(r.operator_username) = LOWER(?) OR LOWER(r.resource_code) = LOWER(?)) " +
                  "ORDER BY e.emergency_id DESC";
        } else if (hasTeam) {
            sql = SELECT_EMERGENCY_SQL +
                  "WHERE (LOWER(r.operator_username) = LOWER(?)) ORDER BY e.emergency_id DESC";
        } else {
            sql = SELECT_EMERGENCY_SQL +
                  "WHERE (LOWER(r.resource_code) = LOWER(?)) ORDER BY e.emergency_id DESC";
        }

        List<RescueRouteServlet.EmergencyRequest> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            if (hasTeam && hasUnit) {
                ps.setString(1, teamUsername.trim());
                ps.setString(2, unitCode.trim());
            } else if (hasTeam) {
                ps.setString(1, teamUsername.trim());
            } else {
                ps.setString(1, unitCode.trim());
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapEmergency(rs));
                }
            }
        }
        return list;
    }

    /**
     * Finds a single emergency by its code (e.g. 'EMG-101') or numeric ID.
     */
    public RescueRouteServlet.EmergencyRequest findByCode(String code) throws SQLException {
        if (code == null || code.trim().isEmpty()) {
            return null;
        }

        String sql = SELECT_EMERGENCY_SQL +
                     "WHERE (LOWER(e.emergency_code) = LOWER(?) OR CAST(e.emergency_id AS CHAR) = ?)";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {

            ps.setString(1, code.trim());
            ps.setString(2, code.trim());

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapEmergency(rs);
                }
            }
        }
        return null;
    }

    /**
     * Registers a new emergency report in MySQL with preliminary automated warnings.
     */
    public RescueRouteServlet.EmergencyRequest registerEmergency(
            RescueRouteServlet.EmergencyType type, String location,
            RescueRouteServlet.Severity severity, int peopleAffected,
            String description, RescueRouteServlet.User reporter)
            throws SQLException, RescueRouteServlet.RescueRouteException {

        if (type == null) throw new RescueRouteServlet.RescueRouteException("Please select a valid emergency type.");
        if (location == null || location.trim().isEmpty()) throw new RescueRouteServlet.RescueRouteException("Emergency location is required.");
        if (severity == null) throw new RescueRouteServlet.RescueRouteException("Please select a valid severity level.");
        if (peopleAffected < 1) throw new RescueRouteServlet.RescueRouteException("People affected must be a positive number.");
        if (reporter == null || (!reporter.isCitizen() && !reporter.isAdmin())) {
            throw new RescueRouteServlet.RescueRouteException("Access Denied: Only Citizens or Admins can submit emergency reports.");
        }

        // Run automated preliminary warning checks
        List<String> warnings = performPreliminaryChecks(type, location.trim(), severity, peopleAffected, description);
        String warningStr = warnings.isEmpty() ? null : String.join(" | ", warnings);
        String trimmedDesc = (description != null && !description.trim().isEmpty()) ? description.trim() : null;

        String insertSql = "INSERT INTO emergencies (emergency_code, citizen_id, emergency_type, location, " +
                           "severity, people_affected, description, status, verification_status, preliminary_warning) " +
                           "VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', 'PENDING_VERIFICATION', ?)";
        String updateCodeSql = "UPDATE emergencies SET emergency_code = ? WHERE emergency_id = ?";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                String tempCode = "TMP-" + (System.currentTimeMillis() % 1000000000L);
                int generatedId;

                try (PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, tempCode);
                    ps.setInt(2, reporter.getDatabaseId());
                    ps.setString(3, type.name());
                    ps.setString(4, location.trim());
                    ps.setString(5, severity.name());
                    ps.setInt(6, peopleAffected);
                    ps.setString(7, trimmedDesc);
                    ps.setString(8, warningStr);
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (keys.next()) {
                            generatedId = keys.getInt(1);
                        } else {
                            throw new SQLException("Failed to obtain generated emergency_id.");
                        }
                    }
                }

                // Format code as EMG-(100 + id), e.g. EMG-105
                String finalCode = "EMG-" + (100 + generatedId);
                try (PreparedStatement psUpdate = con.prepareStatement(updateCodeSql)) {
                    psUpdate.setString(1, finalCode);
                    psUpdate.setInt(2, generatedId);
                    psUpdate.executeUpdate();
                }

                con.commit();

                RescueRouteServlet.EmergencyRequest req = new RescueRouteServlet.EmergencyRequest(
                        finalCode, type, location.trim(), severity, peopleAffected, trimmedDesc,
                        reporter.getUsername(), reporter.getUserId(),
                        RescueRouteServlet.VerificationStatus.PENDING_VERIFICATION, warningStr
                );
                req.setDatabaseId(generatedId);
                return req;

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }
    }

    /**
     * Checks for possible duplicates, high casualty count, high severity, or brief description.
     */
    private List<String> performPreliminaryChecks(RescueRouteServlet.EmergencyType type, String location,
                                                  RescueRouteServlet.Severity severity, int peopleAffected,
                                                  String description) {
        List<String> warnings = new ArrayList<>();
        String normLoc = location.toLowerCase();

        String dupSql = "SELECT e.emergency_code, e.emergency_type, e.location, u.username, e.created_at " +
                        "FROM emergencies e " +
                        "JOIN users u ON e.citizen_id = u.user_id " +
                        "WHERE e.emergency_type = ? AND e.status != 'COMPLETED' " +
                        "ORDER BY e.emergency_id DESC LIMIT 5";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(dupSql)) {

            ps.setString(1, type.name());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String existingLoc = rs.getString("location").toLowerCase();
                    if (normLoc.equals(existingLoc) || normLoc.contains(existingLoc) || existingLoc.contains(normLoc)) {
                        String timeStr = "";
                        Timestamp ts = rs.getTimestamp("created_at");
                        if (ts != null) {
                            timeStr = " at " + DBConnection.formatIst(ts, "HH:mm:ss");
                        }
                        warnings.add("⚠️ Possible Duplicate: Matches incident [" + rs.getString("emergency_code") + "] (" +
                                type.getDisplayName() + " at " + rs.getString("location") + ") reported by @" +
                                rs.getString("username") + timeStr + ".");
                        break;
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("[EmergencyDAO] Preliminary duplicate check warning: " + e.getMessage());
        }

        if (peopleAffected >= 15) {
            warnings.add("⚠️ High Impact: " + peopleAffected + " individuals affected requires immediate triage.");
        }

        if (severity == RescueRouteServlet.Severity.HIGH) {
            warnings.add("🚨 URGENT: High-severity emergency requires expedited verification review.");
        }

        String trimmedDesc = (description != null && !description.trim().isEmpty()) ? description.trim() : null;
        if (trimmedDesc == null) {
            warnings.add("⚠️ Incomplete Details: No citizen narrative description provided.");
        } else if (trimmedDesc.length() < 10) {
            warnings.add("⚠️ Suspicious/Brief Details: Incident description is very short (\"" + trimmedDesc + "\").");
        }

        return warnings;
    }

    /**
     * Updates an emergency's verification status (Under Verification, Verified, or Rejected).
     */
    public void verifyEmergencyReport(String emergencyCode, String actionType, String note,
                                      RescueRouteServlet.User adminUser)
            throws SQLException, RescueRouteServlet.RescueRouteException {

        if (adminUser == null || !adminUser.isAdmin()) {
            throw new RescueRouteServlet.RescueRouteException("Access Denied: Only Administrators can verify or reject emergency reports.");
        }
        if (emergencyCode == null || emergencyCode.trim().isEmpty()) {
            throw new RescueRouteServlet.RescueRouteException("Emergency ID is required.");
        }

        RescueRouteServlet.EmergencyRequest target = findByCode(emergencyCode);
        if (target == null) {
            throw new RescueRouteServlet.RescueRouteException("Emergency incident [" + emergencyCode + "] was not found.");
        }

        String trimmedNote = (note != null && !note.trim().isEmpty()) ? note.trim() : null;
        RescueRouteServlet.VerificationStatus newStatus;

        if ("under_verification".equalsIgnoreCase(actionType) || "mark_under_verification".equalsIgnoreCase(actionType)) {
            if (target.getVerificationStatus() != RescueRouteServlet.VerificationStatus.PENDING_VERIFICATION) {
                throw new RescueRouteServlet.RescueRouteException("Invalid Transition: Incident [" + emergencyCode +
                        "] cannot be marked under verification because its current status is " +
                        target.getVerificationStatus().getDisplayName() + ".");
            }
            newStatus = RescueRouteServlet.VerificationStatus.UNDER_VERIFICATION;
            if (trimmedNote == null) trimmedNote = "Incident placed under dispatcher investigation.";

        } else if ("verify".equalsIgnoreCase(actionType) || "verified".equalsIgnoreCase(actionType)) {
            if (target.getVerificationStatus() == RescueRouteServlet.VerificationStatus.REJECTED) {
                throw new RescueRouteServlet.RescueRouteException("Invalid Transition: Cannot verify an already Rejected report.");
            }
            if (target.getVerificationStatus() == RescueRouteServlet.VerificationStatus.VERIFIED) {
                throw new RescueRouteServlet.RescueRouteException("Incident [" + emergencyCode + "] is already Verified.");
            }
            newStatus = RescueRouteServlet.VerificationStatus.VERIFIED;
            if (trimmedNote == null) trimmedNote = "Verified by Admin dispatcher.";

        } else if ("reject".equalsIgnoreCase(actionType) || "rejected".equalsIgnoreCase(actionType)) {
            if (target.isAssigned() || target.isCompleted()) {
                throw new RescueRouteServlet.RescueRouteException("Invalid Transition: Cannot reject an incident that has already been dispatched or completed.");
            }
            if (target.getVerificationStatus() == RescueRouteServlet.VerificationStatus.REJECTED) {
                throw new RescueRouteServlet.RescueRouteException("Incident [" + emergencyCode + "] is already Rejected.");
            }
            newStatus = RescueRouteServlet.VerificationStatus.REJECTED;
            if (trimmedNote == null) trimmedNote = "Rejected: False alarm or invalid incident.";

        } else {
            throw new RescueRouteServlet.RescueRouteException("Unknown verification action requested: " + actionType);
        }

        String updateSql = "UPDATE emergencies SET verification_status = ?, verification_note = ?, " +
                           "verified_by = ?, verified_at = NOW() WHERE emergency_id = ?";

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(updateSql)) {

            ps.setString(1, newStatus.name());
            ps.setString(2, trimmedNote);
            ps.setInt(3, adminUser.getDatabaseId());
            ps.setInt(4, target.getDatabaseId());
            ps.executeUpdate();
        }
    }

    /**
     * Marks an assigned emergency as COMPLETED and releases its resource back to AVAILABLE in a transaction.
     */
    public void completeEmergency(String emergencyCode, RescueRouteServlet.User caller)
            throws SQLException, RescueRouteServlet.RescueRouteException {

        if (emergencyCode == null || emergencyCode.trim().isEmpty()) {
            throw new RescueRouteServlet.RescueRouteException("Emergency incident ID is required.");
        }

        RescueRouteServlet.EmergencyRequest target = findByCode(emergencyCode);
        if (target == null) {
            throw new RescueRouteServlet.RescueRouteException("Incident [" + emergencyCode + "] was not found.");
        }

        if (!target.isAssigned()) {
            throw new RescueRouteServlet.RescueRouteException("Cannot complete incident [" + emergencyCode + "]: incident must be currently Assigned.");
        }

        if (caller.isRescueTeam()) {
            boolean isAssignedToUser = target.getAssignedTeam() != null &&
                    target.getAssignedTeam().equalsIgnoreCase(caller.getUsername());
            boolean isAssignedToUnit = caller.getAssignedUnitId() != null &&
                    caller.getAssignedUnitId().equalsIgnoreCase(target.getAssignedResourceId());

            if (!isAssignedToUser && !isAssignedToUnit) {
                throw new RescueRouteServlet.RescueRouteException("Permission Denied: Incident [" + emergencyCode +
                        "] is not assigned to your rescue unit (" + caller.getUsername() + ").");
            }
        } else if (!caller.isAdmin()) {
            throw new RescueRouteServlet.RescueRouteException("Permission Denied: Only assigned Rescue Teams or Admins can mark incidents as Completed.");
        }

        String updateEmgSql = "UPDATE emergencies SET status = 'COMPLETED' WHERE emergency_id = ? AND status = 'ASSIGNED'";
        String releaseResSql = "UPDATE resources SET status = 'AVAILABLE', current_emergency_id = NULL WHERE resource_id = ?";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                int emgRows;
                try (PreparedStatement psEmg = con.prepareStatement(updateEmgSql)) {
                    psEmg.setInt(1, target.getDatabaseId());
                    emgRows = psEmg.executeUpdate();
                }

                if (emgRows == 0) {
                    throw new RescueRouteServlet.RescueRouteException("Incident completion failed: incident [" + emergencyCode + "] was already modified.");
                }

                if (target.getAssignedResourceDbId() > 0) {
                    try (PreparedStatement psRes = con.prepareStatement(releaseResSql)) {
                        psRes.setInt(1, target.getAssignedResourceDbId());
                        psRes.executeUpdate();
                    }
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

    private RescueRouteServlet.EmergencyRequest mapEmergency(ResultSet rs) throws SQLException {
        int dbId = rs.getInt("emergency_id");
        String code = rs.getString("emergency_code");
        String typeStr = rs.getString("emergency_type");
        String location = rs.getString("location");
        String severityStr = rs.getString("severity");
        int people = rs.getInt("people_affected");
        String desc = rs.getString("description");
        String statusStr = rs.getString("status");
        String verifStr = rs.getString("verification_status");
        String warning = rs.getString("preliminary_warning");
        String note = rs.getString("verification_note");
        String verifierName = rs.getString("verifier_username");
        Timestamp verifiedAt = rs.getTimestamp("verified_at");
        int resId = rs.getInt("assigned_resource_id");
        String resCode = rs.getString("resource_code");
        String resTypeStr = rs.getString("resource_type");
        String operator = rs.getString("operator_username");
        String citizenUser = rs.getString("citizen_username");
        String citizenCode = rs.getString("citizen_code");
        Timestamp createdAt = rs.getTimestamp("created_at");

        RescueRouteServlet.EmergencyType type = RescueRouteServlet.EmergencyType.fromString(typeStr);
        RescueRouteServlet.Severity severity = RescueRouteServlet.Severity.fromString(severityStr);
        RescueRouteServlet.VerificationStatus verifStatus = RescueRouteServlet.VerificationStatus.fromString(verifStr);

        RescueRouteServlet.EmergencyRequest req = new RescueRouteServlet.EmergencyRequest(
                code, type, location, severity, people, desc, citizenUser, citizenCode, verifStatus, warning
        );
        req.setDatabaseId(dbId);
        req.setAssignedResourceDbId(resId);

        if ("ASSIGNED".equalsIgnoreCase(statusStr)) {
            req.setStatus(RescueRouteServlet.EmergencyStatus.ASSIGNED);
        } else if ("COMPLETED".equalsIgnoreCase(statusStr)) {
            req.setStatus(RescueRouteServlet.EmergencyStatus.COMPLETED);
        } else {
            req.setStatus(RescueRouteServlet.EmergencyStatus.PENDING);
        }

        req.setVerificationNote(note);
        req.setVerifiedBy(verifierName);
        if (verifiedAt != null) {
            req.setVerifiedAt(DBConnection.formatIst(verifiedAt, "yyyy-MM-dd HH:mm:ss"));
        }
        if (createdAt != null) {
            req.setReportedAt(DBConnection.formatIst(createdAt, "HH:mm:ss"));
        }

        if (resCode != null) {
            req.setAssignedResourceId(resCode);
            String displayName = (resTypeStr != null) ? resTypeStr : "Unit";
            req.setAssignedResourceName(displayName + " (" + resCode + ")");
            req.setAssignedTeam(operator);
        }

        return req;
    }
}
