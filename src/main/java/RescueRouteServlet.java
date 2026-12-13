import javax.servlet.*;
import javax.servlet.annotation.*;
import javax.servlet.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RescueRouteServlet — Central Controller and Domain Core for RescueRoute.
 * Dynamic Emergency Response and Resource Allocation System.
 *
 * Implements strict Role-Based Access Control (RBAC):
 * 1. Admin: Complete system control, all emergencies, fleet management, disaster alert publishing, automatic allocation.
 * 2. Citizen: Public disaster alerts, submit emergency requests, track own submitted requests only.
 * 3. Rescue Team: View only emergencies assigned to this team/unit, task details, complete assigned missions to release resources.
 *
 * Java OOP Syllabus Coverage:
 * - Unit 1: Classes, Objects, Encapsulation, Constructors, 'this', Static members, Access modifiers.
 * - Unit 2: Strings, Methods and Parameters, Return values, ArrayList and Collections.
 * - Unit 3: Inheritance (extends HttpServlet), Method overriding (doGet, doPost).
 * - Unit 4: Abstraction and Interfaces (AllocationStrategy), Inner types / Enums, Separation of concerns.
 * - Unit 5: Exception handling (RescueRouteException), Input validation, Map and List collections, Enhanced loops.
 * - Unit 6: Java 8 Lambdas, Comparator, Stream API for filtering and dynamic metrics.
 */
@WebServlet(name = "RescueRouteServlet", urlPatterns = {"", "/", "/dashboard", "/login", "/logout", "/register"})
public class RescueRouteServlet extends HttpServlet {

    // =========================================================================
    // 1. DOMAIN ENUMS (Unit 1 & 4: Type-Safe Enumerations)
    // =========================================================================

    public enum EmergencyType {
        MEDICAL("Medical"),
        FIRE("Fire"),
        ACCIDENT("Accident"),
        FLOOD("Flood");

        private final String displayName;
        EmergencyType(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }

        public static EmergencyType fromString(String text) {
            if (text == null) return null;
            for (EmergencyType t : values()) {
                if (t.name().equalsIgnoreCase(text.trim()) || t.displayName.equalsIgnoreCase(text.trim())) {
                    return t;
                }
            }
            return null;
        }
    }

    public enum Severity {
        LOW("Low", 1),
        MEDIUM("Medium", 2),
        HIGH("High", 3);

        private final String displayName;
        private final int priorityValue;

        Severity(String displayName, int priorityValue) {
            this.displayName = displayName;
            this.priorityValue = priorityValue;
        }

        public String getDisplayName() { return displayName; }
        public int getPriorityValue() { return priorityValue; }
        @Override public String toString() { return displayName; }

        public static Severity fromString(String text) {
            if (text == null) return null;
            for (Severity s : values()) {
                if (s.name().equalsIgnoreCase(text.trim()) || s.displayName.equalsIgnoreCase(text.trim())) {
                    return s;
                }
            }
            return null;
        }
    }

    public enum EmergencyStatus {
        PENDING("Pending"),
        ASSIGNED("Assigned"),
        COMPLETED("Completed");

        private final String displayName;
        EmergencyStatus(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }
    }

    /**
     * Separate Verification Status enum decoupled from operational emergency status.
     */
    public enum VerificationStatus {
        PENDING_VERIFICATION("Pending Verification"),
        UNDER_VERIFICATION("Under Verification"),
        VERIFIED("Verified"),
        REJECTED("Rejected");

        private final String displayName;
        VerificationStatus(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }

        public static VerificationStatus fromString(String text) {
            if (text == null) return null;
            for (VerificationStatus v : values()) {
                if (v.name().equalsIgnoreCase(text.trim()) ||
                    v.displayName.equalsIgnoreCase(text.trim()) ||
                    v.name().replace("_", " ").equalsIgnoreCase(text.trim())) {
                    return v;
                }
            }
            return null;
        }
    }

    public enum ResourceType {
        AMBULANCE("Ambulance"),
        FIRE_ENGINE("Fire Engine"),
        RESCUE_TEAM("Rescue Team");

        private final String displayName;
        ResourceType(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }

        public static ResourceType fromString(String text) {
            if (text == null) return null;
            for (ResourceType t : values()) {
                if (t.name().equalsIgnoreCase(text.trim()) ||
                    t.displayName.equalsIgnoreCase(text.trim()) ||
                    t.name().replace("_", " ").equalsIgnoreCase(text.trim())) {
                    return t;
                }
            }
            return null;
        }
    }

    public enum ResourceStatus {
        AVAILABLE("Available"),
        ASSIGNED("Assigned");

        private final String displayName;
        ResourceStatus(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }
    }

    public enum UserRole {
        ADMIN("Admin"),
        CITIZEN("Citizen"),
        RESCUE_TEAM("Rescue Team");

        private final String displayName;
        UserRole(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
        @Override public String toString() { return displayName; }

        public static UserRole fromString(String text) {
            if (text == null) return null;
            for (UserRole r : values()) {
                if (r.name().equalsIgnoreCase(text.trim()) ||
                    r.displayName.equalsIgnoreCase(text.trim()) ||
                    r.name().replace("_", " ").equalsIgnoreCase(text.trim())) {
                    return r;
                }
            }
            return null;
        }
    }

    // =========================================================================
    // 2. DOMAIN MODEL CLASSES (Unit 1: Encapsulation & Classes/Objects)
    // =========================================================================

    /**
     * User entity representing an authenticated account with verified role.
     * Supports Aadhaar privacy (masked display only) and generated User ID.
     */
    public static class User {
        private String userId;         // Generated identifier (ADM-001, CIT-101, RT-201)
        private String username;
        private String email;
        private String passwordHash;
        private UserRole role;
        private String fullName;
        private String aadhaarMasked;  // Masked 12-digit Aadhaar (e.g. XXXXXXXX4821); raw number never stored
        private String assignedUnitId; // E.g., "RT-01" or "FE-01" for rescue team accounts
        private boolean active;        // true for Citizen & Admin; false for pending Rescue Team registrations
        private String registeredAt;   // Registration timestamp

        public User() {
            this.active = true;
            this.registeredAt = DBConnection.formatNowIst("MMM dd, HH:mm");
        }

