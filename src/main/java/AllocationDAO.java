import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * AllocationDAO — Transactional Resource Allocation Engine.
 *
 * Assigns available rescue units to verified, pending emergencies
 * prioritized by severity (HIGH > MEDIUM > LOW) and matching location.
 */
public class AllocationDAO {

    public List<String> runAllocation() throws SQLException {
        List<String> logs = new ArrayList<>();

        String unverifiedSql = "SELECT COUNT(*) FROM emergencies WHERE status = 'PENDING' AND verification_status NOT IN ('VERIFIED', 'REJECTED')";
        String rejectedSql = "SELECT COUNT(*) FROM emergencies WHERE verification_status = 'REJECTED'";
        String unverifiedListSql = "SELECT emergency_code FROM emergencies WHERE status = 'PENDING' AND verification_status NOT IN ('VERIFIED', 'REJECTED')";
        String rejectedListSql = "SELECT emergency_code FROM emergencies WHERE verification_status = 'REJECTED'";

        String fetchEligibleSql = "SELECT e.emergency_id, e.emergency_code, e.emergency_type, e.location, e.severity " +
                                  "FROM emergencies e " +
                                  "WHERE e.status = 'PENDING' AND e.verification_status = 'VERIFIED' " +
                                  "FOR UPDATE";

        String fetchResourcesSql = "SELECT resource_id, resource_code, location, operator_username " +
                                   "FROM resources WHERE resource_type = ? AND status = 'AVAILABLE' " +
                                   "FOR UPDATE";

        String updateResourceSql = "UPDATE resources SET status = 'ASSIGNED', current_emergency_id = ? " +
                                   "WHERE resource_id = ? AND status = 'AVAILABLE'";

        String updateEmergencySql = "UPDATE emergencies SET status = 'ASSIGNED', assigned_resource_id = ? " +
                                    "WHERE emergency_id = ? AND status = 'PENDING'";

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false); // Start transaction

