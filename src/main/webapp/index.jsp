<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%
    // Ensure access through RescueRouteServlet controller
    if (session.getAttribute("currentUser") == null) {
        response.sendRedirect(request.getContextPath() + "/login");
        return;
    }
%>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>RescueRoute — ${sessionScope.currentUser.role.displayName} Portal</title>
    <style>
        :root {
            --primary: #1e40af;
            --primary-hover: #1d4ed8;
            --danger: #dc2626;
            --danger-bg: #fee2e2;
            --warning: #d97706;
            --warning-bg: #fef3c7;
            --success: #15803d;
            --success-bg: #dcfce7;
            --bg-page: #f8fafc;
            --bg-card: #ffffff;
            --text-main: #0f172a;
            --text-muted: #64748b;
            --border: #e2e8f0;
            --radius: 8px;
        }
        * { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif;
            background-color: var(--bg-page);
            color: var(--text-main);
            line-height: 1.5;
            padding-bottom: 3.5rem;
        }
        /* Top Navigation Bar */
        .navbar {
            background-color: #0f172a;
            color: #ffffff;
            padding: 0.9rem 1.75rem;
            display: flex;
            justify-content: space-between;
            align-items: center;
            box-shadow: 0 2px 4px rgba(0,0,0,0.1);
            position: sticky;
            top: 0;
            z-index: 100;
        }
        .nav-left { display: flex; align-items: center; gap: 1rem; }
        .brand { font-size: 1.25rem; font-weight: 700; display: flex; align-items: center; gap: 0.5rem; }
        .tagline { font-size: 0.75rem; color: #94a3b8; }
        .nav-right { display: flex; align-items: center; gap: 1rem; }
        .user-pill {
            display: flex;
            align-items: center;
            gap: 0.6rem;
            background: #1e293b;
            padding: 0.4rem 0.8rem;
            border-radius: 9999px;
            font-size: 0.85rem;
            color: #f1f5f9;
        }
        .container { max-width: 1200px; margin: 1.5rem auto; padding: 0 1.25rem; }

        /* Secondary Fixed Role Navigation */
        .subnav {
            display: flex;
            gap: 0.75rem;
            margin-bottom: 1.5rem;
            border-bottom: 1px solid var(--border);
            padding-bottom: 0.75rem;
            flex-wrap: wrap;
            align-items: center;
        }
        .subnav-link {
            text-decoration: none;
            color: var(--text-muted);
            font-size: 0.88rem;
            font-weight: 600;
            padding: 0.45rem 0.85rem;
            border-radius: 6px;
            transition: 0.15s;
        }
        .subnav-link:hover, .subnav-link.active {
            color: var(--primary);
            background: #eff6ff;
        }

        /* Stats Grid */
        .stats-grid {
            display: grid;
            grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
            gap: 1rem;
            margin-bottom: 1.75rem;
        }
        .stat-card {
            background: var(--bg-card);
            border: 1px solid var(--border);
            border-radius: var(--radius);
            padding: 1.2rem;
            display: flex;
            align-items: center;
            gap: 1rem;
            box-shadow: 0 1px 3px rgba(0,0,0,0.05);
        }
        .stat-icon {
            font-size: 1.75rem;
            width: 48px;
            height: 48px;
            border-radius: 8px;
            display: flex;
            align-items: center;
            justify-content: center;
            background: #f1f5f9;
            flex-shrink: 0;
        }
        .stat-val { font-size: 1.6rem; font-weight: 700; line-height: 1; }
        .stat-lbl { font-size: 0.78rem; color: var(--text-muted); text-transform: uppercase; margin-top: 0.25rem; font-weight: 600; }

        /* Card Layout */
        .card {
            background: var(--bg-card);
            border: 1px solid var(--border);
            border-radius: var(--radius);
            box-shadow: 0 1px 3px rgba(0,0,0,0.05);
            margin-bottom: 1.75rem;
            overflow: hidden;
        }
        .card-header {
            padding: 0.9rem 1.25rem;
            background: #f8fafc;
            border-bottom: 1px solid var(--border);
            font-size: 1.05rem;
            font-weight: 600;
            display: flex;
            justify-content: space-between;
            align-items: center;
        }
        .card-body { padding: 1.25rem; }

        /* Two-Column Grid */
        .two-col-grid {
            display: grid;
            grid-template-columns: 1fr 1fr;
            gap: 1.5rem;
            margin-bottom: 1.75rem;
        }
        @media (max-width: 860px) { .two-col-grid { grid-template-columns: 1fr; } }

        /* Forms */
        .form-group { margin-bottom: 1rem; }
        .form-group label { display: block; font-size: 0.85rem; font-weight: 600; margin-bottom: 0.35rem; color: #334155; }
        .form-group input, .form-group select, .form-group textarea {
            width: 100%;
            padding: 0.6rem 0.75rem;
            border: 1px solid #cbd5e1;
            border-radius: 6px;
            font-size: 0.9rem;
            outline: none;
            background-color: #fff;
            font-family: inherit;
        }
        .form-group input:focus, .form-group select:focus, .form-group textarea:focus {
            border-color: var(--primary);
            box-shadow: 0 0 0 3px rgba(30, 64, 175, 0.15);
        }

        /* Buttons */
        .btn {
            display: inline-flex;
            align-items: center;
            justify-content: center;
            gap: 0.4rem;
            padding: 0.55rem 1.15rem;
            font-size: 0.88rem;
            font-weight: 600;
            border-radius: 6px;
            border: none;
            cursor: pointer;
            text-decoration: none;
            transition: 0.2s;
        }
        .btn-primary { background: var(--primary); color: #fff; }
        .btn-primary:hover { background: var(--primary-hover); }
        .btn-success { background: var(--success); color: #fff; }
        .btn-success:hover { background: #166534; }
        .btn-outline { background: transparent; color: #cbd5e1; border: 1px solid #475569; }
        .btn-outline:hover { background: #1e293b; color: #ffffff; }
        .btn-sm { padding: 0.35rem 0.7rem; font-size: 0.8rem; }

        /* Tables */
        .table-responsive { width: 100%; overflow-x: auto; }
        .table { width: 100%; border-collapse: collapse; text-align: left; font-size: 0.88rem; }
        .table th { background: #f8fafc; padding: 0.75rem 1rem; border-bottom: 2px solid var(--border); color: #475569; font-weight: 600; }
        .table td { padding: 0.75rem 1rem; border-bottom: 1px solid var(--border); vertical-align: middle; }
        .table tr:hover td { background: #f8fafc; }

        /* Badges */
        .badge {
            display: inline-block;
            padding: 0.2rem 0.55rem;
            border-radius: 9999px;
            font-size: 0.75rem;
            font-weight: 600;
            text-transform: uppercase;
        }
        .badge-admin { background: #fee2e2; color: #dc2626; }
        .badge-citizen { background: #e0f2fe; color: #0284c7; }
        .badge-team { background: #fef3c7; color: #d97706; }
        .badge-high { background: var(--danger-bg); color: var(--danger); }
        .badge-medium { background: var(--warning-bg); color: var(--warning); }
        .badge-low { background: #e0f2fe; color: #0284c7; }
        .badge-pending { background: var(--warning-bg); color: var(--warning); }
        .badge-assigned { background: #dbeafe; color: var(--primary); }
        .badge-completed { background: var(--success-bg); color: var(--success); }
        .badge-verif-pending { background: #fef3c7; color: #b45309; border: 1px solid #fcd34d; }
        .badge-verif-under { background: #e0f2fe; color: #0369a1; border: 1px solid #bae6fd; }
        .badge-verif-verified { background: #dcfce7; color: #15803d; border: 1px solid #bbf7d0; }
        .badge-verif-rejected { background: #fee2e2; color: #b91c1c; border: 1px solid #fecaca; }
        .badge-urgent { background: #dc2626; color: #ffffff; padding: 0.2rem 0.5rem; border-radius: 4px; font-size: 0.68rem; font-weight: 700; display: inline-flex; align-items: center; gap: 0.2rem; }
        .warning-tag { background: #fffbeb; color: #92400e; border: 1px solid #fde68a; border-radius: 6px; padding: 0.4rem 0.65rem; font-size: 0.78rem; line-height: 1.4; margin-top: 0.3rem; }
        .badge-available { background: var(--success-bg); color: var(--success); }

        /* Alerts & Notices */
        .alert {
            padding: 0.85rem 1.25rem;
            border-radius: 6px;
            margin-bottom: 1.5rem;
            font-size: 0.9rem;
            display: flex;
            align-items: center;
            gap: 0.6rem;
        }
        .alert-success { background: var(--success-bg); color: #14532d; border: 1px solid #bbf7d0; }
        .alert-error { background: var(--danger-bg); color: #991b1b; border: 1px solid #fecaca; }
        .alert-info { background: #e0f2fe; color: #075985; border: 1px solid #bae6fd; }

        /* Disaster Alert Box */
        .alert-card {
            border-left: 4px solid var(--primary);
            padding: 1rem 1.25rem;
            background: #ffffff;
            border-radius: 6px;
            margin-bottom: 1rem;
            box-shadow: 0 1px 3px rgba(0,0,0,0.05);
            border-top: 1px solid var(--border);
            border-right: 1px solid var(--border);
            border-bottom: 1px solid var(--border);
        }
        .alert-card.high { border-left-color: var(--danger); background: #fffdfd; }
        .alert-card.medium { border-left-color: var(--warning); }
        .alert-card.low { border-left-color: #0284c7; }
        .alert-head {
            display: flex;
            justify-content: space-between;
            align-items: center;
            margin-bottom: 0.35rem;
        }
        .alert-title { font-weight: 700; font-size: 0.98rem; }
        .alert-body { font-size: 0.875rem; color: #334155; line-height: 1.5; }
        .alert-meta { font-size: 0.75rem; color: var(--text-muted); margin-top: 0.4rem; }

        .log-box {
            background: #0f172a;
            color: #38bdf8;
            padding: 1rem;
            border-radius: 6px;
            font-family: Consolas, Monaco, monospace;
            font-size: 0.82rem;
            margin-top: 0.5rem;
            max-height: 220px;
            overflow-y: auto;
            line-height: 1.6;
        }
        .log-box div { padding: 0.15rem 0; }
    </style>
</head>
<body>

    <!-- Header Navbar -->
    <header class="navbar">
        <div class="nav-left">
            <div class="brand">
                <span>🚨</span>
                <div>
                    RescueRoute
                    <div class="tagline">Dynamic Emergency Response &amp; Resource Allocation</div>
                </div>
            </div>
        </div>

        <div class="nav-right">
            <div class="user-pill">
                <span>👤</span>
                <span><strong>${sessionScope.currentUser.fullName}</strong></span>
                <c:if test="${not empty sessionScope.currentUser.userId}">
                    <span style="font-size:0.75rem; color:#94a3b8;">[${sessionScope.currentUser.userId}]</span>
                </c:if>
                <c:choose>
                    <c:when test="${sessionScope.currentUser.admin}"><span class="badge badge-admin">Admin</span></c:when>
                    <c:when test="${sessionScope.currentUser.citizen}"><span class="badge badge-citizen">Citizen</span></c:when>
                    <c:otherwise><span class="badge badge-team">Rescue Team</span></c:otherwise>
                </c:choose>
                <c:if test="${not empty sessionScope.currentUser.aadhaarMasked}">
                    <span style="font-size:0.7rem; background:#334155; color:#cbd5e1; padding:0.15rem 0.45rem; border-radius:4px;" title="Masked Aadhaar (Fictional Demonstration Number)">
                        🔒 ${sessionScope.currentUser.aadhaarMasked}
                    </span>
                </c:if>
            </div>

            <form action="${pageContext.request.contextPath}/logout" method="POST" style="margin:0;">
                <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                <button type="submit" class="btn btn-outline btn-sm">Logout ⎋</button>
            </form>
        </div>
    </header>

    <div class="container">

        <!-- Role-Specific Fixed Navigation -->
        <nav class="subnav">
            <c:choose>
                <%-- CITIZEN NAVIGATION: ONLY Disaster Alerts, Report Emergency, My Requests, and Logout --%>
                <c:when test="${sessionScope.currentUser.citizen}">
                    <a href="#alerts" class="subnav-link active">📢 Disaster Alerts</a>
                    <a href="#report-emergency" class="subnav-link">🚨 Report Emergency</a>
                    <a href="#my-requests" class="subnav-link">📋 My Requests</a>
                </c:when>

                <%-- RESCUE TEAM NAVIGATION: ONLY My Assigned Emergencies, Task Details, and Logout --%>
                <c:when test="${sessionScope.currentUser.rescueTeam}">
                    <a href="#my-assigned" class="subnav-link active">🎯 My Assigned Emergencies</a>
                    <a href="#task-details" class="subnav-link">📑 Task Details</a>
                </c:when>

                <%-- ADMIN NAVIGATION: System Dashboard, Verify Reports, Disaster Alerts, Emergency Requests, Fleet Resources, Resource Allocation, Logout --%>
                <c:otherwise>
                    <a href="#overview" class="subnav-link active">📊 System Dashboard</a>
                    <a href="#verify-reports" class="subnav-link">
                        🔍 Verify Reports
                        <c:if test="${pendingVerificationCount > 0}">
                            <span class="badge badge-high" style="margin-left:0.3rem; font-size:0.7rem; padding:0.1rem 0.45rem;">${pendingVerificationCount}</span>
                        </c:if>
                    </a>
                    <a href="#disaster-alerts" class="subnav-link">📢 Disaster Alerts</a>
                    <a href="#emergency-management" class="subnav-link">🚨 Emergency Requests</a>
                    <a href="#fleet-resources" class="subnav-link">🚒 Fleet Resources</a>
                    <a href="#resource-allocation" class="subnav-link">⚡ Resource Allocation</a>
                </c:otherwise>
            </c:choose>
        </nav>

        <!-- Flash Alert Banners -->
        <c:if test="${not empty sessionScope.flashSuccess}">
            <div class="alert alert-success">
                <span>✅</span>
                <div>${sessionScope.flashSuccess}</div>
            </div>
            <c:remove var="flashSuccess" scope="session"/>
        </c:if>

        <c:if test="${not empty sessionScope.flashError}">
            <div class="alert alert-error">
                <span>⚠️</span>
                <div>${sessionScope.flashError}</div>
            </div>
            <c:remove var="flashError" scope="session"/>
        </c:if>

        <c:if test="${not empty sessionScope.flashInfo}">
            <div class="alert alert-info">
                <span>ℹ️</span>
                <div>${sessionScope.flashInfo}</div>
            </div>
            <c:remove var="flashInfo" scope="session"/>
        </c:if>

        <!-- =================================================================== -->
        <!-- 1. CITIZEN ROLE VIEW                                                -->
        <!-- Scope: Disaster Alerts, Report Emergency, My Requests only          -->
        <!-- =================================================================== -->
        <c:if test="${sessionScope.currentUser.citizen}">

            <!-- Citizen Section 1: Disaster Alerts -->
            <div class="card" id="alerts">
                <div class="card-header">
                    <span>📢 Published Disaster &amp; Emergency Alerts (${alerts.size()})</span>
                    <span style="font-size:0.75rem; color:var(--text-muted);">Real-Time Public Safety Warnings</span>
                </div>
                <div class="card-body">
                    <c:choose>
                        <c:when test="${empty alerts}">
                            <div style="text-align:center; padding: 1.5rem; color: var(--text-muted);">
                                No active disaster alerts currently issued.
                            </div>
                        </c:when>
                        <c:otherwise>
                            <c:forEach var="a" items="${alerts}">
                                <div class="alert-card ${a.severity == 'HIGH' ? 'high' : (a.severity == 'MEDIUM' ? 'medium' : 'low')}">
                                    <div class="alert-head">
                                        <span class="alert-title"><c:out value="${a.title}"/></span>
                                        <c:choose>
                                            <c:when test="${a.severity == 'HIGH'}"><span class="badge badge-high">High Alert</span></c:when>
                                            <c:when test="${a.severity == 'MEDIUM'}"><span class="badge badge-medium">Advisory</span></c:when>
                                            <c:otherwise><span class="badge badge-low">Notice</span></c:otherwise>
                                        </c:choose>
                                    </div>
                                    <div class="alert-body">
                                        <c:out value="${a.message}"/>
                                    </div>
                                    <div class="alert-meta">
                                        📍 Affected Area: <strong><c:out value="${a.affectedArea}"/></strong> | Issued: <c:out value="${a.publishedAt}"/>
                                    </div>
                                </div>
                            </c:forEach>
                        </c:otherwise>
                    </c:choose>
                </div>
            </div>

            <!-- Citizen Section 2: Report Emergency Form -->
            <div class="card" id="report-emergency">
                <div class="card-header">
                    <span>🚨 Submit New Emergency Request</span>
                </div>
                <div class="card-body">
                    <form action="${pageContext.request.contextPath}/dashboard" method="POST">
                        <input type="hidden" name="action" value="register_emergency">
                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">

                        <div class="form-group">
                            <label for="type">Emergency Incident Type *</label>
                            <select id="type" name="type" required>
                                <option value="" disabled selected>-- Select Incident Type --</option>
                                <c:forEach var="t" items="${emergencyTypes}">
                                    <option value="${t.name()}">${t.displayName}</option>
                                </c:forEach>
                            </select>
                        </div>

                        <div class="form-group">
                            <label for="location">Exact Incident Location / Landmark *</label>
                            <input type="text" id="location" name="location" placeholder="e.g. Sector 4 Industrial Park, Pune" required>
                        </div>

                        <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 1rem;">
                            <div class="form-group">
                                <label for="severity">Severity Level *</label>
                                <select id="severity" name="severity" required>
                                    <option value="" disabled selected>-- Severity --</option>
                                    <c:forEach var="s" items="${severities}">
                                        <option value="${s.name()}">${s.displayName} (Priority ${s.priorityValue})</option>
                                    </c:forEach>
                                </select>
                            </div>
                            <div class="form-group">
                                <label for="peopleAffected">Number of People Affected *</label>
                                <input type="number" id="peopleAffected" name="peopleAffected" min="1" value="1" required>
                            </div>
                        </div>

                        <div class="form-group">
                            <label for="description">Incident Description / Observations (Optional)</label>
                            <textarea id="description" name="description" rows="2" placeholder="Provide extra details (e.g., trapped individuals, fire spreading, hazardous materials, injuries)..."></textarea>
                        </div>

                        <button type="submit" class="btn btn-primary" style="width: 100%; margin-top: 0.25rem;">
                            🚨 Submit Emergency Request
                        </button>
                    </form>
                </div>
            </div>

            <!-- Citizen Section 3: My Requests Table -->
            <div class="card" id="my-requests">
                <div class="card-header">
                    <span>📋 My Submitted Requests (${emergencies.size()})</span>
                    <span style="font-size:0.75rem; color:var(--text-muted);">Only requests reported by ${sessionScope.currentUser.username}</span>
                </div>
                <div class="card-body" style="padding: 0;">
                    <div class="table-responsive">
                        <table class="table">
                            <thead>
                                <tr>
                                    <th>Request ID</th>
                                    <th>Type</th>
                                    <th>Location &amp; Description</th>
                                    <th>Severity</th>
                                    <th>People</th>
                                    <th>Submitted</th>
                                    <th>Verification Status</th>
                                    <th>Emergency Status</th>
                                    <th>Admin Notes / Reason</th>
                                    <th>Assigned Unit</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:choose>
                                    <c:when test="${empty emergencies}">
                                        <tr>
                                            <td colspan="10" style="text-align:center; padding: 2.5rem; color: var(--text-muted);">
                                                You have not submitted any emergency requests yet.
                                            </td>
                                        </tr>
                                    </c:when>
                                    <c:otherwise>
                                        <c:forEach var="e" items="${emergencies}">
                                            <tr>
                                                <td><strong><c:out value="${e.id}"/></strong></td>
                                                <td><c:out value="${e.type.displayName}"/></td>
                                                <td>
                                                    <strong><c:out value="${e.location}"/></strong>
                                                    <c:if test="${not empty e.description}">
                                                        <div style="font-size:0.78rem; color:#475569; margin-top:0.2rem; font-style:italic;">
                                                            "<c:out value="${e.description}"/>"
                                                        </div>
                                                    </c:if>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.severity == 'HIGH'}"><span class="badge badge-high">High</span></c:when>
                                                        <c:when test="${e.severity == 'MEDIUM'}"><span class="badge badge-medium">Medium</span></c:when>
                                                        <c:otherwise><span class="badge badge-low">Low</span></c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>${e.peopleAffected}</td>
                                                <td><span style="font-size:0.82rem; color:var(--text-muted);"><c:out value="${e.reportedAt}"/></span></td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.verificationStatus == 'PENDING_VERIFICATION'}">
                                                            <span class="badge badge-verif-pending">⏳ Pending Review</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'UNDER_VERIFICATION'}">
                                                            <span class="badge badge-verif-under">🔍 Under Review</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'VERIFIED'}">
                                                            <span class="badge badge-verif-verified">✓ Verified</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'REJECTED'}">
                                                            <span class="badge badge-verif-rejected">✕ Rejected</span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span class="badge badge-pending">${e.verificationStatus}</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.status == 'PENDING'}"><span class="badge badge-pending">Pending Dispatch</span></c:when>
                                                        <c:when test="${e.status == 'ASSIGNED'}"><span class="badge badge-assigned">Assigned</span></c:when>
                                                        <c:otherwise><span class="badge badge-completed">Completed</span></c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${not empty e.verificationNote}">
                                                            <div style="font-size:0.82rem; color:#334155; font-weight:500;">
                                                                <c:out value="${e.verificationNote}"/>
                                                            </div>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span style="color:var(--text-muted); font-size:0.8rem;">&mdash;</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${not empty e.assignedResourceName}">
                                                            <strong><c:out value="${e.assignedResourceName}"/></strong>
                                                            <div style="font-size:0.75rem; color:var(--text-muted);">Assigned &amp; En Route</div>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'REJECTED'}">
                                                            <span style="color: var(--danger); font-size: 0.82rem;">⛔ Not Eligible</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'VERIFIED'}">
                                                            <span style="color: var(--warning); font-size: 0.82rem; font-weight: 600;">⏳ Awaiting Unit Dispatch</span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span style="color: var(--text-muted); font-size: 0.82rem;">⏳ Awaiting Verification</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                    </c:otherwise>
                                </c:choose>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>

        </c:if>

        <!-- =================================================================== -->
        <!-- 2. RESCUE TEAM ROLE VIEW                                            -->
        <!-- Scope: My Assigned Emergencies, Task Details only                   -->
        <!-- =================================================================== -->
        <c:if test="${sessionScope.currentUser.rescueTeam}">

            <!-- Rescue Team Section 1: My Assigned Emergencies -->
            <div class="card" id="my-assigned">
                <div class="card-header">
                    <span>🎯 My Assigned Emergencies (${emergencies.size()})</span>
                    <span style="font-size:0.75rem; color:var(--text-muted);">Assigned to Unit: ${sessionScope.currentUser.assignedUnitId} (${sessionScope.currentUser.username})</span>
                </div>
                <div class="card-body" style="padding: 0;">
                    <div class="table-responsive">
                        <table class="table">
                            <thead>
                                <tr>
                                    <th>Incident ID</th>
                                    <th>Incident Type</th>
                                    <th>Target Location</th>
                                    <th>Severity</th>
                                    <th>People Affected</th>
                                    <th>Assigned Unit</th>
                                    <th>Current Status</th>
                                    <th>Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:choose>
                                    <c:when test="${empty emergencies}">
                                        <tr>
                                            <td colspan="8" style="text-align:center; padding: 2.5rem; color: var(--text-muted);">
                                                No emergencies are currently assigned to your rescue unit.
                                            </td>
                                        </tr>
                                    </c:when>
                                    <c:otherwise>
                                        <c:forEach var="e" items="${emergencies}">
                                            <tr>
                                                <td><strong><c:out value="${e.id}"/></strong></td>
                                                <td><c:out value="${e.type.displayName}"/></td>
                                                <td><c:out value="${e.location}"/></td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.severity == 'HIGH'}"><span class="badge badge-high">High</span></c:when>
                                                        <c:when test="${e.severity == 'MEDIUM'}"><span class="badge badge-medium">Medium</span></c:when>
                                                        <c:otherwise><span class="badge badge-low">Low</span></c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>${e.peopleAffected}</td>
                                                <td><strong><c:out value="${e.assignedResourceName}"/></strong></td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.status == 'PENDING'}"><span class="badge badge-pending">Pending</span></c:when>
                                                        <c:when test="${e.status == 'ASSIGNED'}"><span class="badge badge-assigned">Assigned</span></c:when>
                                                        <c:otherwise><span class="badge badge-completed">Completed</span></c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:if test="${e.status == 'ASSIGNED'}">
                                                        <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin: 0;">
                                                            <input type="hidden" name="action" value="complete_emergency">
                                                            <input type="hidden" name="emergencyId" value="${e.id}">
                                                            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                                            <button type="submit" class="btn btn-sm btn-success"
                                                                    onclick="return confirm('Confirm mission completion for incident ${e.id}? This will release unit back to Available.');">
                                                                ✓ Mark Completed
                                                            </button>
                                                        </form>
                                                    </c:if>
                                                    <c:if test="${e.status != 'ASSIGNED'}">
                                                        <span style="color: var(--success); font-weight: 600; font-size: 0.8rem;">✓ Finished</span>
                                                    </c:if>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                    </c:otherwise>
                                </c:choose>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>

            <!-- Rescue Team Section 2: Task Details -->
            <div class="card" id="task-details">
                <div class="card-header">
                    <span>📑 Operational Task Details &amp; Field Instructions</span>
                </div>
                <div class="card-body">
                    <c:choose>
                        <c:when test="${empty emergencies}">
                            <div style="color: var(--text-muted); padding: 1rem 0;">
                                No operational tasks assigned. Stand by at base station.
                            </div>
                        </c:when>
                        <c:otherwise>
                            <c:forEach var="e" items="${emergencies}">
                                <div style="background:#f8fafc; border:1px solid var(--border); border-radius:6px; padding:1.1rem; margin-bottom:1rem;">
                                    <div style="display:flex; justify-content:space-between; align-items:center; margin-bottom:0.4rem;">
                                        <h4 style="font-size:1.05rem; color:#0f172a;">Incident <c:out value="${e.id}"/> &mdash; <c:out value="${e.type.displayName}"/></h4>
                                        <c:choose>
                                            <c:when test="${e.status == 'ASSIGNED'}"><span class="badge badge-assigned">In Progress</span></c:when>
                                            <c:otherwise><span class="badge badge-completed">Completed</span></c:otherwise>
                                        </c:choose>
                                    </div>
                                    <div style="font-size:0.875rem; color:#334155; line-height:1.6;">
                                        • <strong>Location:</strong> <c:out value="${e.location}"/><br>
                                        • <strong>Urgency Level:</strong> <c:out value="${e.severity.displayName}"/> (Priority ${e.severity.priorityValue})<br>
                                        • <strong>Individuals Requiring Assistance:</strong> ${e.peopleAffected}<br>
                                        • <strong>Deployed Vehicle/Equipment:</strong> <c:out value="${e.assignedResourceName}"/><br>
                                        • <strong>Protocol:</strong> Secure incident perimeter, triage individuals affected, coordinate with central dispatch.
                                    </div>
                                </div>
                            </c:forEach>
                        </c:otherwise>
                    </c:choose>
                </div>
            </div>

        </c:if>

        <!-- =================================================================== -->
        <!-- 3. ADMIN ROLE VIEW                                                  -->
        <!-- Scope: Complete System Dashboard, All Requests, Fleet, Alerts, Alloc-->
        <!-- =================================================================== -->
        <c:if test="${sessionScope.currentUser.admin}">

            <!-- Admin Section 1: Dashboard Overview Stats -->
            <div class="stats-grid" id="overview">
                <div class="stat-card">
                    <div class="stat-icon">📋</div>
                    <div>
                        <div class="stat-val">${totalEmergencies}</div>
                        <div class="stat-lbl">Total Incidents</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">⏳</div>
                    <div>
                        <div class="stat-val" style="color:var(--warning);">${pendingEmergencies}</div>
                        <div class="stat-lbl">Pending Dispatch</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">🔄</div>
                    <div>
                        <div class="stat-val" style="color:var(--primary);">${assignedEmergencies}</div>
                        <div class="stat-lbl">Active Dispatches</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">✅</div>
                    <div>
                        <div class="stat-val" style="color:var(--success);">${completedEmergencies}</div>
                        <div class="stat-lbl">Completed</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">🔍</div>
                    <div>
                        <div class="stat-val" style="color:#d97706;">${pendingVerificationCount}</div>
                        <div class="stat-lbl">Awaiting Verification</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">🛡️</div>
                    <div>
                        <div class="stat-val" style="color:var(--success);">${verifiedCount}</div>
                        <div class="stat-lbl">Verified Reports</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">🚒</div>
                    <div>
                        <div class="stat-val">${totalResources}</div>
                        <div class="stat-lbl">Fleet Size</div>
                    </div>
                </div>
                <div class="stat-card">
                    <div class="stat-icon">🟢</div>
                    <div>
                        <div class="stat-val" style="color:var(--success);">${availableResources}</div>
                        <div class="stat-lbl">Available Units</div>
                    </div>
                </div>
            </div>

            <!-- Admin Pending Rescue Team Approvals -->
            <c:if test="${not empty pendingRescueTeams}">
                <div class="card" id="pending-approvals" style="border-left: 4px solid var(--warning);">
                    <div class="card-header" style="background:#fffbeb;">
                        <span style="color:#92400e; font-weight:700;">⏳ Pending Rescue Team Account Approvals (${pendingRescueTeams.size()})</span>
                        <span class="badge badge-pending">Approval Required</span>
                    </div>
                    <div class="card-body" style="padding: 0;">
                        <div class="table-responsive">
                            <table class="table">
                                <thead>
                                    <tr>
                                        <th>User ID</th>
                                        <th>Full Name</th>
                                        <th>Username</th>
                                        <th>Email Address</th>
                                        <th>Assign Operational Resource Unit</th>
                                        <th>Status</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <c:forEach var="pending" items="${pendingRescueTeams}">
                                        <tr>
                                            <td><strong><c:out value="${pending.userId}"/></strong></td>
                                            <td><c:out value="${pending.fullName}"/></td>
                                            <td><code><c:out value="${pending.username}"/></code></td>
                                            <td><c:out value="${pending.email}"/></td>
                                            <td>
                                                <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin:0; display:flex; gap:0.5rem; align-items:center;">
                                                    <input type="hidden" name="action" value="approve_rescue_team">
                                                    <input type="hidden" name="targetUsername" value="${pending.username}">
                                                    <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                                    <select name="assignedUnitId" required style="padding:0.4rem 0.6rem; font-size:0.85rem; border-radius:6px; border:1px solid #cbd5e1; background:#fff; min-width: 220px;">
                                                        <option value="" disabled selected>-- Select Resource Unit --</option>
                                                        <c:forEach var="res" items="${resources}">
                                                            <option value="${res.id}">${res.id} &mdash; ${res.type.displayName} (${res.location})</option>
                                                        </c:forEach>
                                                    </select>
                                                    <button type="submit" class="btn btn-sm btn-success">✓ Approve &amp; Assign</button>
                                                </form>
                                            </td>
                                            <td><span class="badge badge-pending">Awaiting Approval</span></td>
                                        </tr>
                                    </c:forEach>
                                </tbody>
                            </table>
                        </div>
                    </div>
                </div>
            </c:if>

            <!-- Admin Section: Emergency Report Verification Desk (Requirement 3 & 4) -->
            <div class="card" id="verify-reports" style="border-left: 4px solid #f59e0b;">
                <div class="card-header" style="background:#fffbeb; display:flex; justify-content:space-between; align-items:center;">
                    <div>
                        <span style="color:#92400e; font-weight:700; font-size:1.05rem;">📋 Emergency Report Verification Desk</span>
                        <div style="font-size:0.75rem; color:#b45309; margin-top:0.15rem;">
                            Review incoming citizen reports, check automated preliminary warnings, and authorize for resource allocation
                        </div>
                    </div>
                    <div>
                        <c:if test="${pendingVerificationCount > 0}">
                            <span class="badge badge-high" style="font-size:0.8rem; padding:0.25rem 0.6rem;">${pendingVerificationCount} Awaiting Review</span>
                        </c:if>
                    </div>
                </div>
                <div class="card-body" style="padding: 0;">
                    <div class="table-responsive">
                        <table class="table">
                            <thead>
                                <tr>
                                    <th>Incident ID</th>
                                    <th>Type &amp; Severity</th>
                                    <th>Location &amp; Details</th>
                                    <th>Citizen / Reporter</th>
                                    <th>Submitted</th>
                                    <th>Preliminary Checks</th>
                                    <th>Verification Status</th>
                                    <th>Decision Notes</th>
                                    <th style="min-width: 280px;">Verification Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:choose>
                                    <c:when test="${empty emergencies}">
                                        <tr>
                                            <td colspan="9" style="text-align:center; padding: 2.5rem; color: var(--text-muted);">
                                                No emergency reports currently filed in the system.
                                            </td>
                                        </tr>
                                    </c:when>
                                    <c:otherwise>
                                        <c:forEach var="e" items="${emergencies}">
                                            <tr style="${e.severity == 'HIGH' && (e.verificationStatus == 'PENDING_VERIFICATION' || e.verificationStatus == 'UNDER_VERIFICATION') ? 'background:#fff5f5;' : ''}">
                                                <td>
                                                    <strong><c:out value="${e.id}"/></strong>
                                                    <c:if test="${e.severity == 'HIGH'}">
                                                        <div><span class="badge-urgent">🚨 URGENT</span></div>
                                                    </c:if>
                                                </td>
                                                <td>
                                                    <div><strong><c:out value="${e.type.displayName}"/></strong></div>
                                                    <c:choose>
                                                        <c:when test="${e.severity == 'HIGH'}"><span class="badge badge-high">High (${e.severity.priorityValue})</span></c:when>
                                                        <c:when test="${e.severity == 'MEDIUM'}"><span class="badge badge-medium">Medium (${e.severity.priorityValue})</span></c:when>
                                                        <c:otherwise><span class="badge badge-low">Low (${e.severity.priorityValue})</span></c:otherwise>
                                                    </c:choose>
                                                    <div style="font-size:0.75rem; color:var(--text-muted); margin-top:0.2rem;">${e.peopleAffected} persons</div>
                                                </td>
                                                <td>
                                                    <strong><c:out value="${e.location}"/></strong>
                                                    <c:if test="${not empty e.description}">
                                                        <div style="font-size:0.78rem; color:#475569; margin-top:0.25rem; font-style:italic;">
                                                            "<c:out value="${e.description}"/>"
                                                        </div>
                                                    </c:if>
                                                </td>
                                                <td>
                                                    <div><strong><c:out value="${e.reportedBy}"/></strong></div>
                                                    <c:if test="${not empty e.reportedByUserId}">
                                                        <span style="font-size:0.72rem; color:var(--text-muted);">[<c:out value="${e.reportedByUserId}"/>]</span>
                                                    </c:if>
                                                </td>
                                                <td>
                                                    <span style="font-size:0.8rem; color:var(--text-muted);"><c:out value="${e.reportedAt}"/></span>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.hasPreliminaryWarning()}">
                                                            <div class="warning-tag">
                                                                <c:out value="${e.preliminaryWarning}"/>
                                                            </div>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span style="color:var(--success); font-size:0.8rem; font-weight:600;">✓ Automated Checks Passed</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.verificationStatus == 'PENDING_VERIFICATION'}">
                                                            <span class="badge badge-verif-pending">⏳ Pending Review</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'UNDER_VERIFICATION'}">
                                                            <span class="badge badge-verif-under">🔍 Under Review</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'VERIFIED'}">
                                                            <span class="badge badge-verif-verified">✓ Verified</span>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'REJECTED'}">
                                                            <span class="badge badge-verif-rejected">✕ Rejected</span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span class="badge badge-pending">${e.verificationStatus}</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${not empty e.verificationNote}">
                                                            <div style="font-size:0.82rem; color:#334155; font-weight:500;">
                                                                <c:out value="${e.verificationNote}"/>
                                                            </div>
                                                            <c:if test="${not empty e.verifiedBy}">
                                                                <div style="font-size:0.72rem; color:var(--text-muted); margin-top:0.2rem;">
                                                                    By @<c:out value="${e.verifiedBy}"/> at <c:out value="${e.verifiedAt}"/>
                                                                </div>
                                                            </c:if>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span style="color:var(--text-muted); font-size:0.8rem;">No notes</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${e.verificationStatus == 'PENDING_VERIFICATION'}">
                                                            <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin:0;">
                                                                <input type="hidden" name="action" value="verify_emergency_report">
                                                                <input type="hidden" name="emergencyId" value="${e.id}">
                                                                <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                                                <input type="text" name="verificationNote" placeholder="Optional review/rejection note..." style="padding:0.35rem 0.5rem; font-size:0.78rem; border-radius:4px; border:1px solid #cbd5e1; width:100%; margin-bottom:0.35rem;">
                                                                <div style="display:flex; gap:0.35rem;">
                                                                    <button type="submit" name="verificationAction" value="under_verification" class="btn btn-sm btn-outline" style="color:#0284c7; border-color:#bae6fd; font-size:0.75rem; padding:0.25rem 0.5rem;" title="Mark Under Investigation">🔍 Review</button>
                                                                    <button type="submit" name="verificationAction" value="verify" class="btn btn-sm btn-success" style="font-size:0.75rem; padding:0.25rem 0.5rem;" title="Approve incident for resource dispatch">✓ Verify</button>
                                                                    <button type="submit" name="verificationAction" value="reject" class="btn btn-sm" style="background:#ef4444; color:#fff; font-size:0.75rem; padding:0.25rem 0.5rem;" onclick="return confirm('Reject report ${e.id}? It will be barred from resource allocation.');">✕ Reject</button>
                                                                </div>
                                                            </form>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'UNDER_VERIFICATION'}">
                                                            <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin:0;">
                                                                <input type="hidden" name="action" value="verify_emergency_report">
                                                                <input type="hidden" name="emergencyId" value="${e.id}">
                                                                <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                                                <input type="text" name="verificationNote" placeholder="Verification note or rejection reason..." style="padding:0.35rem 0.5rem; font-size:0.78rem; border-radius:4px; border:1px solid #cbd5e1; width:100%; margin-bottom:0.35rem;">
                                                                <div style="display:flex; gap:0.35rem;">
                                                                    <button type="submit" name="verificationAction" value="verify" class="btn btn-sm btn-success" style="font-size:0.75rem; padding:0.25rem 0.5rem;">✓ Verify Emergency</button>
                                                                    <button type="submit" name="verificationAction" value="reject" class="btn btn-sm" style="background:#ef4444; color:#fff; font-size:0.75rem; padding:0.25rem 0.5rem;" onclick="return confirm('Reject report ${e.id}?');">✕ Reject</button>
                                                                </div>
                                                            </form>
                                                        </c:when>
                                                        <c:when test="${e.verificationStatus == 'VERIFIED'}">
                                                            <div style="color:var(--success); font-weight:600; font-size:0.8rem;">
                                                                ✓ Authorized for Dispatch
                                                            </div>
                                                            <c:if test="${e.status == 'PENDING'}">
                                                                <span style="font-size:0.72rem; color:var(--warning);">Ready for Allocation Engine</span>
                                                            </c:if>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <div style="color:var(--danger); font-weight:600; font-size:0.8rem;">
                                                                ✕ Excluded from Fleet Dispatch
                                                            </div>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                    </c:otherwise>
                                </c:choose>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>

            <!-- Admin Section 2: Resource Allocation Action & Trace -->
            <div class="card" id="resource-allocation" style="border-left: 4px solid var(--primary);">
                <div class="card-header">
                    <span>⚡ Automatic Resource Allocation Engine</span>
                    <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin:0;">
                        <input type="hidden" name="action" value="allocate">
                        <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                        <button type="submit" class="btn btn-success">
                            ⚡ Run Automatic Allocation Now
                        </button>
                    </form>
                </div>
                <c:if test="${not empty allocationLogs}">
                    <div class="card-body">
                        <div style="font-size:0.85rem; font-weight:600; color:#334155; margin-bottom:0.4rem;">
                            Algorithm Execution Trace:
                        </div>
                        <div class="log-box">
                            <c:forEach var="log" items="${allocationLogs}">
                                <div>&gt; <c:out value="${log}"/></div>
                            </c:forEach>
                        </div>
                    </div>
                </c:if>
            </div>

            <!-- Admin Two-Column Forms: Create Disaster Alert & Add Resource -->
            <div class="two-col-grid">

                <!-- Create Disaster Alert Form -->
                <div class="card" id="disaster-alerts">
                    <div class="card-header">
                        <span>📢 Publish Disaster Alert</span>
                    </div>
                    <div class="card-body">
                        <form action="${pageContext.request.contextPath}/dashboard" method="POST">
                            <input type="hidden" name="action" value="publish_alert">
                            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">

                            <div class="form-group">
                                <label for="alertTitle">Alert Headline Title *</label>
                                <input type="text" id="alertTitle" name="title" placeholder="e.g. Flash Flood Warning" required>
                            </div>

                            <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 1rem;">
                                <div class="form-group">
                                    <label for="alertSev">Alert Severity *</label>
                                    <select id="alertSev" name="severity" required>
                                        <c:forEach var="s" items="${severities}">
                                            <option value="${s.name()}">${s.displayName}</option>
                                        </c:forEach>
                                    </select>
                                </div>
                                <div class="form-group">
                                    <label for="affectedArea">Affected Area *</label>
                                    <input type="text" id="affectedArea" name="affectedArea" placeholder="e.g. Sinhagad Road, Pune" required>
                                </div>
                            </div>

                            <div class="form-group">
                                <label for="alertMsg">Advisory Message *</label>
                                <textarea id="alertMsg" name="message" rows="2" placeholder="Public safety instructions..." required></textarea>
                            </div>

                            <button type="submit" class="btn btn-primary" style="width: 100%;">
                                📢 Publish Alert to Public
                            </button>
                        </form>
                    </div>
                </div>

                <!-- Add Resource Form -->
                <div class="card" id="fleet-resources">
                    <div class="card-header">
                        <span>➕ Register Rescue Resource Unit</span>
                    </div>
                    <div class="card-body">
                        <form action="${pageContext.request.contextPath}/dashboard" method="POST">
                            <input type="hidden" name="action" value="add_resource">
                            <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">

                            <div class="form-group">
                                <label for="resType">Resource Unit Type *</label>
                                <select id="resType" name="type" required>
                                    <c:forEach var="rt" items="${resourceTypes}">
                                        <option value="${rt.name()}">${rt.displayName}</option>
                                    </c:forEach>
                                </select>
                            </div>

                            <div class="form-group">
                                <label for="resLoc">Station / Depot Base Location *</label>
                                <input type="text" id="resLoc" name="location" placeholder="e.g. Downtown Fire Station 1" required>
                            </div>

                            <div class="form-group">
                                <label for="operatorUsername">Assigned Operator Team</label>
                                <select id="operatorUsername" name="operatorUsername">
                                    <option value="rescueteam1">rescueteam1 (Alpha Rescue Unit)</option>
                                    <option value="rescueteam2">rescueteam2 (Beta Fire &amp; Hazard Unit)</option>
                                </select>
                            </div>

                            <button type="submit" class="btn btn-primary" style="width: 100%;">
                                ➕ Register Unit to Fleet
                            </button>
                        </form>
                    </div>
                </div>

            </div>

            <!-- Admin Section 3: Published Disaster Alerts List -->
            <div class="card">
                <div class="card-header">
                    <span>📢 Active Public Disaster Alerts (${alerts.size()})</span>
                </div>
                <div class="card-body">
                    <c:forEach var="a" items="${alerts}">
                        <div class="alert-card ${a.severity == 'HIGH' ? 'high' : (a.severity == 'MEDIUM' ? 'medium' : 'low')}">
                            <div class="alert-head">
                                <span class="alert-title"><strong>[${a.id}]</strong> <c:out value="${a.title}"/></span>
                                <c:choose>
                                    <c:when test="${a.severity == 'HIGH'}"><span class="badge badge-high">High Alert</span></c:when>
                                    <c:when test="${a.severity == 'MEDIUM'}"><span class="badge badge-medium">Advisory</span></c:when>
                                    <c:otherwise><span class="badge badge-low">Notice</span></c:otherwise>
                                </c:choose>
                            </div>
                            <div class="alert-body"><c:out value="${a.message}"/></div>
                            <div class="alert-meta">📍 Area: <strong><c:out value="${a.affectedArea}"/></strong> | Issued by: <c:out value="${a.publishedBy}"/> at <c:out value="${a.publishedAt}"/></div>
                        </div>
                    </c:forEach>
                </div>
            </div>

            <!-- Admin Section 4: All Emergency Requests Table -->
            <div class="card" id="emergency-management">
                <div class="card-header">
                    <span>🚨 All Emergency Requests (${emergencies.size()})</span>
                </div>
                <div class="card-body" style="padding: 0;">
                    <div class="table-responsive">
                        <table class="table">
                            <thead>
                                <tr>
                                    <th>ID</th>
                                    <th>Type</th>
                                    <th>Location</th>
                                    <th>Severity</th>
                                    <th>Affected</th>
                                    <th>Assigned Unit</th>
                                    <th>Reported By</th>
                                    <th>Status</th>
                                    <th>Action</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:forEach var="e" items="${emergencies}">
                                    <tr>
                                        <td><strong><c:out value="${e.id}"/></strong></td>
                                        <td><c:out value="${e.type.displayName}"/></td>
                                        <td><c:out value="${e.location}"/></td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${e.severity == 'HIGH'}"><span class="badge badge-high">High</span></c:when>
                                                <c:when test="${e.severity == 'MEDIUM'}"><span class="badge badge-medium">Medium</span></c:when>
                                                <c:otherwise><span class="badge badge-low">Low</span></c:otherwise>
                                            </c:choose>
                                        </td>
                                        <td>${e.peopleAffected}</td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${not empty e.assignedResourceName}">
                                                    <strong><c:out value="${e.assignedResourceName}"/></strong>
                                                    <c:if test="${not empty e.assignedTeam}">
                                                        <div style="font-size:0.75rem; color:var(--text-muted);">Team: <c:out value="${e.assignedTeam}"/></div>
                                                    </c:if>
                                                </c:when>
                                                <c:otherwise><span style="color: var(--text-muted);">&mdash;</span></c:otherwise>
                                            </c:choose>
                                        </td>
                                        <td><span style="font-size:0.85rem;"><c:out value="${e.reportedBy}"/></span></td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${e.status == 'PENDING'}"><span class="badge badge-pending">Pending</span></c:when>
                                                <c:when test="${e.status == 'ASSIGNED'}"><span class="badge badge-assigned">Assigned</span></c:when>
                                                <c:otherwise><span class="badge badge-completed">Completed</span></c:otherwise>
                                            </c:choose>
                                        </td>
                                        <td>
                                            <c:if test="${e.status == 'ASSIGNED'}">
                                                <form action="${pageContext.request.contextPath}/dashboard" method="POST" style="margin: 0;">
                                                    <input type="hidden" name="action" value="complete_emergency">
                                                    <input type="hidden" name="emergencyId" value="${e.id}">
                                                    <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
                                                    <button type="submit" class="btn btn-sm btn-success"
                                                            onclick="return confirm('Complete incident ${e.id} and release unit?');">
                                                        ✓ Complete
                                                    </button>
                                                </form>
                                            </c:if>
                                            <c:if test="${e.status != 'ASSIGNED'}">
                                                <span style="color: var(--text-muted); font-size: 0.85rem;">&mdash;</span>
                                            </c:if>
                                        </td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>

            <!-- Admin Section 5: All Fleet Resources Table -->
            <div class="card">
                <div class="card-header">
                    <span>🚒 Rescue Resources Fleet (${resources.size()})</span>
                </div>
                <div class="card-body" style="padding: 0;">
                    <div class="table-responsive">
                        <table class="table">
                            <thead>
                                <tr>
                                    <th>Resource ID</th>
                                    <th>Type</th>
                                    <th>Station / Depot Base Location</th>
                                    <th>Assigned Operator Team</th>
                                    <th>Operational Status</th>
                                    <th>Current Assignment</th>
                                </tr>
                            </thead>
                            <tbody>
                                <c:forEach var="r" items="${resources}">
                                    <tr>
                                        <td><strong><c:out value="${r.id}"/></strong></td>
                                        <td><c:out value="${r.type.displayName}"/></td>
                                        <td><c:out value="${r.location}"/></td>
                                        <td><span style="font-size:0.85rem;"><c:out value="${r.operatorUsername}"/></span></td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${r.status == 'AVAILABLE'}"><span class="badge badge-available">Available</span></c:when>
                                                <c:otherwise><span class="badge badge-assigned">Assigned</span></c:otherwise>
                                            </c:choose>
                                        </td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${not empty r.currentEmergencyId}"><strong><c:out value="${r.currentEmergencyId}"/></strong></c:when>
                                                <c:otherwise><span style="color: var(--text-muted);">&mdash;</span></c:otherwise>
                                            </c:choose>
                                        </td>
                                    </tr>
                                </c:forEach>
                            </tbody>
                        </table>
                    </div>
                </div>
            </div>

        </c:if>

    </div>

</body>
</html>
