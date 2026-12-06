# SEC-02: Pre-Account Takeover & Admin Privilege Lockout Remediation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eliminate the Pre-Account Takeover and Administrative Privilege Lockout vulnerability (`SEC-02`) by blocking public registration of reserved admin emails and forbidding silent Google OAuth linking to unverified local accounts without password-challenge verification.

**Architecture:** Harden `AuthService.register()` to reject reserved `ADMIN_EMAILS` before checking existence or creating a user. Harden `AuthService.googleLogin()` (with an optional `password` challenge on `GoogleLoginRequest`) so unverified local accounts (`emailVerified == false`) cannot be silently linked to a Google principal (`409 Conflict` unless the legitimate owner verifies their local password with lockout protection, and unverified admin-email rows are unconditionally blocked). Update `GoogleSignInButton` on the frontend to handle `409 Conflict` via an inline password-challenge step using the received Google ID token.

**Tech Stack:** Java 17, Spring Boot 3.3.4, Spring Security, JUnit 5, Mockito, MockMvc (Backend); Next.js 15, React 19, TypeScript, Vitest, React Testing Library (Frontend).

**Spec:** `VARELLION_AUDIT_REPORT.md` (Finding SEC-02: Pre-Account Takeover & Administrative Privilege Lockout)

---

## Global Constraints
- Preserve backward compatibility for normal customer local registration (`POST /api/auth/register` continues returning `AuthResponse` + HttpOnly refresh cookie for valid non-admin emails).
- Preserve backward compatibility for Google OAuth sign-in on brand-new accounts and already-verified accounts (`emailVerified == true`).
- Do NOT introduce an SMTP/mail dependency (no mail server is provisioned in `pom.xml` or production config).
- Keep error messages uniform against account enumeration on password checks (use existing `verifyPasswordWithLockout` semantics: `BadCredentialsException("Invalid username or password")` and 5-attempt 15-minute `LockedException`).
- Ensure all backend JUnit 5 tests (`mvn test`) and all frontend Vitest tests (`npm test -- --run`) + `tsc --noEmit` pass with zero regressions.

## Review Focus
1. Attacker registers `admin@varellion.com` (mixed case / padded whitespace, e.g. ` Admin@Varellion.com `) via `/api/auth/register`: rejected with `403 Forbidden`, no user saved, no customer provisioned.
2. Attacker pre-registers `victim@gmail.com` (`emailVerified=false`), then victim signs in via Google OAuth (`idToken` only, no `password`): rejected with `409 Conflict`, no silent linking, no tokens issued.
3. Unverified local `ADMIN_EMAILS` row pre-existing in DB: Google OAuth login is rejected with `409 Conflict` even if a password is supplied (never demotes admin or enables local-password admin takeover).
4. Legitimate user who registered locally (`emailVerified=false`) signs in with Google OAuth and provides the correct local password challenge: password verified, `emailVerified` becomes `true`, tokens issued; wrong password increments `failedAttempts` and triggers 15-minute lockout at 5 attempts.
5. Frontend `GoogleSignInButton` receiving `409 Conflict` keeps `idToken` strictly in React state (never `localStorage`), displays the inline password-challenge form, submits `loginWithGoogle(idToken, password)`, and clears state on cancel or success.

---

## Tasks

### Task 1: Backend Auth Hardening (`AuthService`, `GoogleLoginRequest`, Tests)

**Files:**
- Modify: `backend/src/main/java/com/varellion/store/security/dto/GoogleLoginRequest.java`
- Modify: `backend/src/main/java/com/varellion/store/security/service/AuthService.java:45-210`
- Modify: `backend/src/test/java/com/varellion/store/security/AuthServiceTest.java`
- Modify: `backend/src/test/java/com/varellion/store/security/AuthControllerTest.java`

**Interfaces:**
- Consumes: `BusinessException(String message, HttpStatus status)`, `UserRepository`, `PasswordEncoder`, `GoogleTokenVerifier`
- Produces:
  - `GoogleLoginRequest(String idToken)` (existing 1-arg constructor preserved) and `GoogleLoginRequest(String idToken, String password)` (`@AllArgsConstructor`)
  - `AuthService.register(RegisterRequest)` rejecting `isAdminEmail(email)` with `BusinessException(..., HttpStatus.FORBIDDEN)`
  - `AuthService.googleLogin(GoogleLoginRequest)` rejecting unverified existing accounts (`!user.isEmailVerified()`) with `BusinessException(..., HttpStatus.CONFLICT)` unless non-admin and valid local `password` challenge succeeds (marking `emailVerified = true`)

- [ ] **Step 1: Write failing tests in `AuthServiceTest.java` and `AuthControllerTest.java`**
  Add tests for:
  - `testRegisterRejectsReservedAdminEmail()` (mixed case / whitespace ` Admin@Varellion.com ` -> `BusinessException` with `HttpStatus.FORBIDDEN`, `userRepository.save` never called)
  - `testGoogleLoginRejectsSilentLinkingToUnverifiedLocalAccount()` (`emailVerified=false`, no password -> `BusinessException` with `HttpStatus.CONFLICT`, no JWT generated)
  - `testGoogleLoginRejectsUnverifiedAdminEmailEvenWithPassword()` (`admin@varellion.com` with `emailVerified=false` -> `BusinessException` with `HttpStatus.CONFLICT`)
  - `testGoogleLoginLinksUnverifiedAccountWithValidPasswordAndMarksVerified()` (`emailVerified=false` + valid password -> `emailVerified` becomes `true`, saved, tokens returned)
  - `testGoogleLoginUnverifiedAccountWrongPasswordIncrementsFailedAttemptsAndLocks()` (`emailVerified=false` + wrong password -> increments `failedAttempts`, locks at 5, throws `BadCredentialsException` / `LockedException`)
  - Controller tests in `AuthControllerTest.java` verifying `POST /api/auth/register` returns `403` on forbidden email (`BusinessException`) and `POST /api/auth/google` returns `409` on unverified conflict (`BusinessException`) when wired with `GlobalExceptionHandler`.

