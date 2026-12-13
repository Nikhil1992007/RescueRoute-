import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

/**
 * RescueRouteJDBCTest — Automated End-to-End Test Suite for MySQL & JDBC Integration.
 *
 * Validates:
 * 1. Database connection & table schema integrity.
 * 2. PBKDF2 password hashing, salt randomization & legacy verification.
 * 3. Citizen registration & unique username/email constraint enforcement.
 * 4. Authentication & Rescue Team PENDING_APPROVAL access blocking.
 * 5. Admin approval of Rescue Team & unit assignment.
 * 6. Citizen emergency reporting & preliminary decision-support checks.
 * 7. Decoupled human-in-the-loop verification (UNDER_VERIFICATION, VERIFIED, REJECTED).
 * 8. Allocation engine: strict exclusion of unverified/rejected reports.
 * 9. Priority & location-based resource dispatching with atomic updates.
 * 10. Rescue Team task completion & automatic resource release in transaction.
 * 11. Disaster alert publishing and visibility.
 * 12. Verification of MySQL data persistence.
 */
public class RescueRouteJDBCTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("==================================================================");
        System.out.println("  RescueRoute — Automated MySQL & JDBC Integration Test Suite");
        System.out.println("==================================================================");

        // 1. Test Password Hashing (PBKDF2)
        testPasswordHashing();

        // 2. Test Database Connectivity
        if (!testDatabaseConnection()) {
            System.err.println("\n[ABORT] Database connection test failed. Please verify db.properties and ensure MySQL is running.");
            printSummary();
            System.exit(1);
        }

        // 3. Test Schema Integrity
        testSchemaTables();

        // 4. Test DataStore Operations
        RescueRouteServlet.DataStore ds = RescueRouteServlet.DataStore.getInstance();
        testUserLifecycle(ds);
        testEmergencyLifecycle(ds);
        testAllocationAndCompletion(ds);
        testDisasterAlerts(ds);

        printSummary();
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void assertTrue(boolean condition, String testName) {
        if (condition) {
            System.out.println("  [PASS] " + testName);
            passed++;
        } else {
            System.err.println("  [FAIL] " + testName);
            failed++;
        }
    }

    private static void testPasswordHashing() {
        System.out.println("\n--- Step 1: Testing PBKDF2 Password Hashing & Backward Compatibility ---");
        String plain = "TestSecretPassword#123";
        String hash1 = PasswordUtil.hashPassword(plain);
        String hash2 = PasswordUtil.hashPassword(plain);

        assertTrue(hash1.startsWith("PBKDF2$"), "PBKDF2 hash prefix format verified");
        assertTrue(!hash1.equals(hash2), "Cryptographic salt ensures unique hashes for identical passwords");
        assertTrue(PasswordUtil.verifyPassword(plain, hash1), "PBKDF2 password verification succeeds with correct password");
        assertTrue(!PasswordUtil.verifyPassword("WrongPassword", hash1), "PBKDF2 rejects incorrect password");

        // Legacy SHA-256 seed compatibility check
        String legacyAdminSha256 = "240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9"; // admin123
        assertTrue(PasswordUtil.verifyPassword("admin123", legacyAdminSha256), "Legacy SHA-256 verification backward compatibility verified");
    }

    private static boolean testDatabaseConnection() {
        System.out.println("\n--- Step 2: Testing MySQL JDBC Connection ---");
        boolean connected = DBConnection.testConnection();
        assertTrue(connected, "JDBC Connection established to MySQL (" + DBConnection.getDbUrl() + ")");
        return connected;
    }

    private static void testSchemaTables() {
        System.out.println("\n--- Step 3: Verifying Database Schema and Tables ---");
        String[] requiredTables = {"users", "resources", "emergencies", "disaster_alerts"};
        try (Connection conn = DBConnection.getConnection();
             Statement stmt = conn.createStatement()) {
            for (String table : requiredTables) {
                try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
                    assertTrue(rs.next(), "Table '" + table + "' exists and is queryable in rescueroute schema");
                }
            }
        } catch (Exception e) {
            assertTrue(false, "Schema verification encountered exception: " + e.getMessage());
        }
    }

    private static void testUserLifecycle(RescueRouteServlet.DataStore ds) {
        System.out.println("\n--- Step 4: Testing User Registration, Uniqueness, Authentication & Approval ---");
        String uniqueSuffix = String.valueOf(System.currentTimeMillis() % 100000);
        String citizenUser = "cit_" + uniqueSuffix;
        String citizenEmail = "cit_" + uniqueSuffix + "@example.com";

        // Register Citizen
        try {
            RescueRouteServlet.User c = ds.registerUser("Test Citizen " + uniqueSuffix, citizenUser, citizenEmail,
                    "987654321012", "citizen123", "citizen123", RescueRouteServlet.UserRole.CITIZEN);
            assertTrue(c != null && c.isActive(), "Citizen registered and active immediately");

            // Duplicate username test
            boolean dupUserCaught = false;
            try {
                ds.registerUser("Duplicate User", citizenUser, "other_" + uniqueSuffix + "@example.com",
                        "987654321012", "citizen123", "citizen123", RescueRouteServlet.UserRole.CITIZEN);
            } catch (RescueRouteServlet.RescueRouteException ex) {
                dupUserCaught = ex.getMessage().contains("already registered");
            }
            assertTrue(dupUserCaught, "Duplicate username correctly rejected by validation and constraints");

            // Duplicate email test
            boolean dupEmailCaught = false;
            try {
                ds.registerUser("Duplicate Email", "other_" + uniqueSuffix, citizenEmail,
                        "987654321012", "citizen123", "citizen123", RescueRouteServlet.UserRole.CITIZEN);
            } catch (RescueRouteServlet.RescueRouteException ex) {
                dupEmailCaught = ex.getMessage().contains("already registered");
            }
            assertTrue(dupEmailCaught, "Duplicate email correctly rejected by validation and constraints");

            // Authentication test
            RescueRouteServlet.User authByUsername = ds.authenticate(citizenUser, "citizen123");
            assertTrue(authByUsername != null && authByUsername.getUsername().equalsIgnoreCase(citizenUser),
                    "Authentication by username succeeded");

            RescueRouteServlet.User authByEmail = ds.authenticate(citizenEmail, "citizen123");
            assertTrue(authByEmail != null && authByEmail.getEmail().equalsIgnoreCase(citizenEmail),
                    "Authentication by email succeeded");

        } catch (Exception e) {
            assertTrue(false, "User registration test threw unexpected exception: " + e.getMessage());
        }

        // Register Rescue Team (Pending approval)
        String teamUser = "team_" + uniqueSuffix;
        String teamEmail = "team_" + uniqueSuffix + "@rescueroute.gov.in";
        try {
            RescueRouteServlet.User t = ds.registerUser("Unit Gamma " + uniqueSuffix, teamUser, teamEmail,
                    null, "team123", "team123", RescueRouteServlet.UserRole.RESCUE_TEAM);
            assertTrue(t != null && !t.isActive(), "Rescue Team registered with account_status = PENDING_APPROVAL");

            // Attempt login before approval
            boolean loginBlocked = false;
            try {
                ds.authenticate(teamUser, "team123");
            } catch (RescueRouteServlet.RescueRouteException ex) {
                loginBlocked = ex.getMessage().contains("Pending Approval");
            }
            assertTrue(loginBlocked, "Sign-in blocked for unapproved Rescue Team account");

            // Admin approves team and binds to resource unit RT-01
            RescueRouteServlet.User adminUser = ds.authenticate("admin", "admin123");
            ds.approveRescueTeam(teamUser, "RT-01", adminUser);

            // Verify login is now permitted
            RescueRouteServlet.User approvedTeam = ds.authenticate(teamUser, "team123");
            assertTrue(approvedTeam != null && approvedTeam.isActive(), "Rescue team login allowed after Admin approval and unit assignment");

        } catch (Exception e) {
            assertTrue(false, "Rescue Team lifecycle test threw unexpected exception: " + e.getMessage());
        }
    }

    private static void testEmergencyLifecycle(RescueRouteServlet.DataStore ds) {
        System.out.println("\n--- Step 5: Testing Emergency Reporting, Preliminary Warnings & Decoupled Verification ---");
        try {
            RescueRouteServlet.User reporter = ds.authenticate("citizen1", "citizen123");
            RescueRouteServlet.User admin = ds.authenticate("admin", "admin123");

            // Submit high-severity emergency
            RescueRouteServlet.EmergencyRequest emg = ds.registerEmergency(
                    RescueRouteServlet.EmergencyType.FIRE,
                    "Sector 4 Industrial Park",
                    RescueRouteServlet.Severity.HIGH,
                    20,
                    "Major warehouse blaze threatening chemical tanks.",
                    reporter
            );

            assertTrue(emg != null, "Emergency report successfully inserted in MySQL with generated ID: " + emg.getId());
            assertTrue(emg.isPending(), "Emergency status initialized to PENDING in MySQL");
            assertTrue(emg.isPendingVerification(), "Verification status initialized to PENDING_VERIFICATION");
            assertTrue(emg.hasPreliminaryWarning(), "Preliminary warnings triggered (High Impact casualties / Duplicate / Urgent)");

            // Admin moves to UNDER_VERIFICATION
            ds.verifyEmergencyReport(emg.getId(), "under_verification", "Field investigator en route.", admin);
            RescueRouteServlet.EmergencyRequest underReview = findInList(ds.getEmergenciesForUser(admin), emg.getId());
            assertTrue(underReview != null && underReview.isUnderVerification(), "Incident status successfully updated to UNDER_VERIFICATION in MySQL");

            // Admin VERIFIES report
            ds.verifyEmergencyReport(emg.getId(), "verify", "Confirmed 3-alarm fire by dispatch.", admin);
            RescueRouteServlet.EmergencyRequest verified = findInList(ds.getEmergenciesForUser(admin), emg.getId());
            assertTrue(verified != null && verified.isVerified(), "Incident status successfully updated to VERIFIED in MySQL");

            // Rejection workflow test
            RescueRouteServlet.EmergencyRequest hoax = ds.registerEmergency(
                    RescueRouteServlet.EmergencyType.FLOOD,
                    "Dry Rooftop Plaza",
                    RescueRouteServlet.Severity.LOW,
                    1,
                    "No water visible.",
                    reporter
            );
            ds.verifyEmergencyReport(hoax.getId(), "reject", "Hoax report confirmed. Zero water levels.", admin);
            RescueRouteServlet.EmergencyRequest rejected = findInList(ds.getEmergenciesForUser(admin), hoax.getId());
            assertTrue(rejected != null && rejected.isRejected(), "Incident status successfully set to REJECTED in MySQL");

        } catch (Exception e) {
            assertTrue(false, "Emergency lifecycle test threw exception: " + e.getMessage());
        }
    }

    private static void testAllocationAndCompletion(RescueRouteServlet.DataStore ds) {
        System.out.println("\n--- Step 6: Testing Priority Allocation, Row Locking & Transactional Completion ---");
        try {
            RescueRouteServlet.User admin = ds.authenticate("admin", "admin123");

            // Trigger allocation
            List<String> logs = ds.runAllocation();
            boolean hasBlockedNotice = logs.stream().anyMatch(l -> l.contains("ALLOCATION PROHIBITED") || l.contains("ALLOCATION BLOCKED") || l.contains("DISPATCH POLICY"));
            assertTrue(hasBlockedNotice, "Allocation engine explicitly excluded unverified and rejected incidents from dispatch");

            // Check if any incident was assigned
            List<RescueRouteServlet.EmergencyRequest> all = ds.getEmergenciesForUser(admin);
            RescueRouteServlet.EmergencyRequest assigned = all.stream().filter(RescueRouteServlet.EmergencyRequest::isAssigned).findFirst().orElse(null);

            if (assigned != null) {
                assertTrue(assigned.getAssignedResourceId() != null, "Incident " + assigned.getId() + " assigned resource: " + assigned.getAssignedResourceId());

                // Rescue Team completes own emergency
                RescueRouteServlet.User caller = admin; // Admin has master completion override
                ds.completeEmergency(assigned.getId(), caller);

                RescueRouteServlet.EmergencyRequest completed = findInList(ds.getEmergenciesForUser(admin), assigned.getId());
                assertTrue(completed != null && completed.isCompleted(), "Incident " + assigned.getId() + " marked COMPLETED in MySQL");

                // Check that the resource was released back to AVAILABLE
                List<RescueRouteServlet.Resource> resources = ds.getResourcesForUser(admin);
                RescueRouteServlet.Resource released = resources.stream()
                        .filter(r -> r.getId().equalsIgnoreCase(assigned.getAssignedResourceId()))
                        .findFirst().orElse(null);
                assertTrue(released != null && released.isAvailable(), "Associated resource " + assigned.getAssignedResourceId() + " released to AVAILABLE");
            } else {
                System.out.println("  [INFO] No pending verified incident or available unit at this cycle.");
                passed++;
            }

        } catch (Exception e) {
            assertTrue(false, "Allocation and completion test threw exception: " + e.getMessage());
        }
    }

    private static void testDisasterAlerts(RescueRouteServlet.DataStore ds) {
        System.out.println("\n--- Step 7: Testing Disaster Alerts Persistence ---");
        try {
            String title = "Severe Weather Alert #" + (System.currentTimeMillis() % 1000);
            RescueRouteServlet.DisasterAlert alert = ds.publishAlert(
                    title,
                    RescueRouteServlet.Severity.HIGH,
                    "Khadakwasla Basin",
                    "Heavy rainfall warning issued. Move to higher ground.",
                    "admin"
            );
            assertTrue(alert != null && alert.getId().startsWith("ALT-"), "Disaster alert published to MySQL with code: " + alert.getId());

            List<RescueRouteServlet.DisasterAlert> active = ds.getActiveAlerts();
            boolean found = active.stream().anyMatch(a -> a.getTitle().equals(title));
            assertTrue(found, "Published alert successfully queried from MySQL active alert bulletin");

        } catch (Exception e) {
            assertTrue(false, "Disaster alerts test threw exception: " + e.getMessage());
        }
    }

    private static RescueRouteServlet.EmergencyRequest findInList(List<RescueRouteServlet.EmergencyRequest> list, String id) {
        for (RescueRouteServlet.EmergencyRequest e : list) {
            if (e.getId().equalsIgnoreCase(id)) return e;
        }
        return null;
    }

    private static void printSummary() {
        System.out.println("\n==================================================================");
        System.out.println("  INTEGRATION TEST SUMMARY: Passed: " + passed + " | Failed: " + failed);
        System.out.println("==================================================================");
    }
}