        public User(String userId, String username, String email, String passwordHash,
                    UserRole role, String fullName, String aadhaarMasked, String assignedUnitId, boolean active) {
            this.userId = userId;
            this.username = username;
            this.email = email;
            this.passwordHash = passwordHash;
            this.role = role;
            this.fullName = fullName;
            this.aadhaarMasked = aadhaarMasked;
            this.assignedUnitId = assignedUnitId;
            this.active = active;
            this.registeredAt = DBConnection.formatNowIst("MMM dd, HH:mm");
        }

        public boolean isAdmin() { return this.role == UserRole.ADMIN; }
        public boolean isCitizen() { return this.role == UserRole.CITIZEN; }
        public boolean isRescueTeam() { return this.role == UserRole.RESCUE_TEAM; }
        public boolean isActive() { return this.active; }

        public String getUserId() { return userId; }
        public void setUserId(String userId) { this.userId = userId; }
        public String getId() { return userId; }

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public String getPasswordHash() { return passwordHash; }
        public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

        public UserRole getRole() { return role; }
        public void setRole(UserRole role) { this.role = role; }

        public String getFullName() { return fullName; }
        public void setFullName(String fullName) { this.fullName = fullName; }

        public String getAadhaarMasked() { return aadhaarMasked; }
        public void setAadhaarMasked(String aadhaarMasked) { this.aadhaarMasked = aadhaarMasked; }

        public String getAssignedUnitId() { return assignedUnitId; }
        public void setAssignedUnitId(String assignedUnitId) { this.assignedUnitId = assignedUnitId; }

        public void setActive(boolean active) { this.active = active; }

        public String getRegisteredAt() { return registeredAt; }
        public void setRegisteredAt(String registeredAt) { this.registeredAt = registeredAt; }

        private int databaseId;
        public int getDatabaseId() { return databaseId; }
        public void setDatabaseId(int databaseId) { this.databaseId = databaseId; }
    }

    /**
     * EmergencyRequest model holding incident details, reporter, and dispatch status.
     */
    public static class EmergencyRequest {
        private String id;
        private EmergencyType type;
        private String location;
        private Severity severity;
        private int peopleAffected;
        private String description;                 // Optional citizen description
        private EmergencyStatus status;             // PENDING, ASSIGNED, COMPLETED
        private VerificationStatus verificationStatus; // PENDING_VERIFICATION, UNDER_VERIFICATION, VERIFIED, REJECTED
        private String preliminaryWarning;          // Flagged automated checks (e.g. duplicate, high impact, incomplete)
        private String verificationNote;            // Admin notes or rejection reason
        private String verifiedBy;                  // Admin who reviewed
        private String verifiedAt;                  // Timestamp of verification/rejection
        private String assignedResourceId;
        private String assignedResourceName;
        private String reportedBy;                  // Citizen username who reported
        private String reportedByUserId;            // Citizen internal User ID (e.g. CIT-101)
        private String assignedTeam;                // Rescue team username assigned
        private String reportedAt;                  // Submission timestamp string

        public EmergencyRequest() {
            this.status = EmergencyStatus.PENDING;
            this.verificationStatus = VerificationStatus.PENDING_VERIFICATION;
        }

        public EmergencyRequest(String id, EmergencyType type, String location,
                                Severity severity, int peopleAffected, String reportedBy) {
            this(id, type, location, severity, peopleAffected, null, reportedBy, null, VerificationStatus.PENDING_VERIFICATION, null);
        }

        public EmergencyRequest(String id, EmergencyType type, String location,
                                Severity severity, int peopleAffected, String description,
                                String reportedBy, String reportedByUserId,
                                VerificationStatus verificationStatus, String preliminaryWarning) {
            this.id = id;
            this.type = type;
            this.location = location;
            this.severity = severity;
            this.peopleAffected = peopleAffected;
            this.description = description;
            this.reportedBy = reportedBy;
            this.reportedByUserId = reportedByUserId;
            this.status = EmergencyStatus.PENDING;
            this.verificationStatus = (verificationStatus != null) ? verificationStatus : VerificationStatus.PENDING_VERIFICATION;
            this.preliminaryWarning = preliminaryWarning;
            this.reportedAt = DBConnection.formatNowIst("HH:mm:ss");
        }

        // Operational Status helpers
        public boolean isPending() { return this.status == EmergencyStatus.PENDING; }
        public boolean isAssigned() { return this.status == EmergencyStatus.ASSIGNED; }
        public boolean isCompleted() { return this.status == EmergencyStatus.COMPLETED; }

        // Verification Status helpers
        public boolean isPendingVerification() { return this.verificationStatus == VerificationStatus.PENDING_VERIFICATION; }
        public boolean isUnderVerification() { return this.verificationStatus == VerificationStatus.UNDER_VERIFICATION; }
        public boolean isVerified() { return this.verificationStatus == VerificationStatus.VERIFIED; }
        public boolean isRejected() { return this.verificationStatus == VerificationStatus.REJECTED; }

        // Combined Allocation Eligibility: must be BOTH Pending in dispatch AND Verified by Admin
        public boolean isAllocatable() { return isPending() && isVerified(); }
        public boolean hasPreliminaryWarning() { return preliminaryWarning != null && !preliminaryWarning.trim().isEmpty(); }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public EmergencyType getType() { return type; }
        public void setType(EmergencyType type) { this.type = type; }

        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }

        public Severity getSeverity() { return severity; }
        public void setSeverity(Severity severity) { this.severity = severity; }

