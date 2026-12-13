import java.io.*;
import java.sql.*;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * DBConnection — Simple Database Connection Manager for RescueRoute.
 *
 * Loads MySQL credentials from db.properties or environment variables
 * and provides connections via DriverManager.getConnection().
 */
public class DBConnection {

    public static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/rescueroute?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata&characterEncoding=UTF-8";
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_PASSWORD = "";

    private static String dbUrl = DEFAULT_URL;
    private static String dbUser = DEFAULT_USER;
    private static String dbPassword = DEFAULT_PASSWORD;
    private static boolean initialized = false;

    static {
        loadConfiguration();
    }

    /**
     * Loads database credentials from db.properties and environment variables.
     */
    public static synchronized void loadConfiguration() {
        Properties props = new Properties();

        // 1. Try loading db.properties from the classpath
        try (InputStream in = DBConnection.class.getResourceAsStream("/db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (Exception ignored) {
        }

        // 2. If not found in classpath, try loading db.properties from the working folder
        if (props.isEmpty()) {
            File propFile = new File("db.properties");
            if (propFile.exists()) {
                try (InputStream in = new FileInputStream(propFile)) {
                    props.load(in);
                } catch (Exception ignored) {
                }
            }
        }

        // 3. Read values from db.properties (or use defaults)
        dbUrl = props.getProperty("db.url", DEFAULT_URL).trim();
        dbUser = props.getProperty("db.user", DEFAULT_USER).trim();
        dbPassword = props.getProperty("db.password", DEFAULT_PASSWORD);

        // 4. Override with environment variables if they are set
        String envUrl = System.getenv("RESCUEROUTE_DB_URL");
        if (envUrl == null) {
            envUrl = System.getenv("DB_URL");
        }
        if (envUrl != null && !envUrl.trim().isEmpty()) {
            dbUrl = envUrl.trim();
        }

        String envUser = System.getenv("RESCUEROUTE_DB_USER");
        if (envUser == null) {
            envUser = System.getenv("DB_USER");
        }
        if (envUser != null && !envUser.trim().isEmpty()) {
            dbUser = envUser.trim();
        }

        String envPass = System.getenv("RESCUEROUTE_DB_PASSWORD");
        if (envPass == null) {
            envPass = System.getenv("DB_PASSWORD");
        }
        if (envPass != null) {
            dbPassword = envPass;
        }

        // 5. Load the MySQL JDBC driver
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            initialized = true;
        } catch (ClassNotFoundException e) {
            try {
                Class.forName("com.mysql.jdbc.Driver");
                initialized = true;
            } catch (ClassNotFoundException ex) {
                System.err.println("[RescueRoute JDBC ERROR] MySQL JDBC Driver not found: " + e.getMessage());
            }
        }
    }

    /**
     * Allows setting database credentials at runtime.
     */
    public static synchronized void configure(String url, String user, String password) {
        if (url != null && !url.trim().isEmpty()) {
            dbUrl = url.trim();
        }
        if (user != null && !user.trim().isEmpty()) {
            dbUser = user.trim();
        }
        if (password != null) {
            dbPassword = password;
        }
    }

    /**
     * Returns a new MySQL database connection using DriverManager.
     * Always open inside try-with-resources so it closes automatically.
     */
    public static Connection getConnection() throws SQLException {
        if (!initialized) {
            loadConfiguration();
        }
        return DriverManager.getConnection(dbUrl, dbUser, dbPassword);
    }

    /**
     * Checks if the MySQL database connection is working.
     */
    public static boolean testConnection() {
        String sql = "SELECT 1";
        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next();
        } catch (SQLException e) {
            System.err.println("[RescueRoute JDBC] Database connection check failed: " + e.getMessage());
            return false;
        }
    }

    public static String getDbUrl() {
        return dbUrl;
    }

    public static String getDbUser() {
        return dbUser;
    }

    /**
     * Formats a SQL Timestamp in Indian Standard Time (Asia/Kolkata).
     */
    public static String formatIst(Timestamp timestamp, String pattern) {
        if (timestamp == null) {
            return null;
        }
        return DateTimeFormatter.ofPattern(pattern)
                .format(timestamp.toInstant().atZone(IST_ZONE));
    }

    /**
     * Formats the current instant in Indian Standard Time (Asia/Kolkata).
     */
    public static String formatNowIst(String pattern) {
        return DateTimeFormatter.ofPattern(pattern)
                .format(ZonedDateTime.now(IST_ZONE));
    }

    /**
     * Creates a default Admin account only if no Admin exists in the users table.
     */
    public static void initializeAdminSafely(String username, String email, String plainPassword, String fullName) {
        String countSql = "SELECT COUNT(*) FROM users WHERE role = 'ADMIN'";
        String insertSql = "INSERT INTO users (user_code, full_name, username, email, password_hash, role, account_status) " +
                           "VALUES (?, ?, ?, ?, ?, 'ADMIN', 'ACTIVE')";

        try (Connection con = getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(countSql)) {

            if (rs.next() && rs.getInt(1) == 0) {
                try (PreparedStatement psInsert = con.prepareStatement(insertSql)) {
                    psInsert.setString(1, "ADM-001");
                    psInsert.setString(2, fullName != null ? fullName : "Chief Dispatcher (Admin)");
                    psInsert.setString(3, username);
                    psInsert.setString(4, email);
                    psInsert.setString(5, PasswordUtil.hashPassword(plainPassword));
                    psInsert.executeUpdate();
                    System.out.println("[RescueRoute JDBC] Default Administrator account initialized safely.");
                }
            }
        } catch (SQLException e) {
            System.err.println("[RescueRoute JDBC] Admin initialization check skipped/failed: " + e.getMessage());
        }
    }
}
