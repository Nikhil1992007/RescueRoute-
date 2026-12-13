<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Authentication — RescueRoute</title>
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
            --bg-page: #0f172a;
            --bg-card: #ffffff;
            --text-main: #0f172a;
            --text-muted: #64748b;
            --border: #e2e8f0;
            --radius: 10px;
        }
        * { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Arial, sans-serif;
            background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%);
            color: var(--text-main);
            min-height: 100vh;
            display: flex;
            align-items: center;
            justify-content: center;
            padding: 2rem 1.25rem;
        }
        .auth-wrapper {
            width: 100%;
            max-width: 520px;
        }
        .brand-header {
            text-align: center;
            margin-bottom: 1.75rem;
            color: #ffffff;
        }
        .brand-logo {
            font-size: 2.75rem;
            margin-bottom: 0.25rem;
            display: inline-block;
        }
        .brand-title {
            font-size: 1.65rem;
            font-weight: 700;
            letter-spacing: -0.5px;
        }
        .brand-sub {
            font-size: 0.85rem;
            color: #94a3b8;
            margin-top: 0.25rem;
        }
        .card {
            background: var(--bg-card);
            border-radius: var(--radius);
            box-shadow: 0 10px 25px -5px rgba(0, 0, 0, 0.35), 0 8px 10px -6px rgba(0, 0, 0, 0.3);
            padding: 2rem;
        }

        /* Segmented Tab Switcher */
        .tab-switcher {
            display: flex;
            background: #f1f5f9;
            padding: 0.35rem;
            border-radius: 8px;
            margin-bottom: 1.5rem;
            gap: 0.35rem;
        }
        .tab-btn {
            flex: 1;
            padding: 0.65rem 0.5rem;
            font-size: 0.88rem;
            font-weight: 600;
            border: none;
            background: transparent;
            color: #64748b;
            border-radius: 6px;
            cursor: pointer;
            transition: all 0.2s;
            text-align: center;
        }
        .tab-btn.active {
            background: #ffffff;
            color: var(--primary);
            box-shadow: 0 1px 3px rgba(0, 0, 0, 0.1);
        }
        .tab-btn:hover:not(.active) {
            color: #1e293b;
        }

        .form-group {
            margin-bottom: 1.15rem;
        }
        .form-group label {
            display: block;
            font-size: 0.85rem;
            font-weight: 600;
            margin-bottom: 0.35rem;
            color: #334155;
        }
        .form-group input, .form-group select {
            width: 100%;
            padding: 0.68rem 0.85rem;
            border: 1px solid #cbd5e1;
            border-radius: 6px;
            font-size: 0.92rem;
            outline: none;
            transition: border-color 0.2s, box-shadow 0.2s;
            background-color: #fff;
        }
        .form-group input:focus, .form-group select:focus {
            border-color: var(--primary);
            box-shadow: 0 0 0 3px rgba(30, 64, 175, 0.15);
        }
        .form-helper {
            font-size: 0.75rem;
            color: #64748b;
            margin-top: 0.3rem;
            line-height: 1.4;
        }
        .form-helper.privacy {
            background: #f8fafc;
            border: 1px solid #e2e8f0;
            padding: 0.5rem 0.65rem;
            border-radius: 4px;
            color: #475569;
        }
        .form-helper.info-note {
            background: #eff6ff;
            border: 1px solid #bfdbfe;
            padding: 0.5rem 0.65rem;
            border-radius: 4px;
            color: #1e40af;
        }

        .two-cols {
            display: grid;
            grid-template-columns: 1fr 1fr;
            gap: 0.85rem;
        }

        .btn-submit {
            width: 100%;
            padding: 0.75rem;
            background: var(--primary);
            color: #ffffff;
            font-size: 0.98rem;
            font-weight: 600;
            border: none;
            border-radius: 6px;
            cursor: pointer;
            transition: background 0.2s;
            margin-top: 0.75rem;
        }
        .btn-submit:hover {
            background: var(--primary-hover);
        }

        .switch-footer {
            margin-top: 1.25rem;
            text-align: center;
            font-size: 0.85rem;
            color: #64748b;
            padding-top: 1rem;
            border-top: 1px solid var(--border);
        }
        .switch-footer a {
            color: var(--primary);
            font-weight: 600;
            text-decoration: none;
        }
        .switch-footer a:hover {
            text-decoration: underline;
        }

        .alert {
            padding: 0.75rem 1rem;
            border-radius: 6px;
            margin-bottom: 1.25rem;
            font-size: 0.875rem;
            display: flex;
            align-items: flex-start;
            gap: 0.6rem;
            line-height: 1.45;
        }
        .alert-error {
            background: var(--danger-bg);
            color: #991b1b;
            border: 1px solid #fecaca;
        }
        .alert-success {
            background: var(--success-bg);
            color: #14532d;
            border: 1px solid #bbf7d0;
        }

        /* Demo accounts cheat sheet */
        .demo-box {
            margin-top: 1.5rem;
            padding-top: 1.25rem;
            border-top: 1px solid var(--border);
        }
        .demo-title {
            font-size: 0.75rem;
            font-weight: 700;
            text-transform: uppercase;
            letter-spacing: 0.5px;
            color: var(--text-muted);
            margin-bottom: 0.75rem;
            display: flex;
            align-items: center;
            justify-content: space-between;
        }
        .demo-grid {
            display: flex;
            flex-direction: column;
            gap: 0.45rem;
        }
        .demo-chip {
            display: flex;
            justify-content: space-between;
            align-items: center;
            padding: 0.5rem 0.65rem;
            background: #f8fafc;
            border: 1px solid var(--border);
            border-radius: 6px;
            font-size: 0.8rem;
            cursor: pointer;
            transition: background 0.15s, border-color 0.15s;
        }
        .demo-chip:hover {
            background: #f1f5f9;
            border-color: #cbd5e1;
        }
        .role-tag {
            font-size: 0.7rem;
            font-weight: 700;
            padding: 0.15rem 0.4rem;
            border-radius: 4px;
            text-transform: uppercase;
        }
        .role-admin { background: #fee2e2; color: #dc2626; }
        .role-citizen { background: #e0f2fe; color: #0284c7; }
        .role-team { background: #fef3c7; color: #d97706; }
    </style>
</head>
<body>

<div class="auth-wrapper">

    <div class="brand-header">
        <div class="brand-logo">🚨</div>
        <div class="brand-title">RescueRoute</div>
        <div class="brand-sub">Dynamic Emergency Response &amp; Resource Allocation System</div>
    </div>

    <div class="card">

        <!-- Error & Info Banners -->
        <c:if test="${not empty sessionScope.loginError}">
            <div class="alert alert-error">
                <span>⚠️</span>
                <div>${sessionScope.loginError}</div>
            </div>
            <c:remove var="loginError" scope="session"/>
        </c:if>

        <c:if test="${not empty sessionScope.loginSuccess}">
            <div class="alert alert-success">
                <span>✅</span>
                <div>${sessionScope.loginSuccess}</div>
            </div>
            <c:remove var="loginSuccess" scope="session"/>
        </c:if>

        <c:if test="${param.msg == 'logged_out'}">
            <div class="alert alert-success">
                <span>✓</span>
                <div>You have been safely logged out. Session invalidated.</div>
            </div>
        </c:if>

        <!-- Segmented Tab Switcher -->
        <div class="tab-switcher">
            <button type="button" class="tab-btn" id="btnTabSignIn" onclick="switchTab('signin')">
                Already have an account? <strong>Sign In</strong>
            </button>
            <button type="button" class="tab-btn" id="btnTabRegister" onclick="switchTab('register')">
                New User? <strong>Register</strong>
            </button>
        </div>

        <!-- ============================================================= -->
        <!-- 1. SIGN IN FORM -->
        <!-- ============================================================= -->
        <div id="sectionSignIn">
            <form action="${pageContext.request.contextPath}/login" method="POST" id="signInForm">
                <input type="hidden" name="formType" value="signin">

                <div class="form-group">
                    <label for="identifier">Username or Email Address *</label>
                    <input type="text" id="identifier" name="identifier"
                           placeholder="e.g. citizen1 or rahul.sharma@example.com" required autofocus>
                    <div class="form-helper">Enter either your registered username or verified email address.</div>
                </div>

                <div class="form-group">
                    <label for="password">Password *</label>
                    <input type="password" id="password" name="password" placeholder="Enter your password" required>
                </div>

                <button type="submit" class="btn-submit" id="btnSignInSubmit">Sign In to Portal →</button>

                <div class="switch-footer">
                    Don't have an account yet?
                    <a href="javascript:void(0)" onclick="switchTab('register')">New User? Register here</a>
                </div>
            </form>

            <!-- Quick-Fill Demo Accounts -->
            <div class="demo-box">
                <div class="demo-title">
                    <span>Demo Accounts (Click to Auto-Fill)</span>
                    <span style="font-size: 0.65rem; color: #64748b;">In-Memory Only</span>
                </div>
                <div class="demo-grid">
                    <div class="demo-chip" onclick="fillDemo('admin', 'admin123')">
                        <div><strong>admin</strong> <span style="color:#64748b;">(admin123)</span></div>
                        <span class="role-tag role-admin">Admin</span>
                    </div>
                    <div class="demo-chip" onclick="fillDemo('citizen1', 'citizen123')">
                        <div><strong>citizen1</strong> <span style="color:#64748b;">(citizen123)</span></div>
                        <span class="role-tag role-citizen">Citizen</span>
                    </div>
                    <div class="demo-chip" onclick="fillDemo('citizen2', 'citizen123')">
                        <div><strong>citizen2</strong> <span style="color:#64748b;">(citizen123)</span></div>
                        <span class="role-tag role-citizen">Citizen</span>
                    </div>
                    <div class="demo-chip" onclick="fillDemo('rescueteam1', 'team123')">
                        <div><strong>rescueteam1</strong> <span style="color:#64748b;">(team123) &mdash; Unit RT-01</span></div>
                        <span class="role-tag role-team">Rescue Team</span>
                    </div>
                    <div class="demo-chip" onclick="fillDemo('rescueteam2', 'team123')">
                        <div><strong>rescueteam2</strong> <span style="color:#64748b;">(team123) &mdash; Unit FE-01</span></div>
                        <span class="role-tag role-team">Rescue Team</span>
                    </div>
                </div>
            </div>
        </div>

        <!-- ============================================================= -->
        <!-- 2. REGISTRATION FORM -->
        <!-- ============================================================= -->
        <div id="sectionRegister" style="display:none;">
            <form action="${pageContext.request.contextPath}/login" method="POST" id="registerForm">
                <input type="hidden" name="formType" value="register">

                <div class="form-group">
                    <label for="fullName">Full Name *</label>
                    <input type="text" id="fullName" name="fullName" placeholder="e.g. Aarav Deshmukh" required>
                </div>

                <div class="two-cols">
                    <div class="form-group">
                        <label for="regUsername">Username *</label>
                        <input type="text" id="regUsername" name="username"
                               placeholder="e.g. aarav_d" minlength="3" maxlength="20"
                               pattern="[a-zA-Z0-9_]+" title="3-20 characters: letters, numbers, underscores" required>
                    </div>

                    <div class="form-group">
                        <label for="regEmail">Email Address *</label>
                        <input type="email" id="regEmail" name="email"
                               placeholder="aarav@example.com" required>
                    </div>
                </div>

                <div class="form-group">
                    <label for="regRole">Role Selection *</label>
                    <select id="regRole" name="role" required onchange="onRoleChange(this.value)">
                        <option value="CITIZEN" selected>Citizen (Submit Requests &amp; View Public Alerts)</option>
                        <option value="RESCUE_TEAM">Rescue Team (Assigned Operations &amp; Mission Completion)</option>
                    </select>
                    <div id="teamApprovalNotice" class="form-helper info-note" style="display:none; margin-top:0.4rem;">
                        ℹ️ <strong>Administrator Approval Required:</strong> New Rescue Team accounts are created in a pending state. Central Dispatch (Admin) must approve the account and attach an operational resource unit before team logins are enabled.
                    </div>
                </div>

                <div class="form-group">
                    <label for="aadhaar">
                        Aadhaar Card Number 
                        <span id="aadhaarReqBadge" style="color:var(--danger); font-weight:600;">* (Mandatory for Citizens)</span>
                    </label>
                    <input type="text" id="aadhaar" name="aadhaar"
                           placeholder="12-digit fictional number (e.g. 987654321098)"
                           maxlength="14" pattern="[\d\s-]{12,14}">
                    <div class="form-helper privacy">
                        🔒 <strong>Aadhaar Privacy &amp; Security:</strong> Mandatory 12-digit number for Citizen registration (use fictional numbers for college demonstration). System displays strictly masked records (XXXXXXXX1234) and generates clean User IDs (CIT-xxx). Raw numbers are never stored in plain text or logged.
                    </div>
                </div>

                <div class="two-cols">
                    <div class="form-group">
                        <label for="regPassword">Password *</label>
                        <input type="password" id="regPassword" name="password"
                               placeholder="Min 6 characters" minlength="6" required>
                    </div>

                    <div class="form-group">
                        <label for="confirmPassword">Confirm Password *</label>
                        <input type="password" id="confirmPassword" name="confirmPassword"
                               placeholder="Re-enter password" minlength="6" required>
                    </div>
                </div>

                <button type="submit" class="btn-submit" id="btnRegisterSubmit">Create Account →</button>

                <div class="switch-footer">
                    Already have an account?
                    <a href="javascript:void(0)" onclick="switchTab('signin')">Already have an account? Sign In</a>
                </div>
            </form>
        </div>

    </div>

</div>

<script>
    function switchTab(tab) {
        const secSignIn = document.getElementById('sectionSignIn');
        const secRegister = document.getElementById('sectionRegister');
        const btnSignIn = document.getElementById('btnTabSignIn');
        const btnRegister = document.getElementById('btnTabRegister');

        if (tab === 'register') {
            secSignIn.style.display = 'none';
            secRegister.style.display = 'block';
            btnSignIn.classList.remove('active');
            btnRegister.classList.add('active');
            document.getElementById('fullName').focus();
        } else {
            secRegister.style.display = 'none';
            secSignIn.style.display = 'block';
            btnRegister.classList.remove('active');
            btnSignIn.classList.add('active');
            document.getElementById('identifier').focus();
        }
    }

    function fillDemo(username, password) {
        switchTab('signin');
        document.getElementById('identifier').value = username;
        document.getElementById('password').value = password;
        document.getElementById('btnSignInSubmit').focus();
    }

    function onRoleChange(role) {
        const notice = document.getElementById('teamApprovalNotice');
        const badge = document.getElementById('aadhaarReqBadge');
        const aadhaarInput = document.getElementById('aadhaar');
        if (role === 'RESCUE_TEAM') {
            notice.style.display = 'block';
            if (badge) badge.innerHTML = '<span style="color:var(--text-muted); font-weight:normal;">(Optional for Rescue Team)</span>';
            if (aadhaarInput) aadhaarInput.required = false;
        } else {
            notice.style.display = 'none';
            if (badge) badge.innerHTML = '<span style="color:var(--danger); font-weight:600;">* (Mandatory for Citizens)</span>';
            if (aadhaarInput) aadhaarInput.required = true;
        }
    }

    // Client-side password matching check
    document.getElementById('registerForm').addEventListener('submit', function (e) {
        const p1 = document.getElementById('regPassword').value;
        const p2 = document.getElementById('confirmPassword').value;
        if (p1 !== p2) {
            e.preventDefault();
            alert('Passwords do not match. Please verify your password entry.');
            document.getElementById('confirmPassword').focus();
            return false;
        }

        const role = document.getElementById('regRole').value;
        const aadhaarInput = document.getElementById('aadhaar').value.trim();

        if (role === 'CITIZEN' && aadhaarInput.length === 0) {
            e.preventDefault();
            alert('Aadhaar Card Number is mandatory for Citizen registration (use a 12-digit fictional number).');
            document.getElementById('aadhaar').focus();
            return false;
        }

        if (aadhaarInput.length > 0) {
            const cleaned = aadhaarInput.replace(/[\s-]/g, '');
            if (!/^\d{12}$/.test(cleaned)) {
                e.preventDefault();
                alert('Aadhaar number must contain exactly 12 digits (use fictional numbers for college demonstration).');
                document.getElementById('aadhaar').focus();
                return false;
            }
        }
    });

    // Initialize active tab from server attribute or URL parameter
    (function () {
        const urlParams = new URLSearchParams(window.location.search);
        const tabParam = urlParams.get('tab');
        const activeTabAttr = '${requestScope.activeTab}';

        if (tabParam === 'register' || activeTabAttr === 'register') {
            switchTab('register');
        } else {
            switchTab('signin');
        }
    })();
</script>

</body>
</html>