- [ ] **Step 2: Run tests to verify RED**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=AuthServiceTest,AuthControllerTest`
  Expected: FAIL on the newly added security assertions.

- [ ] **Step 3: Implement backend hardening in `GoogleLoginRequest.java` and `AuthService.java`**
  1. In `GoogleLoginRequest.java`: add `private String password;` (optional; retain `public GoogleLoginRequest(String idToken)` constructor for callers/tests).
  2. In `AuthService.java`:
     - Extract private helper `verifyPasswordWithLockout(User user, String rawPassword)` shared by `login()` and `googleLogin()` (eliminating duplicate lockout/failed-attempt logic).
     - In `register()`: check `if (isAdminEmail(email))` right after normalizing `email` and throw `new BusinessException("لا يمكن التسجيل بهذا البريد الإلكتروني عبر التسجيل العام", HttpStatus.FORBIDDEN);`.
     - In `googleLogin()`: when `userRepository.findByEmail(email)` finds an existing `User`:
       - If `!user.isEnabled()`, throw `BadCredentialsException("Account is disabled. Please contact support.")`.
       - If `!user.isEmailVerified()`:
         - If `isAdminEmail(email)`, throw `new BusinessException("لا يمكن ربط هذا الحساب الإداري غير الموثق عبر Google. يرجى التواصل مع إدارة النظام.", HttpStatus.CONFLICT);`.
         - If `request.getPassword() == null || request.getPassword().isBlank()`, throw `new BusinessException("يوجد حساب مسجل مسبقاً بهذا البريد الإلكتروني. يرجى إدخال كلمة المرور لتأكيد الملكية وربط حساب Google.", HttpStatus.CONFLICT);`.
         - Call `verifyPasswordWithLockout(user, request.getPassword());`, set `user.setEmailVerified(true);`, and `userRepository.save(user);`.

- [ ] **Step 4: Run tests to verify GREEN**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test -Dtest=AuthServiceTest,AuthControllerTest`
  Expected: All tests in `AuthServiceTest` and `AuthControllerTest` PASS.

---

### Task 2: Frontend Password-Challenged OAuth Linking & Error Handling

**Files:**
- Modify: `frontend/src/services/auth.ts:37-47`
- Modify: `frontend/src/context/AuthContext.tsx:25-30,158-175`
- Modify: `frontend/src/components/auth/GoogleSignInButton.tsx:80-261`
- Modify: `frontend/src/app/register/page.tsx:101-123`
- Test: `frontend/src/__tests__/auth/google-linking-challenge.test.tsx`

**Interfaces:**
- Consumes: `POST /api/auth/google` accepting `{ idToken, password? }`
- Produces:
  - `authService.googleLogin(idToken: string, password?: string): Promise<AuthResponse>`
  - `AuthContextValue.loginWithGoogle: (idToken: string, password?: string) => Promise<AuthResponse>`
  - Inline password-challenge UI inside `GoogleSignInButton` when backend responds with HTTP `409`

- [ ] **Step 1: Write failing tests in `frontend/src/__tests__/auth/google-linking-challenge.test.tsx`**
  Test:
  - `authService.googleLogin(idToken, password)` sends `{ idToken, password }` when `password` is provided and `{ idToken }` when omitted.
  - `GoogleSignInButton` displays an inline password-challenge form when `loginWithGoogle(idToken)` rejects with `ApiError(..., 409)`, submits `loginWithGoogle(idToken, password)` when user enters password and submits, and navigates to `safeRedirectUrl` on success.
  - Cancel clears the pending challenge and `idToken` from UI state; wrong password (`401`) shows error while allowing retry or cancel.

- [ ] **Step 2: Run tests to verify RED**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx vitest run src/__tests__/auth/google-linking-challenge.test.tsx`
  Expected: FAIL because `GoogleSignInButton` and `authService.googleLogin` do not support `409` password challenge yet.

- [ ] **Step 3: Implement frontend updates**
  1. Update `authService.googleLogin(idToken: string, password?: string)` in `frontend/src/services/auth.ts` to include `password` in JSON body only when non-empty.
  2. Update `AuthContext.tsx` `loginWithGoogle` signature & forwarding to `authService.googleLogin(idToken, password)`.
  3. Update `GoogleSignInButton.tsx` to store `pendingIdToken` in React state on `ApiError` status `409`, render a compact RTL Arabic password-challenge prompt with submit & cancel actions, and clear `pendingIdToken` on success or cancel.
  4. In `frontend/src/app/register/page.tsx`, ensure `403` forbidden registration errors display a clear Arabic message (`'هذا البريد الإلكتروني محجوز ولا يمكن استخدامه في التسجيل العام.'` or server message).

- [ ] **Step 4: Run tests to verify GREEN**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx vitest run src/__tests__/auth/google-linking-challenge.test.tsx && npx tsc --noEmit`
  Expected: PASS with 0 errors.

---

### Task 3: Full Backend & Frontend Regression Verification

**Files:**
- Test: All backend and frontend suites

- [ ] **Step 1: Run complete backend test suite**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/backend && mvn test`
  Expected: 0 failures, 0 errors.

- [ ] **Step 2: Run complete frontend test suite, typecheck, and production build**
  Run: `cd /home/mohamed-saad/Desktop/BRAND/frontend && npx tsc --noEmit && npm test -- --run && npm run build`
  Expected: 0 errors, all Vitest suites PASS, Next.js build exits 0.