        public int getPeopleAffected() { return peopleAffected; }
        public void setPeopleAffected(int peopleAffected) { this.peopleAffected = peopleAffected; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public EmergencyStatus getStatus() { return status; }
        public void setStatus(EmergencyStatus status) { this.status = status; }

        public VerificationStatus getVerificationStatus() { return verificationStatus; }
        public void setVerificationStatus(VerificationStatus verificationStatus) { this.verificationStatus = verificationStatus; }

        public String getPreliminaryWarning() { return preliminaryWarning; }
        public void setPreliminaryWarning(String preliminaryWarning) { this.preliminaryWarning = preliminaryWarning; }

        public String getVerificationNote() { return verificationNote; }
        public void setVerificationNote(String verificationNote) { this.verificationNote = verificationNote; }

        public String getVerifiedBy() { return verifiedBy; }
        public void setVerifiedBy(String verifiedBy) { this.verifiedBy = verifiedBy; }

        public String getVerifiedAt() { return verifiedAt; }
        public void setVerifiedAt(String verifiedAt) { this.verifiedAt = verifiedAt; }

        public String getAssignedResourceId() { return assignedResourceId; }
        public void setAssignedResourceId(String assignedResourceId) { this.assignedResourceId = assignedResourceId; }

        public String getAssignedResourceName() { return assignedResourceName; }
        public void setAssignedResourceName(String assignedResourceName) { this.assignedResourceName = assignedResourceName; }

        public String getReportedBy() { return reportedBy; }
        public void setReportedBy(String reportedBy) { this.reportedBy = reportedBy; }

        public String getReportedByUserId() { return reportedByUserId; }
        public void setReportedByUserId(String reportedByUserId) { this.reportedByUserId = reportedByUserId; }

        public String getAssignedTeam() { return assignedTeam; }
        public void setAssignedTeam(String assignedTeam) { this.assignedTeam = assignedTeam; }

        public String getReportedAt() { return reportedAt; }
        public void setReportedAt(String reportedAt) { this.reportedAt = reportedAt; }

        private int databaseId;
        private int assignedResourceDbId;

        public int getDatabaseId() { return databaseId; }
        public void setDatabaseId(int databaseId) { this.databaseId = databaseId; }

        public int getAssignedResourceDbId() { return assignedResourceDbId; }
        public void setAssignedResourceDbId(int assignedResourceDbId) { this.assignedResourceDbId = assignedResourceDbId; }
    }

    /**
     * Resource model representing vehicles and rescue personnel units.
     */
    public static class Resource {
        private String id;
        private ResourceType type;
        private String location;
        private ResourceStatus status;
        private String currentEmergencyId;
        private String operatorUsername; // Rescue Team user handling this unit

        public Resource() {
            this.status = ResourceStatus.AVAILABLE;
        }

        public Resource(String id, ResourceType type, String location, String operatorUsername) {
            this.id = id;
            this.type = type;
            this.location = location;
            this.operatorUsername = operatorUsername;
            this.status = ResourceStatus.AVAILABLE;
        }

        public boolean isAvailable() { return this.status == ResourceStatus.AVAILABLE; }
        public boolean isAssigned() { return this.status == ResourceStatus.ASSIGNED; }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public ResourceType getType() { return type; }
        public void setType(ResourceType type) { this.type = type; }

        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }

        public ResourceStatus getStatus() { return status; }
        public void setStatus(ResourceStatus status) { this.status = status; }

        public String getCurrentEmergencyId() { return currentEmergencyId; }
        public void setCurrentEmergencyId(String currentEmergencyId) { this.currentEmergencyId = currentEmergencyId; }

        public String getOperatorUsername() { return operatorUsername; }
        public void setOperatorUsername(String operatorUsername) { this.operatorUsername = operatorUsername; }

        private int databaseId;
        public int getDatabaseId() { return databaseId; }
        public void setDatabaseId(int databaseId) { this.databaseId = databaseId; }
    }

    /**
     * DisasterAlert entity for public announcements and emergency warnings.
     */
    public static class DisasterAlert {
        private String id;
        private String title;
        private Severity severity;
        private String affectedArea;
        private String message;
        private String publishedAt;
        private String publishedBy;
        private boolean active;

        public DisasterAlert() {
            this.active = true;
        }

        public DisasterAlert(String id, String title, Severity severity, String affectedArea,
                             String message, String publishedBy) {
            this.id = id;
            this.title = title;
            this.severity = severity;
            this.affectedArea = affectedArea;
            this.message = message;
            this.publishedBy = publishedBy;
            this.publishedAt = DBConnection.formatNowIst("MMM dd, HH:mm");
            this.active = true;
        }

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }

        public Severity getSeverity() { return severity; }
        public void setSeverity(Severity severity) { this.severity = severity; }

