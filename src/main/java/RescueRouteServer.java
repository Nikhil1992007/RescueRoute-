import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RescueRouteServer — Standalone 1-Click Runner for RescueRoute.
 * Runs directly on any standard Java runtime without requiring Apache Tomcat.
 * Backed by MySQL 8.0 and JDBC persistence via DataStore.
 *
 * Implements strict Role-Based Access Control (RBAC):
 * 1. Admin: Complete system control, all emergencies, fleet management, disaster alert publishing, automatic allocation.
 * 2. Citizen: Public disaster alerts, submit emergency requests, track own submitted requests only.
 * 3. Rescue Team: View only emergencies assigned to this team/unit, task details, complete assigned missions to release resources.
 */
public class RescueRouteServer extends RescueRouteServlet {

    // =========================================================================
    // APPLICATION STATE & SESSIONS
    // =========================================================================

    private static final Map<String, String> activeSessions = new HashMap<>();

    private static String flashSuccess = null;
    private static String flashError = null;
    private static String flashInfo = null;

    // =========================================================================
    // MAIN ENTRY POINT
    // =========================================================================

    public static void main(String[] args) {
        // Initialize Database Configuration
        DBConnection.loadConfiguration();
        DataStore.getInstance();

        int[] ports = {8080, 8081, 8082, 9090};
        HttpServer server = null;
        int activePort = 8080;

        for (int p : ports) {
            try {
                server = HttpServer.create(new InetSocketAddress(p), 0);
                activePort = p;
                break;
            } catch (IOException ignored) {}
        }

        if (server == null) {
            System.err.println("Could not bind server to ports 8080, 8081, 8082, or 9090.");
            return;
        }

        AppHandler handler = new AppHandler();
        server.createContext("/", handler);
        server.createContext("/rescueroute", handler);
        server.createContext("/rescueroute/", handler);
        server.createContext("/rescueroute/dashboard", handler);
        server.createContext("/rescueroute/login", handler);
        server.createContext("/rescueroute/register", handler);
        server.createContext("/rescueroute/logout", handler);
        server.setExecutor(null);
        server.start();

        String url = "http://localhost:" + activePort + "/rescueroute/login";
        System.out.println("==================================================================");
        System.out.println("  RescueRoute Standalone Server is RUNNING successfully!");
        System.out.println("  Backed by: MySQL 8.0 & JDBC Connection Pool");
        System.out.println("  Browser URL: " + url);
        System.out.println("==================================================================");
        System.out.println("Demo Accounts for Testing (Stored in MySQL):");
        System.out.println("  - Admin:       admin / admin123        (Role: Admin)");
        System.out.println("  - Citizen 1:   citizen1 / citizen123   (Role: Citizen)");
        System.out.println("  - Citizen 2:   citizen2 / citizen123   (Role: Citizen)");
        System.out.println("  - Rescue Team: rescueteam1 / team123   (Role: Rescue Team, Unit RT-01)");
        System.out.println("  - Rescue Team: rescueteam2 / team123   (Role: Rescue Team, Unit FE-01)");
        System.out.println("==================================================================");

        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
            }
        } catch (Exception ignored) {}
    }

    // =========================================================================
    // HTTP REQUEST HANDLER
    // =========================================================================

    static class AppHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();

            if (path.equals("/") || path.equals("/rescueroute") || path.equals("/rescueroute/")) {
                User user = getSessionUser(exchange);
                if (user != null) {
                    redirect(exchange, "/rescueroute/dashboard");
                } else {
                    redirect(exchange, "/rescueroute/login");
                }
                return;
            }

            if ("POST".equalsIgnoreCase(method)) {
                handlePost(exchange, path);
            } else {
                handleGet(exchange, path);
            }
        }

        private synchronized void handlePost(HttpExchange exchange, String path) throws IOException {
            InputStreamReader isr = new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8);
            BufferedReader br = new BufferedReader(isr);
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }

            Map<String, String> params = parseFormData(sb.toString());

            // Handle Registration
            if (path.endsWith("/register") || (path.endsWith("/login") && 
                    ("register".equalsIgnoreCase(params.get("formType")) || "register".equalsIgnoreCase(params.get("action"))))) {
                handleRegister(exchange, params);
                return;
            }

            // Handle Login
            if (path.endsWith("/login")) {
                handleLogin(exchange, params);
                return;
            }

            // Handle Logout
            if (path.endsWith("/logout")) {
                clearCookie(exchange, "RESCUEROUTE_SESSION");
                flashSuccess = "You have been safely logged out. Session invalidated.";
                redirect(exchange, "/rescueroute/login");
                return;
            }

            // Protected actions require valid login session
            User currentUser = getSessionUser(exchange);
            if (currentUser == null) {
                redirect(exchange, "/rescueroute/login");
                return;
            }

            String action = params.getOrDefault("action", "");
            switch (action) {
                case "register_emergency":
                    if (!currentUser.isCitizen() && !currentUser.isAdmin()) {
                        flashError = "Access Denied: Rescue team members cannot report new emergencies.";
                    } else {
                        handleRegisterEmergency(params, currentUser);
                    }
                    break;

                case "add_resource":
                    if (!currentUser.isAdmin()) {
                        flashError = "Access Denied: Only Admins can register rescue resources.";
                    } else {
                        handleAddResource(params);
                    }
                    break;

                case "publish_alert":
                    if (!currentUser.isAdmin()) {
                        flashError = "Access Denied: Only Admins can publish disaster alerts.";
                    } else {
                        handlePublishAlert(params, currentUser);
                    }
                    break;

                case "allocate":
                    if (!currentUser.isAdmin()) {
                        flashError = "Access Denied: Only Admins can trigger resource allocation.";
                    } else {
                        handleAllocate();
                    }
                    break;

                case "complete_emergency":
                    if (currentUser.isCitizen()) {
                        flashError = "Access Denied: Citizens cannot complete emergencies.";
                    } else {
                        handleCompleteEmergency(params, currentUser);
                    }
                    break;

                case "approve_rescue_team":
                    if (!currentUser.isAdmin()) {
                        flashError = "Access Denied: Only Admins can approve rescue team registrations.";
                    } else {
                        handleApproveRescueTeam(params, currentUser);
                    }
                    break;

                case "verify_emergency_report":
                    if (!currentUser.isAdmin()) {
                        flashError = "Access Denied: Only Admins can verify or reject emergency reports.";
                    } else {
                        handleVerifyEmergencyReport(params, currentUser);
                    }
                    break;

                default:
                    flashError = "Unknown action requested: " + action;
            }

            redirect(exchange, "/rescueroute/dashboard");
        }

        private synchronized void handleGet(HttpExchange exchange, String path) throws IOException {
            User currentUser = getSessionUser(exchange);

            if (path.endsWith("/login") || path.endsWith("/register")) {
                if (currentUser != null) {
                    redirect(exchange, "/rescueroute/dashboard");
                    return;
                }
                String query = exchange.getRequestURI().getQuery();
                String tab = "signin";
                if (path.endsWith("/register") || (query != null && query.contains("tab=register"))) {
                    tab = "register";
                }
                sendHtml(exchange, renderLoginPage(tab));
                return;
            }

            if (path.endsWith("/logout")) {
                clearCookie(exchange, "RESCUEROUTE_SESSION");
                flashSuccess = "You have been safely logged out. Session invalidated.";
                redirect(exchange, "/rescueroute/login");
                return;
            }

            if (currentUser == null) {
                redirect(exchange, "/rescueroute/login");
                return;
            }

            sendHtml(exchange, renderDashboard(currentUser));
        }

        private void handleRegister(HttpExchange exchange, Map<String, String> params) throws IOException {
            String fullName = params.getOrDefault("fullName", "").trim();
            String username = params.getOrDefault("username", "").trim().toLowerCase();
            String email = params.getOrDefault("email", "").trim().toLowerCase();
            String aadhaar = params.getOrDefault("aadhaar", "").trim();
            String password = params.getOrDefault("password", "");
            String confirmPassword = params.getOrDefault("confirmPassword", "");
            String roleStr = params.getOrDefault("role", "");

            UserRole role = UserRole.fromString(roleStr);
            try {
                DataStore.getInstance().registerUser(fullName, username, email, aadhaar, password, confirmPassword, role);
                if (role == UserRole.CITIZEN) {
                    flashSuccess = "Registration successful for " + fullName + "! You can now sign in with your credentials.";
                } else {
                    flashSuccess = "Registration submitted! Your Rescue Team account (" + username +
                            ") is pending Admin approval and unit assignment before sign-in is enabled.";
                }
                redirect(exchange, "/rescueroute/login?tab=signin");
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
                redirect(exchange, "/rescueroute/login?tab=register");
            }
        }

        private void handleLogin(HttpExchange exchange, Map<String, String> params) throws IOException {
            String identifier = params.getOrDefault("identifier", params.getOrDefault("username", "")).trim();
            String password = params.getOrDefault("password", "");

            try {
                User user = DataStore.getInstance().authenticate(identifier, password);
                String token = UUID.randomUUID().toString();
                activeSessions.put(token, user.getUsername());
                setCookie(exchange, "RESCUEROUTE_SESSION", token);
                flashSuccess = "Welcome back, " + user.getFullName() + "!";
                redirect(exchange, "/rescueroute/dashboard");
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
                redirect(exchange, "/rescueroute/login?tab=signin");
            }
        }

        private void handleApproveRescueTeam(Map<String, String> params, User currentUser) {
            String targetUsername = params.getOrDefault("targetUsername", params.getOrDefault("username", "")).trim().toLowerCase();
            String assignedUnitId = params.getOrDefault("assignedUnitId", params.getOrDefault("unitId", "")).trim();

            try {
                DataStore.getInstance().approveRescueTeam(targetUsername, assignedUnitId, currentUser);
                flashSuccess = "Rescue Team member [" + targetUsername + "] approved successfully and assigned to Unit [" + assignedUnitId + "].";
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void handleRegisterEmergency(Map<String, String> params, User currentUser) {
            EmergencyType type = EmergencyType.fromString(params.get("type"));
            Severity severity = Severity.fromString(params.get("severity"));
            String location = params.getOrDefault("location", "").trim();
            String peopleStr = params.getOrDefault("peopleAffected", "1");
            String description = params.getOrDefault("description", "").trim();

            if (type == null) { flashError = "Please select a valid emergency type."; return; }
            if (location.isEmpty()) { flashError = "Incident location cannot be empty."; return; }
            if (severity == null) { flashError = "Please select a valid severity level."; return; }

            int people = 1;
            try {
                people = Integer.parseInt(peopleStr);
                if (people < 1) { flashError = "People affected must be at least 1."; return; }
            } catch (Exception e) {
                flashError = "People affected must be a valid number."; return;
            }

            try {
                EmergencyRequest req = DataStore.getInstance().registerEmergency(type, location, severity, people, description, currentUser);
                flashSuccess = "Emergency request [" + req.getId() + "] submitted successfully! Status initialized to PENDING with PENDING_VERIFICATION.";
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void handleVerifyEmergencyReport(Map<String, String> params, User currentUser) {
            String emergencyId = params.getOrDefault("emergencyId", "").trim();
            String actionType = params.getOrDefault("action_type", params.getOrDefault("actionType", "")).trim();
            String note = params.getOrDefault("verificationNote", "").trim();

            if (emergencyId.isEmpty()) {
                flashError = "Emergency ID is required.";
                return;
            }

            try {
                DataStore.getInstance().verifyEmergencyReport(emergencyId, actionType, note, currentUser);
                if ("under_verification".equalsIgnoreCase(actionType) || "mark_under_verification".equalsIgnoreCase(actionType)) {
                    flashSuccess = "Incident [" + emergencyId + "] is now marked as UNDER_VERIFICATION.";
                } else if ("verify".equalsIgnoreCase(actionType) || "verified".equalsIgnoreCase(actionType)) {
                    flashSuccess = "Incident [" + emergencyId + "] successfully VERIFIED! It is now eligible for automatic resource allocation.";
                } else if ("reject".equalsIgnoreCase(actionType) || "rejected".equalsIgnoreCase(actionType)) {
                    flashSuccess = "Incident [" + emergencyId + "] has been REJECTED. It is strictly excluded from resource allocation.";
                } else {
                    flashSuccess = "Verification status updated for [" + emergencyId + "].";
                }
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void handleAddResource(Map<String, String> params) {
            ResourceType type = ResourceType.fromString(params.get("type"));
            String location = params.getOrDefault("location", "").trim();
            String operator = params.getOrDefault("operatorUsername", "rescueteam1").trim();

            if (type == null) { flashError = "Please select a valid resource type."; return; }
            if (location.isEmpty()) { flashError = "Station base location cannot be empty."; return; }

            try {
                Resource r = DataStore.getInstance().addResource(type, location, operator);
                flashSuccess = "Resource Unit [" + r.getId() + " - " + type.getDisplayName() + "] added to fleet.";
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void handlePublishAlert(Map<String, String> params, User currentUser) {
            String title = params.getOrDefault("title", "").trim();
            Severity severity = Severity.fromString(params.get("severity"));
            String affectedArea = params.getOrDefault("affectedArea", "").trim();
            String message = params.getOrDefault("message", "").trim();

            if (title.isEmpty()) { flashError = "Alert title cannot be empty."; return; }
            if (severity == null) { flashError = "Please select an alert severity."; return; }
            if (affectedArea.isEmpty()) { flashError = "Affected area cannot be empty."; return; }
            if (message.isEmpty()) { flashError = "Advisory message cannot be empty."; return; }

            try {
                DisasterAlert a = DataStore.getInstance().publishAlert(title, severity, affectedArea, message, currentUser.getUsername());
                flashSuccess = "Disaster Alert [" + a.getId() + "] published to public advisory board.";
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void handleAllocate() {
            List<String> logs = DataStore.getInstance().runAllocation();
            flashSuccess = "Automatic allocation engine cycle completed. Dispatches persisted to MySQL database.";
        }

        private void handleCompleteEmergency(Map<String, String> params, User currentUser) {
            String emergencyId = params.get("emergencyId");
            if (emergencyId == null || emergencyId.trim().isEmpty()) return;

            try {
                DataStore.getInstance().completeEmergency(emergencyId.trim(), currentUser);
                flashSuccess = "Incident [" + emergencyId.trim() + "] marked as COMPLETED. Resource unit released to Available!";
            } catch (RescueRouteException e) {
                flashError = e.getMessage();
            }
        }

        private void redirect(HttpExchange exchange, String target) throws IOException {
            exchange.getResponseHeaders().set("Location", target);
            exchange.sendResponseHeaders(303, -1);
        }

        private void sendHtml(HttpExchange exchange, String html) throws IOException {
            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }

        private User getSessionUser(HttpExchange exchange) {
            String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
            if (cookieHeader != null) {
                String[] cookies = cookieHeader.split(";");
                for (String c : cookies) {
                    String[] parts = c.trim().split("=", 2);
                    if (parts.length == 2 && parts[0].equals("RESCUEROUTE_SESSION")) {
                        String username = activeSessions.get(parts[1]);
                        if (username != null) return DataStore.getInstance().getUser(username);
                    }
                }
            }
            return null;
        }

        private void setCookie(HttpExchange exchange, String name, String value) {
            exchange.getResponseHeaders().add("Set-Cookie", name + "=" + value + "; Path=/; HttpOnly");
        }

        private void clearCookie(HttpExchange exchange, String name) {
            exchange.getResponseHeaders().add("Set-Cookie", name + "=; Path=/; Expires=Thu, 01 Jan 1970 00:00:00 GMT");
        }

        private Map<String, String> parseFormData(String formData) {
            Map<String, String> map = new HashMap<>();
            if (formData == null || formData.isEmpty()) return map;
            String[] pairs = formData.split("&");
            for (String pair : pairs) {
                String[] parts = pair.split("=", 2);
                try {
                    String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8.name());
                    String val = parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8.name()) : "";
                    map.put(key, val);
                } catch (Exception ignored) {}
            }
            return map;
        }

        // =====================================================================
        // HTML RENDERERS
        // =====================================================================

        private String renderLoginPage(String activeTab) {
            StringBuilder sb = new StringBuilder();
            sb.append("<!DOCTYPE html><html lang='en'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'>");
            sb.append("<title>Authentication — RescueRoute</title><style>");
            sb.append(":root { --primary: #1e40af; --primary-hover: #1d4ed8; --danger: #dc2626; --danger-bg: #fee2e2; --warning: #d97706; --warning-bg: #fef3c7; --success: #15803d; --success-bg: #dcfce7; --radius: 10px; --border: #e2e8f0; --text-muted: #64748b; }");
            sb.append("* { box-sizing: border-box; margin: 0; padding: 0; }");
            sb.append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%); color: #0f172a; min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 2rem 1.25rem; }");
            sb.append(".auth-wrapper { width: 100%; max-width: 520px; }");
            sb.append(".brand-header { text-align: center; margin-bottom: 1.75rem; color: #ffffff; }");
            sb.append(".brand-logo { font-size: 2.75rem; }");
            sb.append(".brand-title { font-size: 1.65rem; font-weight: 700; }");
            sb.append(".brand-sub { font-size: 0.85rem; color: #94a3b8; margin-top: 0.25rem; }");
            sb.append(".card { background: #ffffff; border-radius: var(--radius); box-shadow: 0 10px 25px -5px rgba(0, 0, 0, 0.35); padding: 2rem; }");
            sb.append(".tab-switcher { display: flex; background: #f1f5f9; padding: 0.35rem; border-radius: 8px; margin-bottom: 1.5rem; gap: 0.35rem; }");
            sb.append(".tab-btn { flex: 1; padding: 0.65rem 0.5rem; font-size: 0.88rem; font-weight: 600; border: none; background: transparent; color: #64748b; border-radius: 6px; cursor: pointer; transition: all 0.2s; text-align: center; }");
            sb.append(".tab-btn.active { background: #ffffff; color: var(--primary); box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1); }");
            sb.append(".form-group { margin-bottom: 1.15rem; }");
            sb.append(".form-group label { display: block; font-size: 0.85rem; font-weight: 600; margin-bottom: 0.35rem; color: #334155; }");
            sb.append(".form-group input, .form-group select { width: 100%; padding: 0.68rem 0.85rem; border: 1px solid #cbd5e1; border-radius: 6px; font-size: 0.92rem; outline: none; background-color: #fff; }");
            sb.append(".form-group input:focus, .form-group select:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(30, 64, 175, 0.15); }");
            sb.append(".form-helper { font-size: 0.75rem; color: #64748b; margin-top: 0.3rem; line-height: 1.4; }");
            sb.append(".form-helper.privacy { background: #f8fafc; border: 1px solid #e2e8f0; padding: 0.5rem 0.65rem; border-radius: 4px; color: #475569; }");
            sb.append(".form-helper.info-note { background: #eff6ff; border: 1px solid #bfdbfe; padding: 0.5rem 0.65rem; border-radius: 4px; color: #1e40af; }");
            sb.append(".two-cols { display: grid; grid-template-columns: 1fr 1fr; gap: 0.85rem; }");
            sb.append(".btn-submit { width: 100%; padding: 0.75rem; background: var(--primary); color: #ffffff; font-size: 0.98rem; font-weight: 600; border: none; border-radius: 6px; cursor: pointer; transition: background 0.2s; margin-top: 0.75rem; }");
            sb.append(".btn-submit:hover { background: var(--primary-hover); }");
            sb.append(".switch-footer { margin-top: 1.25rem; text-align: center; font-size: 0.85rem; color: #64748b; padding-top: 1rem; border-top: 1px solid var(--border); }");
            sb.append(".switch-footer a { color: var(--primary); font-weight: 600; text-decoration: none; }");
            sb.append(".switch-footer a:hover { text-decoration: underline; }");
            sb.append(".alert-error { background: #fee2e2; color: #991b1b; padding: 0.75rem 1rem; border-radius: 6px; margin-bottom: 1.25rem; font-size: 0.875rem; }");
            sb.append(".alert-success { background: #dcfce7; color: #14532d; padding: 0.75rem 1rem; border-radius: 6px; margin-bottom: 1.25rem; font-size: 0.875rem; }");
            sb.append(".demo-box { margin-top: 1.5rem; padding-top: 1.25rem; border-top: 1px solid #e2e8f0; }");
            sb.append(".demo-title { font-size: 0.75rem; font-weight: 700; text-transform: uppercase; color: #64748b; margin-bottom: 0.75rem; display: flex; justify-content: space-between; }");
            sb.append(".demo-chip { display: flex; justify-content: space-between; align-items: center; padding: 0.5rem 0.65rem; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 6px; font-size: 0.8rem; cursor: pointer; margin-bottom: 0.4rem; }");
            sb.append(".demo-chip:hover { background: #f1f5f9; }");
            sb.append(".role-admin { background: #fee2e2; color: #dc2626; font-size:0.7rem; font-weight:700; padding:0.15rem 0.4rem; border-radius:4px; }");
            sb.append(".role-citizen { background: #e0f2fe; color: #0284c7; font-size:0.7rem; font-weight:700; padding:0.15rem 0.4rem; border-radius:4px; }");
            sb.append(".role-team { background: #fef3c7; color: #d97706; font-size:0.7rem; font-weight:700; padding:0.15rem 0.4rem; border-radius:4px; }");
            sb.append("</style></head><body><div class='auth-wrapper'>");
            sb.append("<div class='brand-header'><div class='brand-logo'>🚨</div><div class='brand-title'>RescueRoute</div><div class='brand-sub'>Emergency Response &amp; Resource Allocation System</div></div>");
            sb.append("<div class='card'>");

            if (flashError != null) {
                sb.append("<div class='alert-error'>⚠️ ").append(flashError).append("</div>");
                flashError = null;
            }
            if (flashSuccess != null) {
                sb.append("<div class='alert-success'>✅ ").append(flashSuccess).append("</div>");
                flashSuccess = null;
            }

            boolean isRegister = "register".equalsIgnoreCase(activeTab);

            sb.append("<div class='tab-switcher'>");
            sb.append("<button type='button' class='tab-btn ").append(isRegister ? "" : "active").append("' id='btnTabSignIn' onclick=\"switchTab('signin')\">Already have an account? <strong>Sign In</strong></button>");
            sb.append("<button type='button' class='tab-btn ").append(isRegister ? "active" : "").append("' id='btnTabRegister' onclick=\"switchTab('register')\">New User? <strong>Register</strong></button>");
            sb.append("</div>");

            // Section Sign In
            sb.append("<div id='sectionSignIn' style='display:").append(isRegister ? "none" : "block").append(";'>");
            sb.append("<form action='/rescueroute/login' method='POST' id='signInForm'>");
            sb.append("<input type='hidden' name='formType' value='signin'>");
            sb.append("<div class='form-group'><label for='identifier'>Username or Email Address *</label><input type='text' id='identifier' name='identifier' placeholder='e.g. citizen1 or rahul.sharma@example.com' required autofocus><div class='form-helper'>Enter either your registered username or verified email address.</div></div>");
            sb.append("<div class='form-group'><label for='password'>Password *</label><input type='password' id='password' name='password' placeholder='Enter password' required></div>");
            sb.append("<button type='submit' class='btn-submit' id='btnSignInSubmit'>Sign In to Portal →</button>");
            sb.append("<div class='switch-footer'>Don't have an account yet? <a href='javascript:void(0)' onclick=\"switchTab('register')\">New User? Register here</a></div></form>");

            // Demo chips
            sb.append("<div class='demo-box'><div class='demo-title'><span>Demo Accounts (Click to Auto-Fill)</span><span style='color:var(--success); font-weight:700;'>Persistent MySQL DB</span></div>");
            sb.append("<div class='demo-chip' onclick=\"fill('admin','admin123')\"><div><strong>admin</strong> (admin123)</div><span class='role-admin'>Admin</span></div>");
            sb.append("<div class='demo-chip' onclick=\"fill('citizen1','citizen123')\"><div><strong>citizen1</strong> (citizen123)</div><span class='role-citizen'>Citizen</span></div>");
            sb.append("<div class='demo-chip' onclick=\"fill('citizen2','citizen123')\"><div><strong>citizen2</strong> (citizen123)</div><span class='role-citizen'>Citizen</span></div>");
            sb.append("<div class='demo-chip' onclick=\"fill('rescueteam1','team123')\"><div><strong>rescueteam1</strong> (team123) — Unit RT-01</div><span class='role-team'>Rescue Team</span></div>");
            sb.append("<div class='demo-chip' onclick=\"fill('rescueteam2','team123')\"><div><strong>rescueteam2</strong> (team123) — Unit FE-01</div><span class='role-team'>Rescue Team</span></div>");
            sb.append("</div></div>");

            // Section Register
            sb.append("<div id='sectionRegister' style='display:").append(isRegister ? "block" : "none").append(";'>");
            sb.append("<form action='/rescueroute/login' method='POST' id='registerForm'>");
            sb.append("<input type='hidden' name='formType' value='register'>");
            sb.append("<div class='form-group'><label for='fullName'>Full Name *</label><input type='text' id='fullName' name='fullName' placeholder='e.g. Aarav Deshmukh' required></div>");
            sb.append("<div class='two-cols'>");
            sb.append("<div class='form-group'><label for='regUsername'>Username *</label><input type='text' id='regUsername' name='username' placeholder='e.g. aarav_d' minlength='3' maxlength='20' pattern='[a-zA-Z0-9_]+' required></div>");
            sb.append("<div class='form-group'><label for='regEmail'>Email Address *</label><input type='email' id='regEmail' name='email' placeholder='aarav@example.com' required></div>");
            sb.append("</div>");

            sb.append("<div class='form-group'><label for='regRole'>Role Selection *</label><select id='regRole' name='role' required onchange='onRoleChange(this.value)'>");
            sb.append("<option value='CITIZEN' selected>Citizen (Submit Requests &amp; View Public Alerts)</option>");
            sb.append("<option value='RESCUE_TEAM'>Rescue Team (Assigned Operations &amp; Mission Completion)</option>");
            sb.append("</select>");
            sb.append("<div id='teamApprovalNotice' class='form-helper info-note' style='display:none; margin-top:0.4rem;'>ℹ️ <strong>Administrator Approval Required:</strong> New Rescue Team accounts are created in a pending state. Central Dispatch (Admin) must approve the account and attach an operational resource unit before team logins are enabled.</div>");
            sb.append("</div>");

            sb.append("<div class='form-group'><label for='aadhaar'>Aadhaar Card Number <span id='aadhaarReqBadge' style='color:var(--danger); font-weight:600;'>* (Mandatory for Citizens)</span></label><input type='text' id='aadhaar' name='aadhaar' placeholder='12-digit fictional number (e.g. 987654321098)' maxlength='14'>");
            sb.append("<div class='form-helper privacy'>🔒 <strong>Aadhaar Privacy &amp; Security:</strong> Mandatory 12-digit number for Citizen registration (use fictional numbers for college demonstration). System displays strictly masked records (XXXXXXXX1234) and generates clean User IDs (CIT-xxx). Raw 12-digit numbers are never stored in plain text or logged.</div></div>");

            sb.append("<div class='two-cols'>");
            sb.append("<div class='form-group'><label for='regPassword'>Password *</label><input type='password' id='regPassword' name='password' placeholder='Min 6 characters' minlength='6' required></div>");
            sb.append("<div class='form-group'><label for='confirmPassword'>Confirm Password *</label><input type='password' id='confirmPassword' name='confirmPassword' placeholder='Re-enter password' minlength='6' required></div>");
            sb.append("</div>");

            sb.append("<button type='submit' class='btn-submit' id='btnRegisterSubmit'>Create Account →</button>");
            sb.append("<div class='switch-footer'>Already registered? <a href='javascript:void(0)' onclick=\"switchTab('signin')\">Already have an account? Sign In</a></div></form></div>");

            sb.append("</div></div>");

            // JavaScript
            sb.append("<script>");
            sb.append("function switchTab(t){");
            sb.append("var sIn=document.getElementById('sectionSignIn');var sReg=document.getElementById('sectionRegister');");
            sb.append("var bIn=document.getElementById('btnTabSignIn');var bReg=document.getElementById('btnTabRegister');");
            sb.append("if(t==='register'){sIn.style.display='none';sReg.style.display='block';bIn.classList.remove('active');bReg.classList.add('active');}");
            sb.append("else{sReg.style.display='none';sIn.style.display='block';bReg.classList.remove('active');bIn.classList.add('active');}");
            sb.append("}");
            sb.append("function fill(u,p){switchTab('signin');document.getElementById('identifier').value=u;document.getElementById('password').value=p;document.getElementById('btnSignInSubmit').focus();}");
            sb.append("function onRoleChange(r){document.getElementById('teamApprovalNotice').style.display=(r==='RESCUE_TEAM'?'block':'none');document.getElementById('aadhaarReqBadge').innerHTML=(r==='CITIZEN'?'* (Mandatory for Citizens)':'<span style=\"color:var(--text-muted); font-weight:normal;\">(Optional for Rescue Team)</span>');}");
            sb.append("document.getElementById('registerForm').addEventListener('submit', function(e){");
            sb.append("var p1=document.getElementById('regPassword').value;var p2=document.getElementById('confirmPassword').value;");
            sb.append("if(p1!==p2){e.preventDefault();alert('Passwords do not match. Please verify your password entry.');return false;}");
            sb.append("var r=document.getElementById('regRole').value;var a=document.getElementById('aadhaar').value.trim();");
            sb.append("if(r==='CITIZEN'&&a.length===0){e.preventDefault();alert('Aadhaar Card Number is mandatory for Citizen registration (use 12-digit fictional number).');return false;}");
            sb.append("if(a.length>0){var cl=a.replace(/[\\s-]/g,'');if(!/^\\d{12}$/.test(cl)){e.preventDefault();alert('Aadhaar number must contain exactly 12 digits (fictional number).');return false;}}");
            sb.append("});");
            sb.append("</script></body></html>");
            return sb.toString();
        }

        private String renderDashboard(User currentUser) {
            DataStore ds = DataStore.getInstance();
            List<EmergencyRequest> emergencies = ds.getEmergenciesForUser(currentUser);
            List<Resource> resources = ds.getResourcesForUser(currentUser);
            List<DisasterAlert> alerts = currentUser.isAdmin() ? ds.getAllAlerts() : ds.getActiveAlerts();
            List<User> pendingTeams = currentUser.isAdmin() ? ds.getPendingRescueTeams() : Collections.emptyList();
            Map<String, Integer> stats = ds.calculateStats(currentUser);
            List<String> allocationLogs = ds.getRecentAllocationLogs();

            StringBuilder sb = new StringBuilder();
            sb.append("<!DOCTYPE html><html lang='en'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'>");
            sb.append("<title>RescueRoute — ").append(currentUser.getRole().getDisplayName()).append(" Portal</title><style>");
            sb.append(":root { --primary: #1e40af; --primary-hover: #1d4ed8; --danger: #dc2626; --danger-bg: #fee2e2; --warning: #d97706; --warning-bg: #fef3c7; --success: #15803d; --success-bg: #dcfce7; --bg-page: #f8fafc; --bg-card: #ffffff; --text-main: #0f172a; --text-muted: #64748b; --border: #e2e8f0; --radius: 8px; }");
            sb.append("* { box-sizing: border-box; margin: 0; padding: 0; }");
            sb.append("body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background-color: var(--bg-page); color: var(--text-main); line-height: 1.5; padding-bottom: 3.5rem; }");
            sb.append(".navbar { background-color: #0f172a; color: #ffffff; padding: 0.9rem 1.75rem; display: flex; justify-content: space-between; align-items: center; box-shadow: 0 2px 4px rgba(0,0,0,0.1); }");
            sb.append(".brand { font-size: 1.25rem; font-weight: 700; display: flex; align-items: center; gap: 0.5rem; }");
            sb.append(".tagline { font-size: 0.75rem; color: #94a3b8; }");
            sb.append(".nav-right { display: flex; align-items: center; gap: 1rem; }");
            sb.append(".user-pill { display: flex; align-items: center; gap: 0.6rem; background: #1e293b; padding: 0.4rem 0.8rem; border-radius: 9999px; font-size: 0.85rem; color: #f1f5f9; }");
            sb.append(".container { max-width: 1200px; margin: 1.5rem auto; padding: 0 1.25rem; }");
            sb.append(".subnav { display: flex; gap: 0.75rem; margin-bottom: 1.5rem; border-bottom: 1px solid var(--border); padding-bottom: 0.75rem; flex-wrap: wrap; }");
            sb.append(".subnav-link { text-decoration: none; color: var(--text-muted); font-size: 0.88rem; font-weight: 600; padding: 0.45rem 0.85rem; border-radius: 6px; transition: 0.15s; }");
            sb.append(".subnav-link:hover, .subnav-link.active { color: var(--primary); background: #eff6ff; }");
            sb.append(".stats-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); gap: 1rem; margin-bottom: 1.75rem; }");
            sb.append(".stat-card { background: var(--bg-card); border: 1px solid var(--border); border-radius: var(--radius); padding: 1.2rem; display: flex; align-items: center; gap: 1rem; box-shadow: 0 1px 3px rgba(0,0,0,0.05); }");
            sb.append(".stat-icon { font-size: 1.75rem; width: 48px; height: 48px; border-radius: 8px; display: flex; align-items: center; justify-content: center; background: #f1f5f9; }");
            sb.append(".stat-val { font-size: 1.6rem; font-weight: 700; line-height: 1; }");
            sb.append(".stat-lbl { font-size: 0.78rem; color: var(--text-muted); text-transform: uppercase; margin-top: 0.25rem; font-weight: 600; }");
            sb.append(".card { background: var(--bg-card); border: 1px solid var(--border); border-radius: var(--radius); box-shadow: 0 1px 3px rgba(0,0,0,0.05); margin-bottom: 1.75rem; overflow: hidden; }");
            sb.append(".card-header { padding: 0.9rem 1.25rem; background: #f8fafc; border-bottom: 1px solid var(--border); font-size: 1.05rem; font-weight: 600; display: flex; justify-content: space-between; align-items: center; }");
            sb.append(".card-body { padding: 1.25rem; }");
            sb.append(".two-col-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 1.5rem; margin-bottom: 1.75rem; }");
            sb.append("@media (max-width: 860px) { .two-col-grid { grid-template-columns: 1fr; } }");
            sb.append(".form-group { margin-bottom: 1rem; }");
            sb.append(".form-group label { display: block; font-size: 0.85rem; font-weight: 600; margin-bottom: 0.35rem; color: #334155; }");
            sb.append(".form-group input, .form-group select, .form-group textarea { width: 100%; padding: 0.6rem 0.75rem; border: 1px solid #cbd5e1; border-radius: 6px; font-size: 0.9rem; outline: none; background-color: #fff; font-family: inherit; }");
            sb.append(".form-group input:focus, .form-group select:focus, .form-group textarea:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(30, 64, 175, 0.15); }");
            sb.append(".btn { display: inline-flex; align-items: center; justify-content: center; gap: 0.4rem; padding: 0.55rem 1.15rem; font-size: 0.88rem; font-weight: 600; border-radius: 6px; border: none; cursor: pointer; text-decoration: none; }");
            sb.append(".btn-primary { background: var(--primary); color: #fff; }");
            sb.append(".btn-success { background: var(--success); color: #fff; }");
            sb.append(".btn-outline { background: transparent; color: #cbd5e1; border: 1px solid #475569; }");
            sb.append(".btn-sm { padding: 0.35rem 0.7rem; font-size: 0.8rem; }");
            sb.append(".table-responsive { width: 100%; overflow-x: auto; }");
            sb.append(".table { width: 100%; border-collapse: collapse; text-align: left; font-size: 0.88rem; }");
            sb.append(".table th { background: #f8fafc; padding: 0.75rem 1rem; border-bottom: 2px solid var(--border); color: #475569; font-weight: 600; }");
            sb.append(".table td { padding: 0.75rem 1rem; border-bottom: 1px solid var(--border); vertical-align: middle; }");
            sb.append(".table tr:hover td { background: #f8fafc; }");
            sb.append(".badge { display: inline-block; padding: 0.2rem 0.55rem; border-radius: 9999px; font-size: 0.75rem; font-weight: 600; text-transform: uppercase; }");
            sb.append(".badge-admin { background: #fee2e2; color: #dc2626; }");
            sb.append(".badge-citizen { background: #e0f2fe; color: #0284c7; }");
            sb.append(".badge-team { background: #fef3c7; color: #d97706; }");
            sb.append(".badge-high { background: var(--danger-bg); color: var(--danger); }");
            sb.append(".badge-medium { background: var(--warning-bg); color: var(--warning); }");
            sb.append(".badge-low { background: #e0f2fe; color: #0284c7; }");
            sb.append(".badge-pending { background: var(--warning-bg); color: var(--warning); }");
            sb.append(".badge-assigned { background: #dbeafe; color: var(--primary); }");
            sb.append(".badge-completed { background: var(--success-bg); color: var(--success); }");
            sb.append(".badge-available { background: var(--success-bg); color: var(--success); }");
            sb.append(".badge-verif-pending { background: #fef3c7; color: #b45309; }");
            sb.append(".badge-verif-under { background: #e0f2fe; color: #0369a1; }");
            sb.append(".badge-verif-verified { background: #dcfce7; color: #15803d; }");
            sb.append(".badge-verif-rejected { background: #fee2e2; color: #b91c1c; }");
            sb.append(".badge-urgent { background: #fee2e2; color: #b91c1c; font-weight:700; border: 1px solid #fca5a5; }");
            sb.append(".warning-tag { display: inline-block; padding: 0.2rem 0.45rem; background: #fff7ed; color: #c2410c; border: 1px solid #fed7aa; border-radius: 4px; font-size: 0.76rem; font-weight: 600; margin-top: 0.25rem; }");
            sb.append(".alert { padding: 0.85rem 1.25rem; border-radius: 6px; margin-bottom: 1.5rem; font-size: 0.9rem; }");
            sb.append(".alert-success { background: var(--success-bg); color: #14532d; border: 1px solid #bbf7d0; }");
            sb.append(".alert-error { background: var(--danger-bg); color: #991b1b; border: 1px solid #fecaca; }");
            sb.append(".alert-info { background: #e0f2fe; color: #075985; border: 1px solid #bae6fd; }");
            sb.append(".alert-card { border-left: 4px solid var(--primary); padding: 1rem 1.25rem; background: #ffffff; border-radius: 6px; margin-bottom: 1rem; box-shadow: 0 1px 3px rgba(0,0,0,0.05); border-top:1px solid var(--border); border-right:1px solid var(--border); border-bottom:1px solid var(--border); }");
            sb.append(".alert-card.high { border-left-color: var(--danger); background: #fffdfd; }");
            sb.append(".alert-card.medium { border-left-color: var(--warning); }");
            sb.append(".alert-card.low { border-left-color: #0284c7; }");
            sb.append(".alert-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.35rem; }");
            sb.append(".alert-title { font-weight: 700; font-size: 0.98rem; }");
            sb.append(".alert-body { font-size: 0.875rem; color: #334155; line-height: 1.5; }");
            sb.append(".alert-meta { font-size: 0.75rem; color: var(--text-muted); margin-top: 0.4rem; }");
            sb.append(".log-box { background: #0f172a; color: #38bdf8; padding: 1rem; border-radius: 6px; font-family: monospace; font-size: 0.82rem; margin-top: 0.5rem; max-height: 220px; overflow-y: auto; }");
            sb.append("</style></head><body>");

            // Navbar
            sb.append("<header class='navbar'><div class='brand'><span>🚨</span><div>RescueRoute<div class='tagline'>Dynamic Emergency Response &amp; Resource Allocation</div></div></div>");
            sb.append("<div class='nav-right'><div class='user-pill'><span>👤</span><span><strong>").append(currentUser.getFullName()).append("</strong></span>");
            if (currentUser.getUserId() != null) sb.append("<span style='font-size:0.75rem; color:#94a3b8;'>[").append(currentUser.getUserId()).append("]</span>");
            if (currentUser.isAdmin()) sb.append("<span class='badge badge-admin'>Admin</span>");
            else if (currentUser.isCitizen()) sb.append("<span class='badge badge-citizen'>Citizen</span>");
            else sb.append("<span class='badge badge-team'>Rescue Team</span>");
            if (currentUser.getAadhaarMasked() != null) sb.append("<span style='font-size:0.7rem; background:#334155; color:#cbd5e1; padding:0.15rem 0.45rem; border-radius:4px;'>🔒 ").append(currentUser.getAadhaarMasked()).append("</span>");
            sb.append("</div>");
            sb.append("<form action='/rescueroute/logout' method='POST' style='margin:0;'><button type='submit' class='btn btn-outline btn-sm'>Logout ⎋</button></form></div></header>");

            sb.append("<div class='container'>");

            // Navigation Bar Strictly by Role
            long pendingVerifCount = emergencies.stream().filter(EmergencyRequest::isPendingVerification).count();
            sb.append("<nav class='subnav'>");
            if (currentUser.isCitizen()) {
                sb.append("<a href='#alerts' class='subnav-link active'>📢 Disaster Alerts</a>");
                sb.append("<a href='#report-emergency' class='subnav-link'>🚨 Report Emergency</a>");
                sb.append("<a href='#my-requests' class='subnav-link'>📋 My Requests</a>");
            } else if (currentUser.isRescueTeam()) {
                sb.append("<a href='#my-assigned' class='subnav-link active'>🎯 My Assigned Emergencies</a>");
                sb.append("<a href='#task-details' class='subnav-link'>📑 Task Details</a>");
            } else {
                sb.append("<a href='#overview' class='subnav-link active'>📊 System Dashboard</a>");
                sb.append("<a href='#verify-reports' class='subnav-link'>🔍 Verify Reports <span class='badge badge-verif-pending' style='font-size:0.7rem; padding:0.1rem 0.45rem;'>").append(pendingVerifCount).append("</span></a>");
                sb.append("<a href='#disaster-alerts' class='subnav-link'>📢 Disaster Alerts</a>");
                sb.append("<a href='#emergency-management' class='subnav-link'>🚨 Emergency Requests</a>");
                sb.append("<a href='#fleet-resources' class='subnav-link'>🚒 Fleet Resources</a>");
                sb.append("<a href='#resource-allocation' class='subnav-link'>⚡ Resource Allocation</a>");
            }
            sb.append("</nav>");

            // Flash Messages
            if (flashSuccess != null) {
                sb.append("<div class='alert alert-success'>✅ ").append(flashSuccess).append("</div>");
                flashSuccess = null;
            }
            if (flashError != null) {
                sb.append("<div class='alert alert-error'>⚠️ ").append(flashError).append("</div>");
                flashError = null;
            }
            if (flashInfo != null) {
                sb.append("<div class='alert alert-info'>ℹ️ ").append(flashInfo).append("</div>");
                flashInfo = null;
            }

            // 1. CITIZEN VIEW
            if (currentUser.isCitizen()) {
                List<EmergencyRequest> myRequests = emergencies;

                // Citizen Alerts
                sb.append("<div class='card' id='alerts'><div class='card-header'><span>📢 Published Disaster &amp; Emergency Alerts (").append(alerts.size()).append(")</span><span style='font-size:0.75rem; color:var(--text-muted);'>Real-Time Public Safety Warnings</span></div><div class='card-body'>");
                if (alerts.isEmpty()) {
                    sb.append("<div style='text-align:center; padding: 1.5rem; color: var(--text-muted);'>No active disaster alerts currently issued.</div>");
                } else {
                    for (DisasterAlert a : alerts) {
                        String sevClass = a.getSeverity() == Severity.HIGH ? "high" : (a.getSeverity() == Severity.MEDIUM ? "medium" : "low");
                        sb.append("<div class='alert-card ").append(sevClass).append("'><div class='alert-head'>");
                        sb.append("<span class='alert-title'>").append(a.getTitle()).append("</span>");
                        if (a.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High Alert</span>");
                        else if (a.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Advisory</span>");
                        else sb.append("<span class='badge badge-low'>Notice</span>");
                        sb.append("</div><div class='alert-body'>").append(a.getMessage()).append("</div>");
                        sb.append("<div class='alert-meta'>📍 Affected Area: <strong>").append(a.getAffectedArea()).append("</strong> | Issued: ").append(a.getPublishedAt()).append("</div></div>");
                    }
                }
                sb.append("</div></div>");

                // Citizen Report Form
                sb.append("<div class='card' id='report-emergency'><div class='card-header'><span>🚨 Submit New Emergency Request</span></div><div class='card-body'>");
                sb.append("<form action='/rescueroute/dashboard' method='POST'><input type='hidden' name='action' value='register_emergency'>");
                sb.append("<div class='form-group'><label for='type'>Emergency Incident Type *</label><select id='type' name='type' required>");
                sb.append("<option value='' disabled selected>-- Select Incident Type --</option>");
                for (EmergencyType et : EmergencyType.values()) {
                    sb.append("<option value='").append(et.name()).append("'>").append(et.getDisplayName()).append("</option>");
                }
                sb.append("</select></div>");
                sb.append("<div class='form-group'><label for='location'>Exact Incident Location / Landmark *</label><input type='text' id='location' name='location' placeholder='e.g. Sector 4 Industrial Park, Pune' required></div>");
                sb.append("<div class='form-group'><label for='description'>Incident Description / Situation Narrative <span style='font-size:0.75rem; color:var(--text-muted); font-weight:normal;'>(Optional)</span></label><textarea id='description' name='description' rows='2' placeholder='Provide any helpful details (e.g. landmark, smoke color, trapped individuals, water level)...'></textarea></div>");
                sb.append("<div style='display: grid; grid-template-columns: 1fr 1fr; gap: 1rem;'>");
                sb.append("<div class='form-group'><label for='severity'>Severity Level *</label><select id='severity' name='severity' required>");
                sb.append("<option value='' disabled selected>-- Severity --</option>");
                for (Severity s : Severity.values()) {
                    sb.append("<option value='").append(s.name()).append("'>").append(s.getDisplayName()).append(" (Priority ").append(s.getPriorityValue()).append(")</option>");
                }
                sb.append("</select></div>");
                sb.append("<div class='form-group'><label for='peopleAffected'>Number of People Affected *</label><input type='number' id='peopleAffected' name='peopleAffected' min='1' value='1' required></div>");
                sb.append("</div><button type='submit' class='btn btn-primary' style='width: 100%; margin-top: 0.25rem;'>🚨 Submit Emergency Request</button></form></div></div>");

                // Citizen Requests Table
                sb.append("<div class='card' id='my-requests'><div class='card-header'><span>📋 My Submitted Requests (").append(myRequests.size()).append(")</span><span style='font-size:0.75rem; color:var(--text-muted);'>Only requests reported by ").append(currentUser.getUsername()).append("</span></div>");
                sb.append("<div class='card-body' style='padding:0;'><div class='table-responsive'><table class='table'><thead><tr>");
                sb.append("<th>Request ID</th><th>Incident Type</th><th>Location &amp; Narrative</th><th>Severity &amp; Affected</th><th>Submitted At</th><th>Verification Status</th><th>Dispatch Status</th><th>Admin Decision Notes</th><th>Assigned Resource Details</th></tr></thead><tbody>");
                if (myRequests.isEmpty()) {
                    sb.append("<tr><td colspan='9' style='text-align:center; padding: 2.5rem; color: var(--text-muted);'>You have not submitted any emergency requests yet.</td></tr>");
                } else {
                    for (EmergencyRequest e : myRequests) {
                        sb.append("<tr><td><strong>").append(e.getId()).append("</strong></td><td>").append(e.getType().getDisplayName()).append("</td><td>");
                        sb.append("<strong>").append(e.getLocation()).append("</strong>");
                        if (e.getDescription() != null && !e.getDescription().isEmpty()) {
                            sb.append("<div style='font-size:0.78rem; color:#475569; margin-top:2px;'>📝 ").append(e.getDescription()).append("</div>");
                        }
                        sb.append("</td><td>");
                        if (e.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High</span>");
                        else if (e.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Medium</span>");
                        else sb.append("<span class='badge badge-low'>Low</span>");
                        sb.append("<div style='font-size:0.75rem; color:var(--text-muted); margin-top:2px;'>").append(e.getPeopleAffected()).append(" affected</div></td>");
                        sb.append("<td><span style='font-size:0.8rem;'>").append(e.getReportedAt()).append("</span></td><td>");
                        if (e.isPendingVerification()) sb.append("<span class='badge badge-verif-pending'>⏳ Pending Review</span>");
                        else if (e.isUnderVerification()) sb.append("<span class='badge badge-verif-under'>🔍 Under Review</span>");
                        else if (e.isVerified()) sb.append("<span class='badge badge-verif-verified'>✅ Verified</span>");
                        else sb.append("<span class='badge badge-verif-rejected'>❌ Rejected</span>");
                        sb.append("</td><td>");
                        if (e.isPending()) sb.append("<span class='badge badge-pending'>Pending</span>");
                        else if (e.isAssigned()) sb.append("<span class='badge badge-assigned'>Assigned</span>");
                        else sb.append("<span class='badge badge-completed'>Completed</span>");
                        sb.append("</td><td>");
                        if (e.getVerificationNote() != null && !e.getVerificationNote().isEmpty()) {
                            sb.append("<span style='font-size:0.82rem; font-weight:600;'>").append(e.getVerificationNote()).append("</span>");
                        } else if (e.isRejected()) {
                            sb.append("<span style='font-size:0.82rem; color:var(--danger);'>Report rejected by dispatcher</span>");
                        } else {
                            sb.append("<span style='color: var(--text-muted);'>&mdash;</span>");
                        }
                        sb.append("</td><td>");
                        if (e.getAssignedResourceName() != null) {
                            sb.append("<strong>").append(e.getAssignedResourceName()).append("</strong><div style='font-size:0.75rem; color:var(--text-muted);'>Unit Dispatched &amp; En Route</div>");
                        } else if (e.isRejected()) {
                            sb.append("<span style='color: var(--danger); font-size: 0.8rem; font-weight:600;'>Not Eligible for Resource Dispatch</span>");
                        } else if (e.isVerified()) {
                            sb.append("<span style='color: var(--warning); font-size: 0.82rem; font-weight: 600;'>⏳ Awaiting Fleet Allocation</span>");
                        } else {
                            sb.append("<span style='color: var(--text-muted); font-size: 0.8rem;'>Pending Verification Review</span>");
                        }
                        sb.append("</td></tr>");
                    }
                }
                sb.append("</tbody></table></div></div></div>");
            }

            // 2. RESCUE TEAM VIEW
            else if (currentUser.isRescueTeam()) {
                List<EmergencyRequest> assignedToTeam = emergencies;

                sb.append("<div class='card' id='my-assigned'><div class='card-header'><span>🎯 My Assigned Emergencies (").append(assignedToTeam.size()).append(")</span><span style='font-size:0.75rem; color:var(--text-muted);'>Assigned to Unit: ").append(currentUser.getAssignedUnitId() != null ? currentUser.getAssignedUnitId() : "Unassigned").append(" (").append(currentUser.getUsername()).append(")</span></div>");
                sb.append("<div class='card-body' style='padding:0;'><div class='table-responsive'><table class='table'><thead><tr>");
                sb.append("<th>Incident ID</th><th>Incident Type</th><th>Target Location</th><th>Severity</th><th>People Affected</th><th>Assigned Unit</th><th>Current Status</th><th>Action</th></tr></thead><tbody>");
                if (assignedToTeam.isEmpty()) {
                    sb.append("<tr><td colspan='8' style='text-align:center; padding: 2.5rem; color: var(--text-muted);'>No emergencies are currently assigned to your rescue unit.</td></tr>");
                } else {
                    for (EmergencyRequest e : assignedToTeam) {
                        sb.append("<tr><td><strong>").append(e.getId()).append("</strong></td><td>").append(e.getType().getDisplayName()).append("</td><td>").append(e.getLocation()).append("</td><td>");
                        if (e.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High</span>");
                        else if (e.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Medium</span>");
                        else sb.append("<span class='badge badge-low'>Low</span>");
                        sb.append("</td><td>").append(e.getPeopleAffected()).append("</td><td><strong>").append(e.getAssignedResourceName() != null ? e.getAssignedResourceName() : "&mdash;").append("</strong></td><td>");
                        if (e.isPending()) sb.append("<span class='badge badge-pending'>Pending</span>");
                        else if (e.isAssigned()) sb.append("<span class='badge badge-assigned'>Assigned</span>");
                        else sb.append("<span class='badge badge-completed'>Completed</span>");
                        sb.append("</td><td>");
                        if (e.isAssigned()) {
                            sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0;'><input type='hidden' name='action' value='complete_emergency'><input type='hidden' name='emergencyId' value='").append(e.getId()).append("'>");
                            sb.append("<button type='submit' class='btn btn-sm btn-success' onclick=\"return confirm('Confirm mission completion for incident ").append(e.getId()).append("? This will release unit back to Available.');\">✓ Mark Completed</button></form>");
                        } else {
                            sb.append("<span style='color: var(--success); font-weight: 600; font-size: 0.8rem;'>✓ Finished</span>");
                        }
                        sb.append("</td></tr>");
                    }
                }
                sb.append("</tbody></table></div></div></div>");

                // Task Details Section
                sb.append("<div class='card' id='task-details'><div class='card-header'><span>📑 Operational Task Details &amp; Field Instructions</span></div><div class='card-body'>");
                if (assignedToTeam.isEmpty()) {
                    sb.append("<div style='color: var(--text-muted); padding: 1rem 0;'>No operational tasks assigned. Stand by at base station.</div>");
                } else {
                    for (EmergencyRequest e : assignedToTeam) {
                        sb.append("<div style='background:#f8fafc; border:1px solid var(--border); border-radius:6px; padding:1.1rem; margin-bottom:1rem;'>");
                        sb.append("<div style='display:flex; justify-content:space-between; align-items:center; margin-bottom:0.4rem;'>");
                        sb.append("<h4 style='font-size:1.05rem; color:#0f172a;'>Incident ").append(e.getId()).append(" &mdash; ").append(e.getType().getDisplayName()).append("</h4>");
                        if (e.isAssigned()) sb.append("<span class='badge badge-assigned'>In Progress</span>");
                        else sb.append("<span class='badge badge-completed'>Completed</span>");
                        sb.append("</div><div style='font-size:0.875rem; color:#334155; line-height:1.6;'>");
                        sb.append("• <strong>Location:</strong> ").append(e.getLocation()).append("<br>");
                        sb.append("• <strong>Urgency Level:</strong> ").append(e.getSeverity().getDisplayName()).append(" (Priority ").append(e.getSeverity().getPriorityValue()).append(")<br>");
                        sb.append("• <strong>Individuals Requiring Assistance:</strong> ").append(e.getPeopleAffected()).append("<br>");
                        sb.append("• <strong>Deployed Vehicle/Equipment:</strong> ").append(e.getAssignedResourceName() != null ? e.getAssignedResourceName() : "&mdash;").append("<br>");
                        sb.append("• <strong>Protocol:</strong> Secure incident perimeter, triage individuals affected, coordinate with central dispatch.");
                        sb.append("</div></div>");
                    }
                }
                sb.append("</div></div>");
            }

            // 3. ADMIN VIEW
            else {
                int totalEmg = emergencies.size();
                long pendingCount = emergencies.stream().filter(EmergencyRequest::isPending).count();
                long assignedCount = emergencies.stream().filter(EmergencyRequest::isAssigned).count();
                long completedCount = emergencies.stream().filter(EmergencyRequest::isCompleted).count();
                long pendingVerificationCount = emergencies.stream().filter(EmergencyRequest::isPendingVerification).count();
                long verifiedCount = emergencies.stream().filter(EmergencyRequest::isVerified).count();
                int totalRes = resources.size();
                long availRes = resources.stream().filter(Resource::isAvailable).count();

                // Stats Grid
                sb.append("<div class='stats-grid' id='overview'>");
                sb.append("<div class='stat-card'><div class='stat-icon'>📋</div><div><div class='stat-val'>").append(totalEmg).append("</div><div class='stat-lbl'>Total Incidents</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>⏳</div><div><div class='stat-val' style='color:var(--warning);'>").append(pendingVerificationCount).append("</div><div class='stat-lbl'>Awaiting Verification</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>🛡️</div><div><div class='stat-val' style='color:var(--success);'>").append(verifiedCount).append("</div><div class='stat-lbl'>Verified Reports</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>🔄</div><div><div class='stat-val' style='color:var(--primary);'>").append(assignedCount).append("</div><div class='stat-lbl'>Active Dispatches</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>✅</div><div><div class='stat-val' style='color:var(--success);'>").append(completedCount).append("</div><div class='stat-lbl'>Completed</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>🚒</div><div><div class='stat-val'>").append(totalRes).append("</div><div class='stat-lbl'>Fleet Size</div></div></div>");
                sb.append("<div class='stat-card'><div class='stat-icon'>🟢</div><div><div class='stat-val' style='color:var(--success);'>").append(availRes).append("</div><div class='stat-lbl'>Available Units</div></div></div>");
                sb.append("</div>");

                // Admin Pending Rescue Team Approvals
                if (!pendingTeams.isEmpty()) {
                    sb.append("<div class='card' id='pending-approvals' style='border-left: 4px solid var(--warning);'>");
                    sb.append("<div class='card-header' style='background:#fffbeb;'><span style='color:#92400e; font-weight:700;'>⏳ Pending Rescue Team Account Approvals (").append(pendingTeams.size()).append(")</span><span class='badge badge-pending'>Approval Required</span></div>");
                    sb.append("<div class='card-body' style='padding:0;'><div class='table-responsive'><table class='table'><thead><tr>");
                    sb.append("<th>User ID</th><th>Full Name</th><th>Username</th><th>Email Address</th><th>Assign Operational Resource Unit</th><th>Status</th></tr></thead><tbody>");
                    for (User p : pendingTeams) {
                        sb.append("<tr><td><strong>").append(p.getUserId()).append("</strong></td><td>").append(p.getFullName()).append("</td><td><code>").append(p.getUsername()).append("</code></td><td>").append(p.getEmail()).append("</td><td>");
                        sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0; display:flex; gap:0.5rem; align-items:center;'>");
                        sb.append("<input type='hidden' name='action' value='approve_rescue_team'>");
                        sb.append("<input type='hidden' name='targetUsername' value='").append(p.getUsername()).append("'>");
                        sb.append("<select name='assignedUnitId' required style='padding:0.4rem 0.6rem; font-size:0.85rem; border-radius:6px; border:1px solid #cbd5e1; background:#fff; min-width:220px;'><option value='' disabled selected>-- Select Resource Unit --</option>");
                        for (Resource r : resources) {
                            sb.append("<option value='").append(r.getId()).append("'>").append(r.getId()).append(" &mdash; ").append(r.getType().getDisplayName()).append(" (").append(r.getLocation()).append(")</option>");
                        }
                        sb.append("</select><button type='submit' class='btn btn-sm btn-success'>✓ Approve &amp; Assign</button></form></td><td><span class='badge badge-pending'>Awaiting Approval</span></td></tr>");
                    }
                    sb.append("</tbody></table></div></div></div>");
                }

                // Verification Desk Section (#verify-reports)
                sb.append("<div class='card' id='verify-reports' style='border-left: 4px solid #0284c7;'>");
                sb.append("<div class='card-header' style='background:#f0f9ff;'><span style='color:#0369a1; font-weight:700;'>📋 Emergency Report Verification Desk (").append(pendingVerificationCount).append(" Awaiting Review)</span><span style='font-size:0.8rem; color:var(--text-muted);'>Human-in-the-Loop Emergency Review &bull; Required Prior to Dispatch</span></div>");
                sb.append("<div class='card-body' style='padding:0;'><div class='table-responsive'><table class='table'><thead><tr>");
                sb.append("<th>Incident ID</th><th>Type</th><th>Location &amp; Narrative</th><th>Severity &amp; Affected</th><th>Citizen Reference</th><th>Submitted At</th><th>Verification Status</th><th>Preliminary Check Warnings</th><th>Admin Verification Notes</th><th>Verification Actions</th></tr></thead><tbody>");
                if (emergencies.isEmpty()) {
                    sb.append("<tr><td colspan='10' style='text-align:center; padding: 2rem; color: var(--text-muted);'>No emergency reports currently on file.</td></tr>");
                } else {
                    for (EmergencyRequest e : emergencies) {
                        sb.append("<tr><td><strong>").append(e.getId()).append("</strong></td><td>").append(e.getType().getDisplayName()).append("</td><td>");
                        sb.append("<strong>").append(e.getLocation()).append("</strong>");
                        if (e.getDescription() != null && !e.getDescription().isEmpty()) {
                            sb.append("<div style='font-size:0.75rem; color:#475569; margin-top:2px;'>📝 ").append(e.getDescription()).append("</div>");
                        }
                        sb.append("</td><td>");
                        if (e.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High</span>");
                        else if (e.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Medium</span>");
                        else sb.append("<span class='badge badge-low'>Low</span>");
                        sb.append("<div style='font-size:0.75rem; color:var(--text-muted); margin-top:2px;'>").append(e.getPeopleAffected()).append(" affected</div></td>");
                        sb.append("<td><strong>@").append(e.getReportedBy()).append("</strong>");
                        if (e.getReportedByUserId() != null) {
                            sb.append("<div style='font-size:0.75rem; color:#64748b;'>[").append(e.getReportedByUserId()).append("]</div>");
                        }
                        sb.append("</td><td><span style='font-size:0.8rem;'>").append(e.getReportedAt()).append("</span></td><td>");
                        if (e.isPendingVerification()) sb.append("<span class='badge badge-verif-pending'>⏳ PENDING</span>");
                        else if (e.isUnderVerification()) sb.append("<span class='badge badge-verif-under'>🔍 UNDER REVIEW</span>");
                        else if (e.isVerified()) sb.append("<span class='badge badge-verif-verified'>✅ VERIFIED</span>");
                        else sb.append("<span class='badge badge-verif-rejected'>❌ REJECTED</span>");
                        sb.append("</td><td>");
                        if (e.hasPreliminaryWarning()) {
                            sb.append("<div class='warning-tag'>").append(e.getPreliminaryWarning()).append("</div>");
                        } else {
                            sb.append("<span style='color:var(--success); font-size:0.8rem;'>✓ Checks Passed</span>");
                        }
                        if (e.getSeverity() == Severity.HIGH && !e.isVerified() && !e.isRejected()) {
                            sb.append("<div style='margin-top:3px;'><span class='badge badge-urgent'>🚨 URGENT REVIEW</span></div>");
                        }
                        sb.append("</td><td>");
                        if (e.getVerificationNote() != null && !e.getVerificationNote().isEmpty()) {
                            sb.append("<div style='font-size:0.8rem; font-weight:600;'>").append(e.getVerificationNote()).append("</div>");
                            if (e.getVerifiedBy() != null) {
                                sb.append("<div style='font-size:0.72rem; color:var(--text-muted);'>By @").append(e.getVerifiedBy()).append(" at ").append(e.getVerifiedAt()).append("</div>");
                            }
                        } else {
                            sb.append("<span style='color:var(--text-muted);'>&mdash;</span>");
                        }
                        sb.append("</td><td>");
                        if (e.isPendingVerification() || e.isUnderVerification()) {
                            sb.append("<div style='display:flex; flex-direction:column; gap:0.35rem; min-width:200px;'>");
                            if (e.isPendingVerification()) {
                                sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0; display:flex; gap:0.25rem;'>");
                                sb.append("<input type='hidden' name='action' value='verify_emergency_report'>");
                                sb.append("<input type='hidden' name='action_type' value='under_verification'>");
                                sb.append("<input type='hidden' name='emergencyId' value='").append(e.getId()).append("'>");
                                sb.append("<input type='text' name='verificationNote' placeholder='Optional note...' style='padding:0.25rem 0.4rem; font-size:0.75rem; border:1px solid #cbd5e1; border-radius:4px; flex:1;'>");
                                sb.append("<button type='submit' class='btn btn-sm' style='background:#0284c7; color:#fff; font-size:0.75rem; padding:0.25rem 0.5rem;'>🔍 Under Review</button></form>");
                            }
                            sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0; display:flex; gap:0.25rem;'>");
                            sb.append("<input type='hidden' name='action' value='verify_emergency_report'>");
                            sb.append("<input type='hidden' name='action_type' value='verify'>");
                            sb.append("<input type='hidden' name='emergencyId' value='").append(e.getId()).append("'>");
                            sb.append("<input type='text' name='verificationNote' placeholder='Verification note...' style='padding:0.25rem 0.4rem; font-size:0.75rem; border:1px solid #cbd5e1; border-radius:4px; flex:1;'>");
                            sb.append("<button type='submit' class='btn btn-sm btn-success' style='font-size:0.75rem; padding:0.25rem 0.5rem;'>✅ Verify Emergency</button></form>");

                            sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0; display:flex; gap:0.25rem;'>");
                            sb.append("<input type='hidden' name='action' value='verify_emergency_report'>");
                            sb.append("<input type='hidden' name='action_type' value='reject'>");
                            sb.append("<input type='hidden' name='emergencyId' value='").append(e.getId()).append("'>");
                            sb.append("<input type='text' name='verificationNote' placeholder='Rejection reason (required)...' required style='padding:0.25rem 0.4rem; font-size:0.75rem; border:1px solid #cbd5e1; border-radius:4px; flex:1;'>");
                            sb.append("<button type='submit' class='btn btn-sm' style='background:var(--danger); color:#fff; font-size:0.75rem; padding:0.25rem 0.5rem;' onclick=\"return confirm('Confirm rejection of incident ").append(e.getId()).append("? Rejected reports cannot be allocated resources.');\">❌ Reject Report</button></form>");
                            sb.append("</div>");
                        } else if (e.isVerified()) {
                            sb.append("<span style='color:var(--success); font-weight:700; font-size:0.8rem;'>✅ Verified &bull; Eligible for Allocation</span>");
                        } else {
                            sb.append("<span style='color:var(--danger); font-weight:700; font-size:0.8rem;'>❌ Rejected &bull; Excluded from Dispatch</span>");
                        }
                        sb.append("</td></tr>");
                    }
                }
                sb.append("</tbody></table></div></div></div>");

                // Allocation Action
                sb.append("<div class='card' id='resource-allocation' style='border-left: 4px solid var(--primary);'><div class='card-header'><span>⚡ Automatic Resource Allocation Engine</span>");
                sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0;'><input type='hidden' name='action' value='allocate'><button type='submit' class='btn btn-success'>⚡ Run Automatic Allocation Now</button></form></div>");
                if (!allocationLogs.isEmpty()) {
                    sb.append("<div class='card-body'><div style='font-size:0.85rem; font-weight:600; margin-bottom:0.4rem;'>Algorithm Execution Trace (MySQL ACID Dispatch):</div><div class='log-box'>");
                    for (String log : allocationLogs) {
                        sb.append("<div>&gt; ").append(log).append("</div>");
                    }
                    sb.append("</div></div>");
                }
                sb.append("</div>");

                // Forms
                sb.append("<div class='two-col-grid'>");
                // Form 1: Publish Alert
                sb.append("<div class='card' id='disaster-alerts'><div class='card-header'><span>📢 Publish Disaster Alert</span></div><div class='card-body'>");
                sb.append("<form action='/rescueroute/dashboard' method='POST'><input type='hidden' name='action' value='publish_alert'>");
                sb.append("<div class='form-group'><label for='alertTitle'>Alert Headline Title *</label><input type='text' id='alertTitle' name='title' placeholder='e.g. Flash Flood Warning' required></div>");
                sb.append("<div style='display: grid; grid-template-columns: 1fr 1fr; gap: 1rem;'>");
                sb.append("<div class='form-group'><label for='alertSev'>Alert Severity *</label><select id='alertSev' name='severity' required>");
                for (Severity s : Severity.values()) {
                    sb.append("<option value='").append(s.name()).append("'>").append(s.getDisplayName()).append("</option>");
                }
                sb.append("</select></div>");
                sb.append("<div class='form-group'><label for='affectedArea'>Affected Area *</label><input type='text' id='affectedArea' name='affectedArea' placeholder='e.g. Sinhagad Road, Pune' required></div>");
                sb.append("</div><div class='form-group'><label for='alertMsg'>Advisory Message *</label><textarea id='alertMsg' name='message' rows='2' placeholder='Public safety instructions...' required></textarea></div>");
                sb.append("<button type='submit' class='btn btn-primary' style='width: 100%;'>📢 Publish Alert to Public</button></form></div></div>");

                // Form 2: Add Resource
                sb.append("<div class='card' id='fleet-resources'><div class='card-header'><span>➕ Register Rescue Resource Unit</span></div><div class='card-body'>");
                sb.append("<form action='/rescueroute/dashboard' method='POST'><input type='hidden' name='action' value='add_resource'>");
                sb.append("<div class='form-group'><label for='resType'>Resource Unit Type *</label><select id='resType' name='type' required>");
                for (ResourceType rt : ResourceType.values()) {
                    sb.append("<option value='").append(rt.name()).append("'>").append(rt.getDisplayName()).append("</option>");
                }
                sb.append("</select></div>");
                sb.append("<div class='form-group'><label for='resLoc'>Station / Depot Base Location *</label><input type='text' id='resLoc' name='location' placeholder='e.g. Downtown Fire Station 1' required></div>");
                sb.append("<div class='form-group'><label for='operatorUsername'>Assigned Operator Team</label><select id='operatorUsername' name='operatorUsername'><option value='rescueteam1'>rescueteam1 (Alpha Rescue Unit)</option><option value='rescueteam2'>rescueteam2 (Beta Fire &amp; Hazard Unit)</option></select></div>");
                sb.append("<button type='submit' class='btn btn-primary' style='width: 100%;'>➕ Register Unit to Fleet</button></form></div></div>");
                sb.append("</div>");

                // Alerts list
                sb.append("<div class='card'><div class='card-header'><span>📢 Active Public Disaster Alerts (").append(alerts.size()).append(")</span></div><div class='card-body'>");
                for (DisasterAlert a : alerts) {
                    String sevClass = a.getSeverity() == Severity.HIGH ? "high" : (a.getSeverity() == Severity.MEDIUM ? "medium" : "low");
                    sb.append("<div class='alert-card ").append(sevClass).append("'><div class='alert-head'>");
                    sb.append("<span class='alert-title'><strong>[").append(a.getId()).append("]</strong> ").append(a.getTitle()).append("</span>");
                    if (a.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High Alert</span>");
                    else if (a.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Advisory</span>");
                    else sb.append("<span class='badge badge-low'>Notice</span>");
                    sb.append("</div><div class='alert-body'>").append(a.getMessage()).append("</div><div class='alert-meta'>📍 Area: <strong>").append(a.getAffectedArea()).append("</strong> | Issued by: ").append(a.getPublishedBy()).append(" at ").append(a.getPublishedAt()).append("</div></div>");
                }
                sb.append("</div></div>");

                // Emergencies Table
                sb.append("<div class='card' id='emergency-management'><div class='card-header'><span>🚨 All Emergency Requests (").append(emergencies.size()).append(")</span></div>");
                sb.append("<div class='card-body' style='padding: 0;'><div class='table-responsive'><table class='table'><thead><tr>");
                sb.append("<th>ID</th><th>Type</th><th>Location</th><th>Severity</th><th>Affected</th><th>Verification</th><th>Assigned Unit</th><th>Reported By</th><th>Status</th><th>Action</th></tr></thead><tbody>");
                for (EmergencyRequest e : emergencies) {
                    sb.append("<tr><td><strong>").append(e.getId()).append("</strong></td><td>").append(e.getType().getDisplayName()).append("</td><td>").append(e.getLocation()).append("</td><td>");
                    if (e.getSeverity() == Severity.HIGH) sb.append("<span class='badge badge-high'>High</span>");
                    else if (e.getSeverity() == Severity.MEDIUM) sb.append("<span class='badge badge-medium'>Medium</span>");
                    else sb.append("<span class='badge badge-low'>Low</span>");
                    sb.append("</td><td>").append(e.getPeopleAffected()).append("</td><td>");
                    if (e.isPendingVerification()) sb.append("<span class='badge badge-verif-pending'>Pending</span>");
                    else if (e.isUnderVerification()) sb.append("<span class='badge badge-verif-under'>Under Review</span>");
                    else if (e.isVerified()) sb.append("<span class='badge badge-verif-verified'>Verified</span>");
                    else sb.append("<span class='badge badge-verif-rejected'>Rejected</span>");
                    sb.append("</td><td>");
                    if (e.getAssignedResourceName() != null) {
                        sb.append("<strong>").append(e.getAssignedResourceName()).append("</strong>");
                        if (e.getAssignedTeam() != null) sb.append("<div style='font-size:0.75rem; color:var(--text-muted);'>Team: ").append(e.getAssignedTeam()).append("</div>");
                    } else {
                        sb.append("<span style='color: var(--text-muted);'>&mdash;</span>");
                    }
                    sb.append("</td><td><span style='font-size:0.85rem;'>").append(e.getReportedBy()).append("</span></td><td>");
                    if (e.isPending()) sb.append("<span class='badge badge-pending'>Pending</span>");
                    else if (e.isAssigned()) sb.append("<span class='badge badge-assigned'>Assigned</span>");
                    else sb.append("<span class='badge badge-completed'>Completed</span>");
                    sb.append("</td><td>");
                    if (e.isAssigned()) {
                        sb.append("<form action='/rescueroute/dashboard' method='POST' style='margin:0;'><input type='hidden' name='action' value='complete_emergency'><input type='hidden' name='emergencyId' value='").append(e.getId()).append("'>");
                        sb.append("<button type='submit' class='btn btn-sm btn-success' onclick=\"return confirm('Complete incident ").append(e.getId()).append(" and release unit?');\">✓ Complete</button></form>");
                    } else {
                        sb.append("<span style='color: var(--text-muted); font-size: 0.85rem;'>&mdash;</span>");
                    }
                    sb.append("</td></tr>");
                }
                sb.append("</tbody></table></div></div></div>");

                // Fleet Table
                sb.append("<div class='card' id='fleet-resources'><div class='card-header'><span>🚒 Rescue Resources Fleet (").append(resources.size()).append(")</span></div>");
                sb.append("<div class='card-body' style='padding: 0;'><div class='table-responsive'><table class='table'><thead><tr>");
                sb.append("<th>Resource ID</th><th>Type</th><th>Station / Depot Base Location</th><th>Assigned Operator Team</th><th>Operational Status</th><th>Current Assignment</th></tr></thead><tbody>");
                for (Resource r : resources) {
                    sb.append("<tr><td><strong>").append(r.getId()).append("</strong></td><td>").append(r.getType().getDisplayName()).append("</td><td>").append(r.getLocation()).append("</td>");
                    sb.append("<td><span style='font-size:0.85rem;'>").append(r.getOperatorUsername()).append("</span></td><td>");
                    if (r.isAvailable()) sb.append("<span class='badge badge-available'>Available</span>");
                    else sb.append("<span class='badge badge-assigned'>Assigned</span>");
                    sb.append("</td><td>");
                    if (r.getCurrentEmergencyId() != null) sb.append("<strong>").append(r.getCurrentEmergencyId()).append("</strong>");
                    else sb.append("<span style='color: var(--text-muted);'>&mdash;</span>");
                    sb.append("</td></tr>");
                }
                sb.append("</tbody></table></div></div></div>");
            }

            sb.append("</div></body></html>");
            return sb.toString();
        }
    }
}
