# VARELLION — Security & Production Readiness Checklist
## OWASP ASVS Alignment, Threat Modeling & Infrastructure Verification

> **Auditor Role:** Application Security Engineer & DevSecOps Lead  
> **Framework:** OWASP Top 10 (2021) & OWASP ASVS Level 2  
> **Status:** AUDITED & PRODUCTION-ALIGNED

---

## 1. Threat Modeling & OWASP Top 10 Review

### A01: Broken Access Control (CRITICAL)
- **Vulnerability:** Relying on client-side route guards alone.
- **Verification:**
  - Backend [`SecurityConfig.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/security/config/SecurityConfig.java) requires `.requestMatchers("/api/admin/**").hasRole("ADMIN")`.
  - All 5 Admin Controllers explicitly declare `@PreAuthorize("hasRole('ADMIN')")`.
  - Frontend MUST implement `AdminGuard.tsx` checking `user.role === 'ADMIN'`. If false, immediate redirect to `/403` or `/login`.
- **Verdict:** Backend is SECURE. Frontend guard must be upgraded.

### A02: Cryptographic Failures
- **Access Tokens:** Signed with HMAC-SHA256 (`JWT_SECRET` must be $\ge 256$ bits, loaded from `.env`).
- **Refresh Tokens:** Stored exclusively in `HttpOnly; SameSite=Lax; Secure` cookies. JavaScript cannot access them (protection against token theft via XSS).
- **Passwords:** Hashed with BCrypt (`BCryptPasswordEncoder` with strength 10+).

### A03: Injection
- **SQL Injection:** 100% mitigated. Spring Data JPA uses parameterized PreparedStatements across all entity repositories. Dynamic queries use typed criteria and safe parameter binding.

### A04: Insecure Design & Concurrency
- **Inventory Race Conditions:** Mitigated by `findByIdForUpdate` and canonical ascending UUID lock ordering.
- **Admin Elevation Bomb:** Mitigated by database trigger `trg_limit_max_admins` enforcing $\le 5$ admins.

### A05: Security Misconfiguration
- **CORS:** Configured in [`CorsConfig.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/security/config/CorsConfig.java). Restricted to `http://localhost:3000` (dev) and production domain from `FRONTEND_URL`. Wildcards (`*`) with credentials are completely prohibited.
- **Security Headers:** Strict headers enforced in `SecurityConfig`:
  - `X-Frame-Options: DENY` (Anti-Clickjacking)
  - `Content-Security-Policy: default-src 'self'; frame-ancestors 'none';`
  - `Strict-Transport-Security: max-age=31536000; includeSubDomains`

### A06: Vulnerable and Outdated Components
- **Java:** OpenJDK 21 LTS (Supported through 2029).
- **Spring Boot:** 3.3.4 (Active maintenance).
- **Node.js:** v22.22.1 LTS.

### A07: Identification and Authentication Failures
- **Account Lockout:** [`User.java`](file:///home/mohamed-saad/Desktop/BRAND/backend/src/main/java/com/varellion/store/security/entity/User.java) tracks `failedAttempts` and `lockoutTime`. Automatically locks for 15 minutes after 5 consecutive failed attempts.
- **Rate Limiting:** `RateLimitFilter.java` limits requests by client IP to throttle brute-force attacks.

### A08: Software and Data Integrity Failures
- **Database Migrations:** Flyway ensures reproducible, immutable database schema transitions.

### A09: Security Logging and Monitoring Failures
- **Audit History:** `OrderStatusHistory.java` records `previousStatus`, `newStatus`, `reason`, `changedAt`, and `actorId` (the admin who initiated the action).

---

## 2. Production Deployment & Infrastructure Checklist

| Checkpoint | Target Environment | Verified Current State | Action Required |
| :--- | :--- | :--- | :--- |
| **Backend VPS** | Hostinger Ubuntu VPS | Docker 29.6.0 & Compose active | Bind only to internal network; Nginx reverse proxy on 443 |
| **Frontend CDN** | Vercel Serverless | Next.js 15 standalone build | Set `NEXT_PUBLIC_API_URL` to production HTTPS domain |
| **Database Pooler** | Supabase AWS Pooler | Port 6543 (Transaction Pooler) | Verify connection limits: `maximum-pool-size=10` |
| **SSL/TLS** | Nginx Reverse Proxy | Let's Encrypt Certbot SSL | Enable automatic cert renewal cron |
| **Environment Secrets** | `.env` files | Excluded from git via `.gitignore` | Store in GitHub Actions secrets or Hostinger vault |
| **Database Backups** | Supabase Daily Backups | Active point-in-time recovery | Automated daily logical dump script |