        public String getAffectedArea() { return affectedArea; }
        public void setAffectedArea(String affectedArea) { this.affectedArea = affectedArea; }

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }

        public String getPublishedAt() { return publishedAt; }
        public void setPublishedAt(String publishedAt) { this.publishedAt = publishedAt; }

        public String getPublishedBy() { return publishedBy; }
        public void setPublishedBy(String publishedBy) { this.publishedBy = publishedBy; }

        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }

        private int databaseId;
        public int getDatabaseId() { return databaseId; }
        public void setDatabaseId(int databaseId) { this.databaseId = databaseId; }
    }

    // =========================================================================
    // 3. CUSTOM EXCEPTION (Unit 5: Robust Error Handling)
    // =========================================================================

    public static class RescueRouteException extends Exception {
        public RescueRouteException(String message) {
            super(message);
        }
        public RescueRouteException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    // =========================================================================
    // 4. ALLOCATION STRATEGY (Unit 4: Abstraction, Polymorphism, Strategy Pattern)
    // =========================================================================

    public interface AllocationStrategy {
        List<String> allocate(List<EmergencyRequest> emergencies, List<Resource> resources);
    }

    /**
     * Concrete strategy prioritizing pending emergencies by Severity (High > Med > Low)
     * and preferring resources with matching or nearby base locations.
     */
    public static class PriorityBasedAllocationStrategy implements AllocationStrategy {

        @Override
        public List<String> allocate(List<EmergencyRequest> emergencies, List<Resource> resources) {
            List<String> logs = new ArrayList<>();

            // 1. Filter allocatable emergencies: MUST be isPending() AND isVerified()
            List<EmergencyRequest> verifiedPending = emergencies.stream()
                    .filter(EmergencyRequest::isAllocatable)
                    .collect(Collectors.toList());

            long unverifiedCount = emergencies.stream()
                    .filter(e -> e.isPending() && !e.isVerified() && !e.isRejected())
                    .count();

            long rejectedCount = emergencies.stream()
                    .filter(EmergencyRequest::isRejected)
                    .count();

            if (unverifiedCount > 0) {
                logs.add("DISPATCH POLICY: " + unverifiedCount + " pending report(s) are awaiting Admin verification. Dispatch policy strictly requires reports to be VERIFIED before resource deployment.");
            }
            if (rejectedCount > 0) {
                logs.add("DISPATCH POLICY: " + rejectedCount + " rejected report(s) excluded from dispatch pipeline.");
            }

            if (verifiedPending.isEmpty()) {
                logs.add("No verified pending emergency incidents currently ready for resource allocation.");
                return logs;
            }

            // 2. Sort by severity descending using Lambda Expression (Unit 6)
            verifiedPending.sort((e1, e2) -> Integer.compare(
                    e2.getSeverity().getPriorityValue(),
                    e1.getSeverity().getPriorityValue()
            ));

            logs.add("Found " + verifiedPending.size() + " verified pending incident(s). Prioritized by severity: HIGH > MEDIUM > LOW.");

            int assignedCount = 0;

            // 3. Match each verified incident with a compatible available resource
            for (EmergencyRequest emg : verifiedPending) {
                ResourceType requiredType = mapEmergencyToResourceType(emg.getType());

                // 4. Candidate selection with location preference (Requirement 8)
                Resource chosenResource = null;
                List<Resource> availableMatches = new ArrayList<>();

                for (Resource r : resources) {
                    if (r.isAvailable() && r.getType() == requiredType) {
                        availableMatches.add(r);
                    }
                }

                if (!availableMatches.isEmpty()) {
                    // Try to find a location match (case-insensitive substring or exact)
                    for (Resource r : availableMatches) {
                        String emgLoc = emg.getLocation().toLowerCase().trim();
                        String resLoc = r.getLocation().toLowerCase().trim();
                        if (emgLoc.contains(resLoc) || resLoc.contains(emgLoc)) {
                            chosenResource = r;
                            logs.add("Location match preference applied: Unit [" + r.getId() + "] stationed at '" +
                                    r.getLocation() + "' selected for incident location '" + emg.getLocation() + "'.");
                            break;
                        }
                    }

                    // Fallback to first available candidate if no location match
                    if (chosenResource == null) {
                        chosenResource = availableMatches.get(0);
                    }

                    // 5. Apply assignments
                    chosenResource.setStatus(ResourceStatus.ASSIGNED);
                    chosenResource.setCurrentEmergencyId(emg.getId());

                    emg.setStatus(EmergencyStatus.ASSIGNED);
                    emg.setAssignedResourceId(chosenResource.getId());
                    emg.setAssignedResourceName(chosenResource.getType().getDisplayName() + " (" + chosenResource.getId() + ")");
                    emg.setAssignedTeam(chosenResource.getOperatorUsername());

                    assignedCount++;
                    logs.add("DISPATCH SUCCESS: Assigned " + chosenResource.getType().getDisplayName() + " [" +
                            chosenResource.getId() + "] (Team: " + chosenResource.getOperatorUsername() + ") to " +
                            emg.getSeverity().getDisplayName() + "-priority " + emg.getType().getDisplayName() +
                            " incident [" + emg.getId() + "] at " + emg.getLocation() + ".");
                } else {
                    logs.add("DISPATCH WAITING: No available " +
                            (requiredType != null ? requiredType.getDisplayName() : "unit") +
                            " found for " + emg.getSeverity().getDisplayName() + "-priority " +
                            emg.getType().getDisplayName() + " incident [" + emg.getId() + "]. Remaining PENDING.");
                }
            }

            logs.add("Allocation engine cycle completed: " + assignedCount + " resource(s) successfully dispatched.");
            return logs;
        }

        private ResourceType mapEmergencyToResourceType(EmergencyType type) {
            if (type == null) return null;
            switch (type) {
                case MEDICAL:  return ResourceType.AMBULANCE;
                case FIRE:     return ResourceType.FIRE_ENGINE;
                case ACCIDENT:
                case FLOOD:
                default:
                    return ResourceType.RESCUE_TEAM;
            }
        }
    }

    // =========================================================================
    // 5. PERSISTENT JDBC DATA STORE (MySQL as the Single Source of Truth)
    // =========================================================================

    public static class DataStore {
        private static volatile DataStore instance;

        private final UserDAO userDAO = new UserDAO();
        private final ResourceDAO resourceDAO = new ResourceDAO();
        private final EmergencyDAO emergencyDAO = new EmergencyDAO();
        private final DisasterAlertDAO disasterAlertDAO = new DisasterAlertDAO();
        private final AllocationDAO allocationDAO = new AllocationDAO();
        private final List<String> recentAllocationLogs = new ArrayList<>();

        private DataStore() {
            // Configuration is initialized automatically from db.properties / environment
            DBConnection.loadConfiguration();
        }

        public static DataStore getInstance() {
            if (instance == null) {
                synchronized (DataStore.class) {
                    if (instance == null) {
                        instance = new DataStore();
                    }
                }
            }
            return instance;
        }

        public static String hashPassword(String plainPassword) {
            return PasswordUtil.hashPassword(plainPassword);
        }

        public User registerUser(String fullName, String username, String email,
                                 String plainAadhaar, String plainPassword,
                                 String confirmPassword, UserRole requestedRole)
                throws RescueRouteException {

            if (fullName == null || fullName.trim().isEmpty()) {
                throw new RescueRouteException("Full name is required.");
            }
            if (username == null || username.trim().isEmpty()) {
                throw new RescueRouteException("Username is required.");
            }
            username = username.trim().toLowerCase();
            if (!username.matches("^[a-zA-Z0-9_]{3,20}$")) {
                throw new RescueRouteException("Username must be 3-20 characters long and contain only letters, numbers, or underscores.");
            }

            if (email == null || email.trim().isEmpty()) {
                throw new RescueRouteException("Email address is required.");
            }
            email = email.trim().toLowerCase();
            if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
                throw new RescueRouteException("Please enter a valid email address (e.g., name@example.com).");
            }

            if (requestedRole == null || requestedRole == UserRole.ADMIN) {
                throw new RescueRouteException("Public registration does not permit selecting Administrator privileges.");
            }

            if (plainPassword == null || plainPassword.length() < 6) {
                throw new RescueRouteException("Password must be at least 6 characters in length.");
            }
            if (confirmPassword == null || !plainPassword.equals(confirmPassword)) {
                throw new RescueRouteException("Password and confirm password do not match.");
            }

            String maskedAadhaar = null;
            if (requestedRole == UserRole.CITIZEN) {
                if (plainAadhaar == null || plainAadhaar.trim().isEmpty()) {
                    throw new RescueRouteException("Aadhaar Card Number is mandatory for Citizen registration (use a fictional 12-digit number for demonstration).");
                }
            }

            if (plainAadhaar != null && !plainAadhaar.trim().isEmpty()) {
                String cleaned = plainAadhaar.replaceAll("[\\s-]", "");
                if (!cleaned.matches("^\\d{12}$")) {
                    throw new RescueRouteException("Aadhaar Number must contain exactly 12 digits (fictional number for academic demo).");
                }
                maskedAadhaar = "XXXXXXXX" + cleaned.substring(8);
            }

            try {
                if (userDAO.usernameExists(username)) {
                    throw new RescueRouteException("Username '" + username + "' is already registered. Please sign in or choose another.");
                }

                if (userDAO.emailExists(email)) {
                    throw new RescueRouteException("Email address '" + email + "' is already registered to an existing account.");
                }

                boolean isActive = (requestedRole == UserRole.CITIZEN);
                String passwordHash = PasswordUtil.hashPassword(plainPassword.trim());
                return userDAO.createUser(fullName, username, email, maskedAadhaar, passwordHash, requestedRole, isActive);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error during user registration: " + e.getMessage(), e);
            }
        }

        public User authenticate(String identifier, String plainPassword) throws RescueRouteException {
            if (identifier == null || identifier.trim().isEmpty()) {
                throw new RescueRouteException("Please enter your username or email address.");
            }
            if (plainPassword == null || plainPassword.isEmpty()) {
                throw new RescueRouteException("Please enter your password.");
            }

            try {
                User found = userDAO.findByIdentifier(identifier.trim());

                if (found == null || !PasswordUtil.verifyPassword(plainPassword.trim(), found.getPasswordHash())) {
                    throw new RescueRouteException("Invalid username/email or password. Please verify your credentials.");
                }

                if (!found.isActive()) {
                    throw new RescueRouteException("Account Pending Approval: Your Rescue Team account is currently awaiting Admin approval and unit assignment. Central dispatch will activate your unit shortly.");
                }

                return found;
            } catch (SQLException e) {
                throw new RescueRouteException("Database error during authentication: " + e.getMessage(), e);
            }
        }

        public User authenticate(String username, String plainPassword, UserRole role) {
            try {
                User u = authenticate(username, plainPassword);
                return (u != null && u.getRole() == role) ? u : null;
            } catch (RescueRouteException e) {
                return null;
            }
        }

        public void approveRescueTeam(String username, String unitId, User caller) throws RescueRouteException {
            if (caller == null || !caller.isAdmin()) {
                throw new RescueRouteException("Access Denied: Only System Administrators can approve rescue team accounts.");
            }
            if (username == null || username.trim().isEmpty()) {
                throw new RescueRouteException("Target username is required.");
            }
            if (unitId == null || unitId.trim().isEmpty()) {
                throw new RescueRouteException("Please assign an operational resource unit ID.");
            }

            try {
                userDAO.approveRescueTeam(username, unitId);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error approving rescue team: " + e.getMessage(), e);
            }
        }
        
        public User getUser(String identifier) {
            if (identifier == null || identifier.trim().isEmpty()) return null;
            try {
                return userDAO.findByIdentifier(identifier.trim());
            } catch (SQLException e) {
                return null;
            }
        }

        public List<User> getPendingRescueTeams() {
            try {
                return userDAO.getPendingRescueTeams();
            } catch (SQLException e) {
                System.err.println("[DataStore] Error loading pending teams: " + e.getMessage());
                return Collections.emptyList();
            }
        }

        public UserDAO getUserDAO() { return userDAO; }
        public ResourceDAO getResourceDAO() { return resourceDAO; }
        public EmergencyDAO getEmergencyDAO() { return emergencyDAO; }
        public DisasterAlertDAO getDisasterAlertDAO() { return disasterAlertDAO; }
        public AllocationDAO getAllocationDAO() { return allocationDAO; }

        public EmergencyRequest registerEmergency(EmergencyType type, String location,
                                                 Severity severity, int peopleAffected,
                                                 String reportedBy) throws RescueRouteException {
            try {
                User reporter = userDAO.findByIdentifier(reportedBy != null ? reportedBy.trim().toLowerCase() : "");
                return registerEmergency(type, location, severity, peopleAffected, null, reporter);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error looking up reporter: " + e.getMessage(), e);
            }
        }

        public EmergencyRequest registerEmergency(EmergencyType type, String location,
                                                 Severity severity, int peopleAffected,
                                                 String description,
                                                 User reporter) throws RescueRouteException {
            try {
                return emergencyDAO.registerEmergency(type, location, severity, peopleAffected, description, reporter);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error registering emergency: " + e.getMessage(), e);
            }
        }

        public void verifyEmergencyReport(String emergencyId, String actionType, String note, User adminCaller)
                throws RescueRouteException {
            try {
                emergencyDAO.verifyEmergencyReport(emergencyId, actionType, note, adminCaller);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error updating verification: " + e.getMessage(), e);
            }
        }

        public Resource addResource(ResourceType type, String location, String operatorUsername)
                throws RescueRouteException {
            if (type == null) throw new RescueRouteException("Please select a valid resource type.");
            if (location == null || location.trim().isEmpty()) throw new RescueRouteException("Resource station location is required.");

            try {
                return resourceDAO.addResource(type, location, operatorUsername);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error adding resource: " + e.getMessage(), e);
            }
        }

        public DisasterAlert publishAlert(String title, Severity severity, String affectedArea,
                                          String message, String publishedBy) throws RescueRouteException {
            try {
                return disasterAlertDAO.publishAlert(title, severity, affectedArea, message, publishedBy);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error publishing alert: " + e.getMessage(), e);
            }
        }

        public List<DisasterAlert> getActiveAlerts() {
            try {
                return disasterAlertDAO.getActiveAlerts();
            } catch (SQLException e) {
                System.err.println("[DataStore] Error fetching active alerts: " + e.getMessage());
                return Collections.emptyList();
            }
        }

        public List<DisasterAlert> getAllAlerts() {
            try {
                return disasterAlertDAO.getAllAlerts();
            } catch (SQLException e) {
                System.err.println("[DataStore] Error fetching all alerts: " + e.getMessage());
                return Collections.emptyList();
            }
        }

        public synchronized List<String> runAllocation() {
            recentAllocationLogs.clear();
            try {
                List<String> logs = allocationDAO.runAllocation();
                recentAllocationLogs.addAll(logs);
                return new ArrayList<>(logs);
            } catch (SQLException e) {
                List<String> errLogs = Collections.singletonList("Allocation failed due to database error: " + e.getMessage());
                recentAllocationLogs.addAll(errLogs);
                return errLogs;
            }
        }

        public void completeEmergency(String emergencyId, User caller) throws RescueRouteException {
            try {
                emergencyDAO.completeEmergency(emergencyId, caller);
            } catch (SQLException e) {
                throw new RescueRouteException("Database error completing emergency: " + e.getMessage(), e);
            }
        }

        public List<EmergencyRequest> getEmergenciesForUser(User user) {
            if (user == null) return Collections.emptyList();
            try {
                if (user.isAdmin()) {
                    return emergencyDAO.getAllEmergencies();
                } else if (user.isCitizen()) {
                    return emergencyDAO.getEmergenciesForCitizen(user.getUsername());
                } else if (user.isRescueTeam()) {
                    return emergencyDAO.getEmergenciesForRescueTeam(user.getUsername(), user.getAssignedUnitId());
                }
            } catch (SQLException e) {
                System.err.println("[DataStore] Error fetching emergencies: " + e.getMessage());
            }
            return Collections.emptyList();
        }

        public List<Resource> getResourcesForUser(User user) {
            if (user == null || user.isCitizen() || user.isRescueTeam()) return Collections.emptyList();
            try {
                return resourceDAO.getAllResources();
            } catch (SQLException e) {
                System.err.println("[DataStore] Error fetching resources: " + e.getMessage());
                return Collections.emptyList();
            }
        }

        public Map<String, Integer> calculateStats(User user) {
            Map<String, Integer> stats = new HashMap<>();
            List<EmergencyRequest> userEmergencies = getEmergenciesForUser(user);

            int totalEmg = userEmergencies.size();
            long pendingEmg = userEmergencies.stream().filter(EmergencyRequest::isPending).count();
            long assignedEmg = userEmergencies.stream().filter(EmergencyRequest::isAssigned).count();
            long completedEmg = userEmergencies.stream().filter(EmergencyRequest::isCompleted).count();

            stats.put("totalEmergencies", totalEmg);
            stats.put("pendingEmergencies", (int) pendingEmg);
            stats.put("assignedEmergencies", (int) assignedEmg);
            stats.put("completedEmergencies", (int) completedEmg);

            if (user.isAdmin()) {
                List<Resource> allRes = Collections.emptyList();
                List<DisasterAlert> allAlerts = Collections.emptyList();
                try {
                    allRes = resourceDAO.getAllResources();
                    allAlerts = disasterAlertDAO.getAllAlerts();
                } catch (SQLException ignored) {}

                long availRes = allRes.stream().filter(Resource::isAvailable).count();
                long busyRes = allRes.stream().filter(Resource::isAssigned).count();

                long pendingVerif = userEmergencies.stream().filter(EmergencyRequest::isPendingVerification).count();
                long underVerif = userEmergencies.stream().filter(EmergencyRequest::isUnderVerification).count();
                long verifiedCount = userEmergencies.stream().filter(EmergencyRequest::isVerified).count();
                long rejectedCount = userEmergencies.stream().filter(EmergencyRequest::isRejected).count();

                stats.put("totalResources", allRes.size());
                stats.put("availableResources", (int) availRes);
                stats.put("assignedResources", (int) busyRes);
                stats.put("totalAlerts", allAlerts.size());
                stats.put("pendingVerificationCount", (int) (pendingVerif + underVerif));
                stats.put("verifiedCount", (int) verifiedCount);
                stats.put("rejectedCount", (int) rejectedCount);
            } else if (user.isCitizen()) {
                long myPendingVerif = userEmergencies.stream().filter(e -> e.isPendingVerification() || e.isUnderVerification()).count();
                long myVerified = userEmergencies.stream().filter(EmergencyRequest::isVerified).count();
                long myRejected = userEmergencies.stream().filter(EmergencyRequest::isRejected).count();
                stats.put("myPendingVerification", (int) myPendingVerif);
                stats.put("myVerified", (int) myVerified);
                stats.put("myRejected", (int) myRejected);
            }

            return stats;
        }

        public List<String> getRecentAllocationLogs() {
            return new ArrayList<>(recentAllocationLogs);
        }
    }

    // =========================================================================
    // 6. SERVLET LIFECYCLE & REQUEST DISPATCHING (Unit 3: HttpServlet Overrides)
    // =========================================================================

    private DataStore dataStore;

    @Override
    public void init() throws ServletException {
        super.init();
        DBConnection.loadConfiguration();
        this.dataStore = DataStore.getInstance();
        getServletContext().setAttribute("dataStore", dataStore);
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String path = request.getServletPath();
        if (path == null || path.isEmpty()) path = "/";

        HttpSession session = request.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("currentUser") : null;

        // Routing
        if ("/logout".equalsIgnoreCase(path)) {
            if (session != null) {
                session.invalidate();
            }
            response.sendRedirect(request.getContextPath() + "/login?msg=logged_out");
            return;
        }

        if ("/register".equalsIgnoreCase(path)) {
            if (currentUser != null) {
                response.sendRedirect(request.getContextPath() + "/dashboard");
                return;
            }
            request.setAttribute("activeTab", "register");
            request.getRequestDispatcher("/login.jsp").forward(request, response);
            return;
        }

        if ("/login".equalsIgnoreCase(path)) {
            if (currentUser != null) {
                response.sendRedirect(request.getContextPath() + "/dashboard");
                return;
            }
            String tab = request.getParameter("tab");
            request.setAttribute("activeTab", "register".equalsIgnoreCase(tab) ? "register" : "signin");
            request.getRequestDispatcher("/login.jsp").forward(request, response);
            return;
        }

        // Protected route: Redirect unauthenticated requests to /login
        if (currentUser == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        // View model preparation strictly based on authenticated role
        Map<String, Integer> stats = dataStore.calculateStats(currentUser);
        for (Map.Entry<String, Integer> entry : stats.entrySet()) {
            request.setAttribute(entry.getKey(), entry.getValue());
        }

        // Role-isolated data scoping (Requirement: Fixed Scope for Every User)
        if (currentUser.isCitizen()) {
            request.setAttribute("emergencies", dataStore.getEmergenciesForUser(currentUser)); // Own requests only
            request.setAttribute("alerts", dataStore.getActiveAlerts());                       // Public alerts
            request.setAttribute("resources", Collections.emptyList());                        // No resource access
        } else if (currentUser.isRescueTeam()) {
            request.setAttribute("emergencies", dataStore.getEmergenciesForUser(currentUser)); // Assigned tasks only
            request.setAttribute("alerts", Collections.emptyList());                           // No alert management
            request.setAttribute("resources", Collections.emptyList());                        // No fleet access
        } else if (currentUser.isAdmin()) {
            request.setAttribute("emergencies", dataStore.getEmergenciesForUser(currentUser)); // All emergencies
            request.setAttribute("alerts", dataStore.getAllAlerts());                          // All alerts
            request.setAttribute("resources", dataStore.getResourcesForUser(currentUser));     // All fleet
            request.setAttribute("pendingRescueTeams", dataStore.getPendingRescueTeams());     // Pending team approvals
            request.setAttribute("allocationLogs", dataStore.getRecentAllocationLogs());
        }

        request.setAttribute("emergencyTypes", EmergencyType.values());
        request.setAttribute("severities", Severity.values());
        request.setAttribute("resourceTypes", ResourceType.values());
        request.setAttribute("userRoles", UserRole.values());
        request.setAttribute("verificationStatuses", VerificationStatus.values());

        request.getRequestDispatcher("/index.jsp").forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String path = request.getServletPath();
        if (path == null || path.isEmpty()) path = "/";

        if ("/register".equalsIgnoreCase(path)) {
            handleRegister(request, response);
            return;
        }

        if ("/login".equalsIgnoreCase(path)) {
            String formType = request.getParameter("formType");
            String action = request.getParameter("action");
            if ("register".equalsIgnoreCase(formType) || "register".equalsIgnoreCase(action)) {
                handleRegister(request, response);
            } else {
                handleLogin(request, response);
            }
            return;
        }

        if ("/logout".equalsIgnoreCase(path)) {
            HttpSession session = request.getSession(false);
            if (session != null) session.invalidate();
            response.sendRedirect(request.getContextPath() + "/login?msg=logged_out");
            return;
        }

        // Protected POST Actions
        HttpSession session = request.getSession(false);
        User currentUser = (session != null) ? (User) session.getAttribute("currentUser") : null;

        if (currentUser == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }

        // CSRF Token Validation
        String sessionCsrf = (String) session.getAttribute("csrfToken");
        String formCsrf = request.getParameter("csrfToken");
        if (sessionCsrf == null || !sessionCsrf.equals(formCsrf)) {
            session.setAttribute("flashError", "Security check failed (CSRF token mismatch). Please retry.");
            response.sendRedirect(request.getContextPath() + "/dashboard");
            return;
        }

        String action = request.getParameter("action");
        if (action == null) action = "";

        switch (action) {
            case "register_emergency":
                handleRegisterEmergency(request, session, currentUser);
                break;

            case "add_resource":
                handleAddResource(request, session, currentUser);
                break;

            case "publish_alert":
                handlePublishAlert(request, session, currentUser);
                break;

            case "allocate":
                handleAllocate(session, currentUser);
                break;

            case "complete_emergency":
                handleCompleteEmergency(request, session, currentUser);
                break;

            case "approve_rescue_team":
                handleApproveRescueTeam(request, session, currentUser);
                break;

            case "verify_emergency_report":
                handleVerifyEmergencyReport(request, session, currentUser);
                break;

            default:
                session.setAttribute("flashError", "Unknown request action: " + escapeHtml(action));
        }

        // Post-Redirect-Get pattern
        response.sendRedirect(request.getContextPath() + "/dashboard");
    }

    // =========================================================================
    // 7. ACTION HANDLERS WITH SERVER-SIDE ROLE PERMISSION CHECKS (RBAC)
    // =========================================================================

    private void handleLogin(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        String identifier = request.getParameter("identifier");
        if (identifier == null || identifier.trim().isEmpty()) {
            identifier = request.getParameter("username"); // fallback support
        }
        String password = request.getParameter("password");

        try {
            User user = dataStore.authenticate(identifier, password);

            HttpSession oldSession = request.getSession(false);
            if (oldSession != null) oldSession.invalidate();

            HttpSession session = request.getSession(true);
            session.setAttribute("currentUser", user);
            session.setAttribute("csrfToken", UUID.randomUUID().toString());
            session.setAttribute("flashSuccess", "Welcome back, " + user.getFullName() + "!");

            response.sendRedirect(request.getContextPath() + "/dashboard");
        } catch (RescueRouteException e) {
            HttpSession session = request.getSession(true);
            session.setAttribute("loginError", e.getMessage());
            response.sendRedirect(request.getContextPath() + "/login?tab=signin");
        }
    }

    private void handleRegister(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        String fullName = request.getParameter("fullName");
        String username = request.getParameter("username");
        String email = request.getParameter("email");
        String aadhaar = request.getParameter("aadhaar");
        String password = request.getParameter("password");
        String confirmPassword = request.getParameter("confirmPassword");
        String roleStr = request.getParameter("role");

        UserRole role = UserRole.fromString(roleStr);

        try {
            User user = dataStore.registerUser(fullName, username, email, aadhaar, password, confirmPassword, role);

            HttpSession session = request.getSession(true);
            if (user.isCitizen()) {
                session.setAttribute("loginSuccess", "Registration successful for " + user.getFullName() +
                        "! You can now sign in with your username or email address.");
            } else {
                session.setAttribute("loginSuccess", "Registration submitted! Your Rescue Team account (" +
                        user.getUsername() + ") is pending Admin approval and unit assignment before sign-in is enabled.");
            }
            response.sendRedirect(request.getContextPath() + "/login?tab=signin");
        } catch (RescueRouteException e) {
            HttpSession session = request.getSession(true);
            session.setAttribute("loginError", e.getMessage());
            response.sendRedirect(request.getContextPath() + "/login?tab=register");
        }
    }

    private void handleApproveRescueTeam(HttpServletRequest request, HttpSession session, User currentUser) {
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Only Administrators can approve rescue team registrations.");
            return;
        }

        String targetUsername = request.getParameter("targetUsername");
        if (targetUsername == null || targetUsername.trim().isEmpty()) {
            targetUsername = request.getParameter("username");
        }
        String assignedUnitId = request.getParameter("assignedUnitId");
        if (assignedUnitId == null || assignedUnitId.trim().isEmpty()) {
            assignedUnitId = request.getParameter("unitId");
        }

        try {
            dataStore.approveRescueTeam(targetUsername, assignedUnitId, currentUser);
            session.setAttribute("flashSuccess", "Rescue Team member [" + escapeHtml(targetUsername) +
                    "] approved successfully and assigned to Unit [" + escapeHtml(assignedUnitId) + "].");
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private void handleRegisterEmergency(HttpServletRequest request, HttpSession session, User currentUser) {
        // Permission check: Citizens and Admins may report emergencies
        if (!currentUser.isCitizen() && !currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Rescue team members cannot report new emergencies.");
            return;
        }

        String typeStr = request.getParameter("type");
        String location = request.getParameter("location");
        String severityStr = request.getParameter("severity");
        String peopleStr = request.getParameter("peopleAffected");
        String description = request.getParameter("description");

        EmergencyType type = EmergencyType.fromString(typeStr);
        Severity severity = Severity.fromString(severityStr);

        int people = 1;
        try {
            people = Integer.parseInt(peopleStr != null ? peopleStr.trim() : "1");
        } catch (NumberFormatException e) {
            session.setAttribute("flashError", "Number of people affected must be a valid integer.");
            return;
        }

        try {
            EmergencyRequest req = dataStore.registerEmergency(
                    type, location, severity, people, description, currentUser
            );
            session.setAttribute("flashSuccess", "Emergency request [" + req.getId() +
                    "] registered successfully and submitted for Dispatcher Verification.");
            if (currentUser.isAdmin() && req.hasPreliminaryWarning()) {
                session.setAttribute("flashInfo", "Preliminary Automated Warning: " + req.getPreliminaryWarning());
            }
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private void handleVerifyEmergencyReport(HttpServletRequest request, HttpSession session, User currentUser) {
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Only Administrators can verify or reject emergency reports.");
            return;
        }

        String emergencyId = request.getParameter("emergencyId");
        String verificationAction = request.getParameter("verificationAction");
        String verificationNote = request.getParameter("verificationNote");

        try {
            dataStore.verifyEmergencyReport(emergencyId, verificationAction, verificationNote, currentUser);
            String actionDesc = "verify".equalsIgnoreCase(verificationAction) ? "Verified for Resource Allocation" :
                    ("reject".equalsIgnoreCase(verificationAction) ? "Rejected" : "Marked Under Active Verification");
            session.setAttribute("flashSuccess", "Emergency Incident [" + escapeHtml(emergencyId) +
                    "] updated: Verification status set to " + actionDesc + ".");
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private void handleAddResource(HttpServletRequest request, HttpSession session, User currentUser) {
        // Permission check: Only Admin may manage fleet resources
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Only System Administrators can register rescue resources.");
            return;
        }

        String typeStr = request.getParameter("type");
        String location = request.getParameter("location");
        String operator = request.getParameter("operatorUsername");

        ResourceType type = ResourceType.fromString(typeStr);

        try {
            Resource res = dataStore.addResource(type, location, operator);
            session.setAttribute("flashSuccess", "Resource unit [" + res.getId() + " - " +
                    res.getType().getDisplayName() + "] added to fleet.");
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private void handlePublishAlert(HttpServletRequest request, HttpSession session, User currentUser) {
        // Permission check: Only Admin may publish disaster alerts
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Only System Administrators can publish disaster alerts.");
            return;
        }

        String title = request.getParameter("title");
        String severityStr = request.getParameter("severity");
        String affectedArea = request.getParameter("affectedArea");
        String message = request.getParameter("message");

        Severity severity = Severity.fromString(severityStr);

        try {
            DisasterAlert alert = dataStore.publishAlert(title, severity, affectedArea, message, currentUser.getUsername());
            session.setAttribute("flashSuccess", "Disaster Alert [" + alert.getId() + "] published to public advisory board.");
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private void handleAllocate(HttpSession session, User currentUser) {
        // Permission check: Only Admin can trigger allocation
        if (!currentUser.isAdmin()) {
            session.setAttribute("flashError", "Access Denied: Only System Administrators can trigger automatic resource allocation.");
            return;
        }

        List<String> logs = dataStore.runAllocation();
        session.setAttribute("flashSuccess", "Automatic resource allocation process executed successfully.");
    }

    private void handleCompleteEmergency(HttpServletRequest request, HttpSession session, User currentUser) {
        // Permission check: Rescue Teams or Admins may complete
        if (currentUser.isCitizen()) {
            session.setAttribute("flashError", "Access Denied: Citizens cannot modify incident operational status.");
            return;
        }

        String emergencyId = request.getParameter("emergencyId");

        try {
            dataStore.completeEmergency(emergencyId, currentUser);
            session.setAttribute("flashSuccess", "Incident [" + escapeHtml(emergencyId) +
                    "] successfully marked as COMPLETED. Associated resource released back to Available.");
        } catch (RescueRouteException e) {
            session.setAttribute("flashError", e.getMessage());
        }
    }

    private static String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&#x27;");
    }
}