            try {
                // 1. Log unverified and rejected incidents using simple Statement (fixed queries)
                try (Statement st = con.createStatement()) {
                    try (ResultSet rs = st.executeQuery(unverifiedSql)) {
                        if (rs.next()) {
                            int unverified = rs.getInt(1);
                            if (unverified > 0) {
                                logs.add("DISPATCH POLICY: " + unverified + " pending report(s) are awaiting Admin verification. Dispatch policy strictly requires reports to be VERIFIED before resource deployment.");
                            }
                        }
                    }
                    try (ResultSet rs = st.executeQuery(rejectedSql)) {
                        if (rs.next()) {
                            int rejected = rs.getInt(1);
                            if (rejected > 0) {
                                logs.add("DISPATCH POLICY: " + rejected + " rejected report(s) excluded from dispatch pipeline.");
                            }
                        }
                    }
                    try (ResultSet rs = st.executeQuery(unverifiedListSql)) {
                        while (rs.next()) {
                            String code = rs.getString(1);
                            logs.add("ALLOCATION BLOCKED: Skipping UNVERIFIED incident [" + code + "] pending Admin verification.");
                        }
                    }
                    try (ResultSet rs = st.executeQuery(rejectedListSql)) {
                        while (rs.next()) {
                            String code = rs.getString(1);
                            logs.add("ALLOCATION PROHIBITED: Skipping REJECTED incident [" + code + "]. Prohibited from dispatch.");
                        }
                    }
                }

                // 2. Fetch verified pending emergencies (fixed query with row locking)
                List<EligibleEmergency> eligible = new ArrayList<>();
                try (Statement st = con.createStatement();
                     ResultSet rs = st.executeQuery(fetchEligibleSql)) {
                    while (rs.next()) {
                        eligible.add(new EligibleEmergency(
                                rs.getInt("emergency_id"),
                                rs.getString("emergency_code"),
                                RescueRouteServlet.EmergencyType.fromString(rs.getString("emergency_type")),
                                rs.getString("location"),
                                RescueRouteServlet.Severity.fromString(rs.getString("severity"))
                        ));
                    }
                }

                if (eligible.isEmpty()) {
                    logs.add("No verified pending emergency incidents currently ready for resource allocation.");
                    con.commit();
                    return logs;
                }

                // 3. Sort by severity: HIGH > MEDIUM > LOW
                eligible.sort((e1, e2) -> Integer.compare(
                        e2.severity.getPriorityValue(),
                        e1.severity.getPriorityValue()
                ));

                logs.add("Found " + eligible.size() + " verified pending incident(s). Prioritized by severity: HIGH > MEDIUM > LOW.");

                int assignedCount = 0;

                // 4. Match each eligible emergency with an available resource
                for (EligibleEmergency emg : eligible) {
                    RescueRouteServlet.ResourceType requiredType = mapEmergencyToResourceType(emg.type);

                    List<CandidateResource> candidates = new ArrayList<>();
                    try (PreparedStatement psRes = con.prepareStatement(fetchResourcesSql)) {
                        psRes.setString(1, requiredType.name());
                        try (ResultSet rsRes = psRes.executeQuery()) {
                            while (rsRes.next()) {
                                candidates.add(new CandidateResource(
                                        rsRes.getInt("resource_id"),
                                        rsRes.getString("resource_code"),
                                        rsRes.getString("location"),
                                        rsRes.getString("operator_username")
                                ));
                            }
                        }
                    }

                    if (!candidates.isEmpty()) {
                        CandidateResource chosen = null;

                        // Prefer a unit whose station location matches the emergency location
                        String emgLocNorm = emg.location.toLowerCase().trim();
                        for (CandidateResource c : candidates) {
                            String resLocNorm = c.location.toLowerCase().trim();
                            if (emgLocNorm.contains(resLocNorm) || resLocNorm.contains(emgLocNorm)) {
                                chosen = c;
                                logs.add("Location match preference applied: Unit [" + c.code + "] stationed at '" +
                                        c.location + "' selected for incident location '" + emg.location + "'.");
                                break;
                            }
                        }

                        if (chosen == null) {
                            chosen = candidates.get(0);
                        }

                        int resUpdated;
                        try (PreparedStatement psUpRes = con.prepareStatement(updateResourceSql)) {
                            psUpRes.setInt(1, emg.id);
                            psUpRes.setInt(2, chosen.id);
                            resUpdated = psUpRes.executeUpdate();
                        }

                        if (resUpdated > 0) {
                            int emgUpdated;
                            try (PreparedStatement psUpEmg = con.prepareStatement(updateEmergencySql)) {
                                psUpEmg.setInt(1, chosen.id);
                                psUpEmg.setInt(2, emg.id);
                                emgUpdated = psUpEmg.executeUpdate();
                            }

                            if (emgUpdated > 0) {
                                assignedCount++;
                                logs.add("DISPATCH SUCCESS: Assigned " + requiredType.getDisplayName() + " [" +
                                        chosen.code + "] (Team: " + (chosen.operator != null ? chosen.operator : "Unit Crew") +
                                        ") to " + emg.severity.getDisplayName() + "-priority " +
                                        emg.type.getDisplayName() + " incident [" + emg.code + "] at " + emg.location + ".");
                            }
                        }
                    } else {
                        logs.add("DISPATCH WAITING: No available " +
                                (requiredType != null ? requiredType.getDisplayName() : "unit") +
                                " found for " + emg.severity.getDisplayName() + "-priority " +
                                emg.type.getDisplayName() + " incident [" + emg.code + "]. Remaining PENDING.");
                    }
                }

                con.commit();
                logs.add("Allocation engine cycle completed: " + assignedCount + " resource(s) successfully dispatched.");

            } catch (SQLException e) {
                con.rollback();
                throw e;
            } finally {
                con.setAutoCommit(true);
            }
        }

        return logs;
    }

    private RescueRouteServlet.ResourceType mapEmergencyToResourceType(RescueRouteServlet.EmergencyType type) {
        if (type == null) return RescueRouteServlet.ResourceType.RESCUE_TEAM;
        switch (type) {
            case MEDICAL:  return RescueRouteServlet.ResourceType.AMBULANCE;
            case FIRE:     return RescueRouteServlet.ResourceType.FIRE_ENGINE;
            case ACCIDENT:
            case FLOOD:
            default:
                return RescueRouteServlet.ResourceType.RESCUE_TEAM;
        }
    }

    private static class EligibleEmergency {
        final int id;
        final String code;
        final RescueRouteServlet.EmergencyType type;
        final String location;
        final RescueRouteServlet.Severity severity;

        EligibleEmergency(int id, String code, RescueRouteServlet.EmergencyType type, String location, RescueRouteServlet.Severity severity) {
            this.id = id;
            this.code = code;
            this.type = type;
            this.location = location;
            this.severity = severity;
        }
    }

    private static class CandidateResource {
        final int id;
        final String code;
        final String location;
        final String operator;

        CandidateResource(int id, String code, String location, String operator) {
            this.id = id;
            this.code = code;
            this.location = location;
            this.operator = operator;
        }
    }
}
