# RescueRoute — Dynamic Emergency Response and Resource Allocation System
**Object-Oriented Programming (OOP) Course Project — Java Servlets, JSP & Standalone Architecture**
*Department of Computer Engineering (AI & ML), VIT Pune*

---

## 1. Quick Access (Application is Running!)

👉 **Localhost URL:** **[http://localhost:8080/rescueroute/login](http://localhost:8080/rescueroute/login)**

### Demo Accounts for Testing & Viva

| Role | Username | Email | Password | Assigned Unit | Capabilities & Permissions |
|---|---|---|---|---|---|
| **System Administrator** | `admin` | `admin@rescueroute.gov.in` | `admin123` | *All Fleet* | System control, alert publishing, fleet management, automatic allocation, and **Rescue Team account approvals**. |
| **Citizen (Reporter 1)** | `citizen1` | `citizen1@example.com` | `citizen123` | *None* | Reports emergencies, tracks status of own requests, views disaster warnings. |
| **Citizen (Reporter 2)** | `citizen2` | `citizen2@example.com` | `citizen123` | *None* | Isolated view of own submitted incidents. |
| **Rescue Team 1** | `rescueteam1` | `alpha@rescueroute.gov.in` | `team123` | `RT-01` (Alpha Rescue Unit) | View assigned incidents, execute mission, mark complete to release unit. |
| **Rescue Team 2** | `rescueteam2` | `beta@rescueroute.gov.in` | `team123` | `FE-01` (Beta Fire Unit) | View fire/hazard operations, mark complete. |

> **Security & Privacy Notes:**
> - **Sign-In with Username OR Email**: Users can sign in using either their username or email address with no browser role selector needed. Roles are strictly retrieved from the server-side account record.
> - **Password Security**: All passwords are stored and verified using **SHA-256 cryptographic hashes** via `java.security.MessageDigest`. No plain-text passwords are ever stored or logged.
> - **Aadhaar Privacy (College Demonstration)**: Aadhaar is **mandatory for Citizen registration** and optional for Rescue Team. When provided, the system validates that it contains exactly 12 digits, never stores the raw number, and only stores a masked representation (`XXXXXXXX1234`). Public displays, dashboards, and error messages never expose full numbers. Real identity verification is not performed; fictional numbers are used for academic demonstration. The system generates unique, clean User IDs (`CIT-101`, `RT-201`, `ADM-001`).
> - **Role Restrictions**: Public registration only permits registering as a **Citizen** (active immediately) or a **Rescue Team** (staged as pending approval). Public registration **never permits selecting Admin**.
> - **Rescue Team Approval Lifecycle**: Newly registered Rescue Team accounts cannot access operations immediately. They are placed in pending approval status (`active = false`). The Admin reviews the pending registrations on the Admin Dashboard, selects and binds an operational fleet unit (`RT-01`, `AMB-01`, `FE-01`, etc.), and approves the account. Only then can the team sign in.

---

## 2. Project Architecture & File Structure

```
RescueRoute/
├── rescueroute.sql                          (Complete MySQL DDL schema, relationships & seed records)
├── db.properties                            (Active JDBC connection configuration)
├── db.properties.example                    (Template for configuring MySQL credentials)
├── pom.xml                                  (Maven WAR configuration with MySQL Connector/J)
├── mvn.cmd                                  (Universal Maven wrapper script)
├── build.bat                                (1-Click compiler & WAR packager without Maven)
├── start-local.bat                          (1-Click standalone server launcher - No Tomcat needed!)
├── run-tomcat.bat                           (Tomcat build, deploy to webapps & startup script)
├── README.md                                (Complete project documentation & viva guide)
├── lib/                                     (Self-contained servlet, JSP, JSTL & MySQL JDBC JARs)
│   ├── javax.servlet-api-4.0.1.jar
│   ├── javax.servlet.jsp-api-2.3.3.jar
│   ├── jstl-1.2.jar
│   ├── standard-1.1.2.jar
│   └── mysql-connector-j-8.0.33.jar
├── target/
│   ├── classes/                             (Compiled .class bytecode)
│   ├── rescueroute/                         (Assembled exploded web application)
│   └── rescueroute.war                      (Production-ready WAR package for Tomcat)
└── src/
    └── main/
        ├── resources/
        │   └── db.properties                (Class-path database connection configuration)
        ├── java/
        │   ├── DBConnection.java            (Reusable JDBC connection provider & credential loader)
        │   ├── PasswordUtil.java            (PBKDF2-HMAC-SHA256 hashing & cryptographic salt manager)
        │   ├── UserDAO.java                 (User accounts, PBKDF2 authentication, team approvals)
        │   ├── ResourceDAO.java             (Fleet tracking, unit assignment & status queries)
        │   ├── EmergencyDAO.java            (Incident submission, preliminary checks, verification, completion)
        │   ├── DisasterAlertDAO.java        (Public bulletins & emergency advisory broadcasts)
        │   ├── AllocationDAO.java           (Transactional priority & location dispatch with row locking)
        │   ├── RescueRouteServlet.java      (Central controller, models, RBAC, session management)
        │   ├── RescueRouteServer.java       (Standalone lightweight HTTP runner)
        │   └── RescueRouteJDBCTest.java     (Automated 12-point JDBC integration test suite)
        └── webapp/
            ├── login.jsp                    (Secure role-based login page with 1-click quick-fill)
            ├── index.jsp                    (Role-aware responsive dashboard with dynamic metrics)
            └── WEB-INF/
                ├── web.xml                  (Deployment descriptor and servlet mappings)
                └── lib/                     (JSTL and MySQL Connector/J runtime libraries)
```

---

## 3. How to Run the Application

### Option A: Standalone Java Server (Recommended for Quick Demo / Viva)
No Apache Tomcat installation is required! Run directly using Java:
```cmd
.\start-local.bat
```
Or directly from command line:
```cmd
java -cp "target\classes;lib\*" RescueRouteServer
```
Open **[http://localhost:8080/rescueroute/login](http://localhost:8080/rescueroute/login)** in your browser.

### Option B: Apache Tomcat 9 Deployment
1. Build the WAR package:
   ```cmd
   .\build.bat
   ```
2. Copy `target\rescueroute.war` to your Tomcat `webapps\` directory:
   ```cmd
   copy target\rescueroute.war "%CATALINA_HOME%\webapps\rescueroute.war"
   ```
3. Start Tomcat:
   ```cmd
   "%CATALINA_HOME%\bin\startup.bat"
   ```
4. Access in browser:
   ```
   http://localhost:8080/rescueroute/login
   ```
*(Or simply double-click `run-tomcat.bat` to automate all of the above steps).*

---

## 4. How the Core Features Work

### A. User Registration & Sign-In Architecture

1. **Dual-Tab Authentication Interface**:
   - **Already have an account? Sign In**: Allows users to sign in with their **Username OR Email** and password. The system resolves the user without requiring a client-side role dropdown, deriving the role strictly from the verified server record.
   - **New User? Register**: Allows public registration for **Citizen** and **Rescue Team** roles (Admin selection is blocked).
2. **Registration Validations**:
   - Required fields: Full Name, Username, Email, Password, Confirm Password, Role.
   - Email format validated using standard regex pattern.
   - Username: 3-20 alphanumeric characters, uniqueness strictly enforced.
   - Email uniqueness strictly enforced.
   - Password: Minimum 6 characters, exact match with confirmation. Stored as SHA-256 hash.
   - Aadhaar: **Mandatory for Citizen** (optional for Rescue Team). Validated for exactly 12 digits. Fictional demo numbers only. Masked representation (`XXXXXXXX1234`) stored; raw numbers are never stored, logged, or displayed.
3. **Role-Based Activation & Admin Approval**:
   - **Citizen**: `active = true` upon registration. Can immediately sign in, report incidents, and view advisories.
   - **Rescue Team**: `active = false` upon registration. Attempted sign-ins are blocked with an "Account Pending Approval" message until an Administrator reviews the application in the Admin Dashboard, selects and assigns an operational fleet unit (`RT-01`, `FE-01`, `AMB-01`), and activates the account.
4. **Session Management & Strict RBAC**:
   - Successful authentication establishes an authenticated HTTP session storing the `User` object and CSRF token.
   - Server-side access checks protect all endpoints: Citizens cannot access Admin or Rescue Team views; Rescue Team members can only view their own assigned emergencies; unauthenticated users are redirected to `/login`.
   - Invalidation of session upon logout (`session.invalidate()`).

### B. Emergency Registration
1. Citizens or Admins submit an incident specifying:
   - **Emergency Type**: Medical, Fire, Accident, Flood
   - **Location**: Specific street, campus, or landmark
   - **Severity**: Low (1), Medium (2), High (3)
   - **People Affected**: Positive integer
2. The system automatically assigns a unique ID (`EMG-101`, `EMG-102`, etc.) and sets the status to `PENDING`.
3. The submitting citizen's username is stored (`reportedBy`), ensuring citizens only ever view their own reported incidents.

### C. Fleet Management
1. Only the Administrator can register new rescue resources.
2. Resource types supported: **Ambulance**, **Fire Engine**, **Rescue Team**.
3. Each resource is given an automatic ID (e.g. `AMB-01`, `FE-01`, `RT-01`) and registered with base location and operator unit.

### D. Priority & Location-Based Automatic Allocation
Triggered by the Administrator via a single button click:
1. **Fetch**: Identifies all incidents currently in `PENDING` status.
2. **Prioritize (Severity)**: Sorts pending incidents descending: `HIGH (3) > MEDIUM (2) > LOW (1)`.
3. **Compatibility Matching**:
   - `Medical` $\rightarrow$ `Ambulance`
   - `Fire` $\rightarrow$ `Fire Engine`
   - `Accident` $\rightarrow$ `Rescue Team`
   - `Flood` $\rightarrow$ `Rescue Team`
4. **Location Preference**: Searches available units of the required type to find one stationed at or near the incident location. If found, it prioritizes that unit; otherwise, it assigns the first available unit.
5. **Dispatch & State Update**:
   - Sets emergency status to `ASSIGNED` and links resource ID.
   - Sets resource status to `ASSIGNED` and links current incident ID.
   - Assigns corresponding rescue crew account (`assignedTeam`).
   - If no suitable unit is available, the incident remains `PENDING` and a notification is logged.

### E. Emergency Verification System (Human-in-the-Loop Dispatch Gate)

To prevent resource wastage on hoaxes or erroneous alerts and to provide critical human oversight, RescueRoute decouples **Emergency Status** (operational dispatch) from **Verification Status** (authenticity assessment).

#### 1. Difference Between Verification Status and Emergency Status
- **Verification Status** (`VerificationStatus`): Tracks the investigation and credibility decision of the incoming emergency report.
  - `PENDING_VERIFICATION`: Initial state for all newly submitted citizen reports.
  - `UNDER_VERIFICATION`: Dispatcher actively performing callback, CCTV review, or field check.
  - `VERIFIED`: Report confirmed authentic by an Administrator; incident is now eligible for vehicle allocation.
  - `REJECTED`: Report confirmed false, hoax, duplicate, or invalid. Strictly barred from resource allocation.
- **Emergency Status** (`EmergencyStatus`): Tracks the physical operational lifecycle of an approved incident:
  - `PENDING`: Waiting for available fleet resources.
  - `ASSIGNED`: Operational unit dispatched and en route.
  - `COMPLETED`: Rescue mission finished, incident closed, vehicle returned to `AVAILABLE`.

#### 2. Automated Preliminary Checks (Non-Blocking Decision Support)
Before an incident reaches the Admin Verification Desk, automated preliminary checks analyze the report without rejecting it:
1. **Duplicate Detection**: Scans existing active reports for matching emergency type and similar/identical location. If detected, flags: `⚠️ Possible Duplicate: Matches incident [EMG-xxx] reported by @user`.
2. **High-Impact Casualty Warning**: If reported casualties $\ge 15$, flags: `⚠️ High Impact: XX individuals affected requires immediate triage`.
3. **High-Severity Expedited Review**: If severity is `HIGH`, displays prominent `🚨 URGENT REVIEW` badge to expedite dispatcher attention without introducing bureaucratic delays that could endanger lives.
4. **Narrative Completeness Check**: If citizen description is missing or $< 10$ characters, flags: `⚠️ Incomplete/Brief Details`.

#### 3. Admin Verification Desk (`#verify-reports`)
Located in the Admin portal, displaying all incidents with:
- Incident ID, Type, Location & Narrative Description, Severity & Casualties, Citizen Reference (`@username [CIT-xxx]`), Timestamp.
- Automated preliminary check warning tags.
- Dispatcher decision notes and timestamp.
- **Verification Actions**:
  - `Mark Under Verification`: Transitions `PENDING_VERIFICATION` $\rightarrow$ `UNDER_VERIFICATION`.
  - `Verify Emergency`: Transitions to `VERIFIED`. Immediately unlocks the incident for fleet allocation.
  - `Reject Report`: Transitions to `REJECTED` (with mandatory/optional rejection reason). Permanently blocks vehicle allocation.

#### 4. Strict Resource Allocation Rule
The allocation engine (`PriorityBasedAllocationStrategy`) evaluates each incident via `EmergencyRequest::isAllocatable()`. An incident is allocatable **if and only if** `status == PENDING && verificationStatus == VERIFIED`.
- Reports in `PENDING_VERIFICATION` or `UNDER_VERIFICATION` are skipped with explicit notice in the dispatch trace.
- Reports in `REJECTED` are prohibited from ever receiving emergency resources.

### F. Completion & Resource Release
1. An assigned Rescue Team member (or Admin) clicks **"✓ Complete"** on an active incident.
2. The server verifies that the incident is legitimately assigned to that team's account or unit.
3. Incident status is updated to `COMPLETED`.
4. The deployed resource is immediately released back to `AVAILABLE`, clearing its current mission so it can handle subsequent emergencies.

---

## 5. Java OOP Syllabus Mapping (SPPU / VIT Pune Viva Reference)

| Unit | Syllabus Topic | Implementation in RescueRoute | Source Location |
|---|---|---|---|
| **Unit 1** | **OOP & Java Basics** | Real-world entities (`EmergencyRequest`, `Resource`, `User`, `DisasterAlert`). Encapsulation with private fields and public getters/setters. Parameterized constructors, `this` keyword, static connection managers, access modifiers (`private`, `public`). | [RescueRouteServlet.java](src/main/java/RescueRouteServlet.java#L185-L480) |
| **Unit 2** | **Arrays, Strings & Methods** | `String.format()` for ID generation, `equalsIgnoreCase()`, regex validation for email and Aadhaar, parameterized DAO queries, dynamic collections. | [UserDAO.java](src/main/java/UserDAO.java), [EmergencyDAO.java](src/main/java/EmergencyDAO.java) |
| **Unit 3** | **Inheritance & Polymorphism** | Servlet inheritance (`RescueRouteServlet extends HttpServlet`), overriding lifecycle methods (`init()`, `doGet()`, `doPost()`), custom exception hierarchy (`RescueRouteException extends Exception`). | [RescueRouteServlet.java](src/main/java/RescueRouteServlet.java) |
| **Unit 4** | **Abstraction, Enums & Design Patterns** | Separation of Concerns (Controller, DAO, Presentation). Singleton pattern for `DataStore` and connection loading. Type-safe domain enums (`EmergencyType`, `Severity`, `EmergencyStatus`, `VerificationStatus`, `ResourceType`, `ResourceStatus`, `UserRole`). | [DBConnection.java](src/main/java/DBConnection.java), [RescueRouteServlet.java](src/main/java/RescueRouteServlet.java#L35-L180) |
| **Unit 5** | **Exception Handling & Transactions** | Robust `try-catch` and `try-with-resources` ensuring all database `Connection`, `PreparedStatement`, and `ResultSet` objects are deterministically closed. ACID Transactions (`conn.setAutoCommit(false)`, `commit()`, `rollback()`) for atomic resource allocation and mission completion. | [AllocationDAO.java](src/main/java/AllocationDAO.java), [EmergencyDAO.java](src/main/java/EmergencyDAO.java) |
| **Unit 6** | **Java 8 Features & Security** | Lambda expressions for severity comparator sorting (`(e1, e2) -> Integer.compare(...)`), Stream API filtering for metrics, PBKDF2 with HMAC-SHA256 cryptography and cryptographic salting via `SecretKeyFactory`. | [PasswordUtil.java](src/main/java/PasswordUtil.java), [RescueRouteServlet.java](src/main/java/RescueRouteServlet.java#L1120-L1175) |
| **Unit 7** | **Database Connectivity (JDBC)** | MySQL 8.0 connectivity via `DriverManager`, `PreparedStatement` with bind variables preventing SQL injection, generated keys retrieval (`RETURN_GENERATED_KEYS`), row-locking queries (`FOR UPDATE`), and DAO architectural pattern. | [DBConnection.java](src/main/java/DBConnection.java), [UserDAO.java](src/main/java/UserDAO.java), [ResourceDAO.java](src/main/java/ResourceDAO.java) |

---

## 6. Automated Testing & Verification

RescueRoute includes an automated end-to-end integration test suite specifically validating MySQL and JDBC integration:
```cmd
java -cp "target\classes;lib\*" RescueRouteJDBCTest
```
**Test Coverage (12 Core Integration Modules):**
1. **Password Security**: PBKDF2 hash generation, random salt uniqueness, password verification, and legacy SHA-256 backward compatibility.
2. **Database Connectivity**: JDBC connection validation and URL/driver parameter verification.
3. **Schema Integrity**: Verification of `users`, `resources`, `emergencies`, and `disaster_alerts` tables.
4. **User Registration & Constraints**: Citizen immediate activation and database-level duplicate username and email rejection.
5. **Role-Based Activation**: Rescue Team `PENDING_APPROVAL` access blocking until Admin assigns an operational unit.
6. **Emergency Reporting**: Incident insertion, unique ID generation (`EMG-xxx`), and non-blocking decision support checks (duplicate, casualty, high-severity).
7. **Human-in-the-Loop Verification**: Transition to `UNDER_VERIFICATION`, `VERIFIED`, or `REJECTED` with dispatcher notes.
8. **Strict Allocation Exclusion**: Proof that unverified and rejected reports are prohibited from vehicle dispatch.
9. **Priority & Location Dispatch**: Severity ordering (HIGH > MED > LOW), proximity preference, and row-level locked assignment.
10. **Mission Completion**: Atomic two-table transaction updating emergency status to `COMPLETED` and releasing resource back to `AVAILABLE`.
11. **Disaster Alerts**: Broadcast publishing and public citizen bulletin persistence.
12. **Server Restart Persistence**: All state persists in MySQL across Tomcat or JVM restarts.

---

## 7. Persistence Architecture & Operational Notes

- **Single Source of Truth**: All user records, emergencies, verification decisions, fleet units, and alerts reside persistently in the MySQL database `rescueroute`.
- **Server Restart Resilience**: Data persists permanently across application or Apache Tomcat restarts. No in-memory collections act as the primary state store.
- **ACID Transactions**: Mission completion and vehicle dispatch execute in atomic transactions (`commit`/`rollback`), guaranteeing referential integrity and preventing duplicate assignments.
- **Human Oversight Note**: Automated preliminary checks (duplicates, casualty warnings) serve strictly as decision support warnings for human dispatchers and do not claim to definitively prove authenticity. In actual municipal dispatch systems, high-severity alerts follow urgent verification protocols to ensure human oversight without endangering human lives.
