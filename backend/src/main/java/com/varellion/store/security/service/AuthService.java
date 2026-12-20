package com.varellion.store.security.service;

import com.varellion.store.common.exception.BusinessException;
import com.varellion.store.customer.service.CustomerService;
import com.varellion.store.security.dto.AuthResponse;
import com.varellion.store.security.dto.AuthResult;
import com.varellion.store.security.dto.GoogleIdentity;
import com.varellion.store.security.dto.GoogleLoginRequest;
import com.varellion.store.security.dto.LoginRequest;
import com.varellion.store.security.dto.RegisterRequest;
import com.varellion.store.security.entity.User;
import com.varellion.store.security.jwt.JwtService;
import com.varellion.store.security.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int LOCKOUT_MINUTES = 15;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CustomUserDetailsService customUserDetailsService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final CustomerService customerService;

    @Value("${ADMIN_EMAILS:admin@varellion.com}")
    private String adminEmails;

    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public AuthResult login(LoginRequest request) {
        String identifier = request.getIdentifier().trim();
        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier))
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        verifyPasswordWithLockout(user, request.getPassword());

        if (!user.isEnabled()) {
            throw new BadCredentialsException("Account is disabled. Please contact support.");
        }

        // Persist cleared failedAttempts / lockoutTime on successful login
        userRepository.save(user);

        // Auto-provision Customer profile upon successful login for non-admin accounts
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            customerService.getOrCreateCustomerForUser(user.getUsername());
        }

        UserDetails userDetails = customUserDetailsService.loadUserByUsername(user.getEmail());
        String accessToken = jwtService.generateToken(userDetails);
        String refreshToken = jwtService.generateRefreshToken(userDetails);

        AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .email(user.getEmail())
                .username(user.getUsername())
                .role(user.getRole())
                .message("Login successful")
                .build();

        return new AuthResult(response, refreshToken);
    }

    @Transactional
    public AuthResult register(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String username = request.getUsername().trim();

        if (isAdminEmail(email)) {
            throw new BusinessException("لا يمكن التسجيل بهذا البريد الإلكتروني عبر التسجيل العام", HttpStatus.FORBIDDEN);
        }

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email is already registered: " + email);
        }
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Username is already taken: " + username);
        }

        // SECURITY: Public registration always assigns USER role only.
        // Admin accounts must be created through a protected channel (seed migration or Google OAuth).
        // See 00_VARELLION_MASTER_BUILD_PROMPT.md — "Public administrator registration" is explicitly excluded.
        String role = "USER";

        User newUser = User.builder()
                .email(email)
                .username(username)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(role)
                .enabled(true)
                .emailVerified(false)
                .failedAttempts(0)
                .build();

        User savedUser = userRepository.save(newUser);

        // Auto-provision Customer profile immediately upon registration
        customerService.getOrCreateCustomerForUser(savedUser.getUsername());

        UserDetails userDetails = customUserDetailsService.loadUserByUsername(savedUser.getEmail());
        String accessToken = jwtService.generateToken(userDetails);
        String refreshToken = jwtService.generateRefreshToken(userDetails);

        AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .email(savedUser.getEmail())
                .username(savedUser.getUsername())
                .role(savedUser.getRole())
                .message("Registration successful")
                .build();

        return new AuthResult(response, refreshToken);
    }

    @Transactional(noRollbackFor = {BadCredentialsException.class, LockedException.class})
    public AuthResult googleLogin(GoogleLoginRequest request) {
        GoogleIdentity identity = googleTokenVerifier.verify(request.getIdToken());

        if (identity.email() == null || identity.email().isBlank()) {
            throw new IllegalArgumentException("Google identity does not contain an email address");
        }

        String email = identity.email().trim().toLowerCase(Locale.ROOT);

        User user = userRepository.findByEmail(email)
                .orElseGet(() -> {
                    String role = isAdminEmail(email) ? "ADMIN" : "USER";
                    String baseUsername = (identity.name() != null && !identity.name().isBlank())
                            ? identity.name().replaceAll("[^a-zA-Z0-9_]", "_").toLowerCase(Locale.ROOT)
                            : email.split("@")[0];
                    String username = baseUsername + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);

                    User newUser = User.builder()
                            .username(username)
                            .email(email)
                            .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                            .role(role)
                            .enabled(true)
                            .emailVerified(true)
                            .failedAttempts(0)
                            .build();
                    return userRepository.save(newUser);
                });

        if (!user.isEnabled()) {
            throw new BadCredentialsException("Account is disabled. Please contact support.");
        }

        ensureNotLocked(user);

        if (!user.isEmailVerified()) {
            if (isAdminEmail(email) || "ADMIN".equalsIgnoreCase(user.getRole())) {
                throw new BusinessException("لا يمكن ربط هذا الحساب الإداري غير الموثق عبر Google. يرجى التواصل مع إدارة النظام.", HttpStatus.CONFLICT);
            }
            if (request.getPassword() == null || request.getPassword().isBlank()) {
                throw new BusinessException("يوجد حساب مسجل مسبقاً بهذا البريد الإلكتروني. يرجى إدخال كلمة المرور لتأكيد الملكية وربط حساب Google.", HttpStatus.CONFLICT);
            }
            verifyPasswordWithLockout(user, request.getPassword());
            user.setEmailVerified(true);
            userRepository.save(user);
        }

        // Auto-provision Customer profile upon Google Login for customer accounts
        if (!"ADMIN".equalsIgnoreCase(user.getRole())) {
            customerService.getOrCreateCustomerForUser(user.getUsername(), identity.name());
        }

        UserDetails details = customUserDetailsService.loadUserByUsername(user.getEmail());
        String accessToken = jwtService.generateToken(details);
        String refreshToken = jwtService.generateRefreshToken(details);

        AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .email(user.getEmail())
                .username(user.getUsername())
                .role(user.getRole())
                .message("Google login successful")
                .build();

        return new AuthResult(response, refreshToken);
    }

    /**
     * Non-throwing check for whether a presented refresh token cookie corresponds
     * to a valid, active session. Enables silent frontend bootstrap without emitting
     * 400/401 errors in guest browser consoles.
     */
    public boolean hasValidRefreshSession(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return false;
        }
        try {
            String username = jwtService.extractUsername(refreshToken);
            if (username == null || username.isBlank()) {
                return false;
            }
            UserDetails userDetails = customUserDetailsService.loadUserByUsername(username);
            return jwtService.isRefreshTokenValid(refreshToken, userDetails);
        } catch (Exception ex) {
            return false;
        }
    }

    public AuthResult refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("Refresh token is required");
        }

        String username = jwtService.extractUsername(refreshToken);
        if (username == null) {
            throw new BadCredentialsException("Invalid refresh token");
        }

        UserDetails userDetails = customUserDetailsService.loadUserByUsername(username);

        if (!userDetails.isEnabled()) {
            throw new BadCredentialsException("Account is disabled. Please contact support.");
        }

        if (!userDetails.isAccountNonLocked()) {
            throw new LockedException("Account is locked. Please contact support.");
        }

        if (!jwtService.isRefreshTokenValid(refreshToken, userDetails)) {
            throw new BadCredentialsException("Expired or invalid refresh token");
        }

        String newAccessToken = jwtService.generateToken(userDetails);
        String newRefreshToken = jwtService.generateRefreshToken(userDetails);

        User user = userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmail(username))
                .orElse(null);

        String email = user != null ? user.getEmail() : userDetails.getUsername();
        String uname = user != null ? user.getUsername() : username;
        String role = user != null ? user.getRole() : "USER";

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(newAccessToken)
                .email(email)
                .username(uname)
                .role(role)
                .message("Token refreshed successfully")
                .build();

        return new AuthResult(authResponse, newRefreshToken);
    }

    private void ensureNotLocked(User user) {
        if (user.getLockoutTime() != null) {
            if (user.getLockoutTime().isAfter(LocalDateTime.now())) {
                throw new LockedException("Account is temporarily locked due to multiple failed login attempts. Please try again after 15 minutes.");
            } else {
                user.setLockoutTime(null);
                user.setFailedAttempts(0);
                userRepository.save(user);
            }
        }
    }

    private void verifyPasswordWithLockout(User user, String rawPassword) {
        ensureNotLocked(user);

        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            int attempts = (user.getFailedAttempts() != null ? user.getFailedAttempts() : 0) + 1;
            user.setFailedAttempts(attempts);

            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockoutTime(LocalDateTime.now().plusMinutes(LOCKOUT_MINUTES));
                userRepository.save(user);
                log.warn("Account locked for user: {} due to {} failed attempts", user.getEmail(), attempts);
                throw new LockedException("Account has been locked for 15 minutes due to 5 consecutive failed login attempts.");
            }

            userRepository.save(user);
            // SECURITY FIX (F6): Uniform error message prevents account enumeration.
            // Do NOT reveal remaining attempts count to the client.
            throw new BadCredentialsException("Invalid username or password");
        }

        user.setFailedAttempts(0);
        user.setLockoutTime(null);
    }

    private boolean isAdminEmail(String email) {
        if (email == null || email.isBlank() || adminEmails == null || adminEmails.isBlank()) {
            return false;
        }
        return Arrays.stream(adminEmails.split(","))
                .map(String::trim)
                .filter(admin -> !admin.isEmpty())
                .anyMatch(admin -> admin.equalsIgnoreCase(email));
    }
}
