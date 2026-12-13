-- ====================================================================
-- RescueRoute — Dynamic Emergency Response and Resource Allocation System
-- Complete MySQL Schema and Initial Seed Data
-- ====================================================================
-- Database: rescueroute
-- Compatible with MySQL 8.0+ and MySQL 5.7+
-- ====================================================================

-- 1. Create and select Database
CREATE DATABASE IF NOT EXISTS rescueroute
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE rescueroute;

-- Disable foreign key checks during initial drop/setup to avoid dependency errors
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS disaster_alerts;
DROP TABLE IF EXISTS emergencies;
DROP TABLE IF EXISTS resources;
DROP TABLE IF EXISTS users;

SET FOREIGN_KEY_CHECKS = 1;

-- ====================================================================
-- 2. Create Users Table
-- ====================================================================
CREATE TABLE users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    user_code VARCHAR(50) NOT NULL UNIQUE,
    full_name VARCHAR(100) NOT NULL,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    aadhaar_number VARCHAR(20) NULL,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('ADMIN', 'CITIZEN', 'RESCUE_TEAM') NOT NULL,
    account_status ENUM('ACTIVE', 'PENDING_APPROVAL') NOT NULL DEFAULT 'ACTIVE',
    assigned_resource_id INT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_users_username (username),
    INDEX idx_users_email (email),
    INDEX idx_users_role_status (role, account_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ====================================================================
-- 3. Create Resources Table
-- Note: Foreign key to emergencies is added later to resolve circular dependency
-- ====================================================================
CREATE TABLE resources (
    resource_id INT AUTO_INCREMENT PRIMARY KEY,
    resource_code VARCHAR(50) NOT NULL UNIQUE,
    resource_type ENUM('AMBULANCE', 'FIRE_ENGINE', 'RESCUE_TEAM') NOT NULL,
    location VARCHAR(255) NOT NULL,
    status ENUM('AVAILABLE', 'ASSIGNED') NOT NULL DEFAULT 'AVAILABLE',
    operator_username VARCHAR(50) NULL,
    current_emergency_id INT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_resources_status_type (status, resource_type),
    INDEX idx_resources_location (location(50))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ====================================================================
-- 4. Create Emergencies Table
-- ====================================================================
CREATE TABLE emergencies (
    emergency_id INT AUTO_INCREMENT PRIMARY KEY,
    emergency_code VARCHAR(50) NOT NULL UNIQUE,
    citizen_id INT NOT NULL,
    emergency_type ENUM('MEDICAL', 'FIRE', 'ACCIDENT', 'FLOOD') NOT NULL,
    location VARCHAR(255) NOT NULL,
    severity ENUM('LOW', 'MEDIUM', 'HIGH') NOT NULL,
    people_affected INT NOT NULL DEFAULT 1,
    description TEXT NULL,
    status ENUM('PENDING', 'ASSIGNED', 'COMPLETED') NOT NULL DEFAULT 'PENDING',
    verification_status ENUM('PENDING_VERIFICATION', 'UNDER_VERIFICATION', 'VERIFIED', 'REJECTED') NOT NULL DEFAULT 'PENDING_VERIFICATION',
    preliminary_warning TEXT NULL,
    verification_note TEXT NULL,
    verified_by INT NULL,
    verified_at TIMESTAMP NULL,
    assigned_resource_id INT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_emergencies_citizen FOREIGN KEY (citizen_id) REFERENCES users(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_emergencies_verifier FOREIGN KEY (verified_by) REFERENCES users(user_id) ON DELETE SET NULL,
    CONSTRAINT fk_emergencies_resource FOREIGN KEY (assigned_resource_id) REFERENCES resources(resource_id) ON DELETE SET NULL,
    INDEX idx_emergencies_status_verif (status, verification_status),
    INDEX idx_emergencies_severity (severity),
    INDEX idx_emergencies_citizen (citizen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ====================================================================
-- 5. Resolve Circular Dependencies Safely via ALTER TABLE
-- ====================================================================
ALTER TABLE resources
    ADD CONSTRAINT fk_resources_emergency FOREIGN KEY (current_emergency_id)
    REFERENCES emergencies(emergency_id) ON DELETE SET NULL;

ALTER TABLE users
    ADD CONSTRAINT fk_users_resource FOREIGN KEY (assigned_resource_id)
    REFERENCES resources(resource_id) ON DELETE SET NULL;

-- ====================================================================
-- 6. Create Disaster Alerts Table
-- ====================================================================
CREATE TABLE disaster_alerts (
    alert_id INT AUTO_INCREMENT PRIMARY KEY,
    alert_code VARCHAR(50) NOT NULL UNIQUE,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    affected_location VARCHAR(255) NOT NULL,
    severity ENUM('LOW', 'MEDIUM', 'HIGH') NOT NULL,
    published_by INT NULL,
    is_published BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_alerts_publisher FOREIGN KEY (published_by) REFERENCES users(user_id) ON DELETE SET NULL,
    INDEX idx_alerts_published (is_published, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ====================================================================
-- 7. Seed Initial Operational Data (Academic Demo / Testing)
-- ====================================================================

-- Demo Passwords:
-- 'admin123'   -> 240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9
-- 'citizen123' -> 4b4b4c19fdc4b422ca5a52085c3ba8fd2087c62afb06dae791f8fb9c51c56b4b
-- 'team123'    -> 127c116a9f4e2228d43f82bdb8534f237ddb91797a385d4a27cf941c5fb49d01

INSERT INTO users (user_id, user_code, full_name, username, email, aadhaar_number, password_hash, role, account_status) VALUES
(1, 'ADM-001', 'Chief Dispatcher (Admin)', 'admin', 'admin@rescueroute.gov.in', NULL, '240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9', 'ADMIN', 'ACTIVE'),
(2, 'CIT-101', 'Rahul Sharma (Citizen)', 'citizen1', 'citizen1@example.com', 'XXXXXXXX4821', '4b4b4c19fdc4b422ca5a52085c3ba8fd2087c62afb06dae791f8fb9c51c56b4b', 'CITIZEN', 'ACTIVE'),
(3, 'CIT-102', 'Priya Patil (Citizen)', 'citizen2', 'citizen2@example.com', 'XXXXXXXX9053', '4b4b4c19fdc4b422ca5a52085c3ba8fd2087c62afb06dae791f8fb9c51c56b4b', 'CITIZEN', 'ACTIVE'),
(4, 'RT-201', 'Alpha Rapid Rescue Unit', 'rescueteam1', 'alpha.rescue@rescueroute.gov.in', NULL, '127c116a9f4e2228d43f82bdb8534f237ddb91797a385d4a27cf941c5fb49d01', 'RESCUE_TEAM', 'ACTIVE'),
(5, 'RT-202', 'Beta Fire & Hazard Unit', 'rescueteam2', 'beta.fire@rescueroute.gov.in', NULL, '127c116a9f4e2228d43f82bdb8534f237ddb91797a385d4a27cf941c5fb49d01', 'RESCUE_TEAM', 'ACTIVE');

-- Fleet Resources
INSERT INTO resources (resource_id, resource_code, resource_type, location, status, operator_username) VALUES
(1, 'AMB-01', 'AMBULANCE', 'Central General Hospital', 'AVAILABLE', 'rescueteam1'),
(2, 'AMB-02', 'AMBULANCE', 'West District Health Clinic', 'AVAILABLE', 'rescueteam1'),
(3, 'FE-01', 'FIRE_ENGINE', 'Downtown Fire Station 1', 'AVAILABLE', 'rescueteam2'),
(4, 'FE-02', 'FIRE_ENGINE', 'North Industrial Station 3', 'AVAILABLE', 'rescueteam2'),
(5, 'RT-01', 'RESCUE_TEAM', 'City Disaster Response HQ', 'AVAILABLE', 'rescueteam1'),
(6, 'RT-02', 'RESCUE_TEAM', 'River Patrol Base', 'AVAILABLE', 'rescueteam1');

-- Associate Rescue Team members with their dedicated operational units
UPDATE users SET assigned_resource_id = 5 WHERE user_id = 4; -- rescueteam1 -> RT-01
UPDATE users SET assigned_resource_id = 3 WHERE user_id = 5; -- rescueteam2 -> FE-01

-- Seed Emergencies with decoupled Verification Statuses
INSERT INTO emergencies (emergency_id, emergency_code, citizen_id, emergency_type, location, severity, people_affected, description, status, verification_status, preliminary_warning, verification_note, verified_by, verified_at) VALUES
(1, 'EMG-101', 2, 'FIRE', 'Sector 4 Industrial Park', 'HIGH', 12, 'Heavy black smoke billowing from chemical warehouse unit B.', 'PENDING', 'VERIFIED', '🚨 URGENT: High-severity emergency requires expedited verification review.', 'Confirmed via industrial CCTV & security supervisor callback.', 1, NOW()),
(2, 'EMG-102', 2, 'MEDICAL', 'City Center Mall, 2nd Floor', 'HIGH', 3, 'Patron collapsed near food court, unconscious, CPR in progress by mall security.', 'PENDING', 'PENDING_VERIFICATION', '🚨 URGENT: High-severity emergency requires expedited verification review.', NULL, NULL, NULL),
(3, 'EMG-103', 3, 'ACCIDENT', 'Highway 10, KM Marker 45', 'MEDIUM', 4, NULL, 'PENDING', 'UNDER_VERIFICATION', '⚠️ Incomplete Details: No citizen narrative description provided.', 'Dispatcher contacting Highway Police patrol unit to confirm collision severity.', 1, NOW()),
(4, 'EMG-104', 3, 'FLOOD', 'Riverbank Settlement Zone', 'LOW', 20, 'Water level rising near low-lying huts after dam sluice gate discharge.', 'PENDING', 'PENDING_VERIFICATION', '⚠️ High Impact: 20 individuals affected requires immediate triage.', NULL, NULL, NULL);

-- Seed Disaster Alerts
INSERT INTO disaster_alerts (alert_id, alert_code, title, message, affected_location, severity, published_by, is_published) VALUES
(1, 'ALT-01', 'Flash Flood Warning along Mutha River Basin', 'Discharge from Khadakwasla dam increased to 28,000 cusecs. Residents in low-lying riverside areas are advised to relocate to designated safety shelters immediately.', 'Sinhagad Road & Riverside Settlements, Pune', 'HIGH', 1, TRUE),
(2, 'ALT-02', 'Industrial Chemical Fire Advisory', 'Major commercial fire reported. Fire Engine unit FE-01 on site. Residents within 2km radius are advised to stay indoors and keep windows closed.', 'Sector 4 Industrial Zone, Pune', 'HIGH', 1, TRUE),
(3, 'ALT-03', 'Highway Accident Advisory & Detour', 'Multi-vehicle collision blocking two lanes. Rescue Team unit deployed. Commuters are advised to divert via Eastern Bypass.', 'Highway 10, KM Marker 45', 'MEDIUM', 1, TRUE);

COMMIT;
