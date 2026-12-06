package com.varellion.store.security;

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
import com.varellion.store.security.service.AuthService;
import com.varellion.store.security.service.CustomUserDetailsService;
import com.varellion.store.security.service.GoogleTokenVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Mock
    private CustomUserDetailsService customUserDetailsService;

    @Mock
    private GoogleTokenVerifier googleTokenVerifier;

    @Mock
    private CustomerService customerService;

    @InjectMocks
    private AuthService authService;

    private User testUser;
    private UserDetails userDetails;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "adminEmails", "admin@varellion.com");

        testUser = User.builder()
                .id(1L)
                .email("test@varellion.com")
                .username("testuser")
                .password("$2a$10$hashedpassword")
                .role("USER")
                .enabled(true)
                .emailVerified(true)
                .failedAttempts(0)
                .build();

        userDetails = new org.springframework.security.core.userdetails.User(
                "test@varellion.com",
                "$2a$10$hashedpassword",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
    }

    @Test
    @DisplayName("Should successfully authenticate and return tokens on valid credentials")
    void testSuccessfulLogin() {
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("correctPassword", testUser.getPassword())).thenReturn(true);
        when(customUserDetailsService.loadUserByUsername(testUser.getEmail())).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("mock-access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("mock-refresh-token");

        LoginRequest request = new LoginRequest("test@varellion.com", "correctPassword");
        AuthResult result = authService.login(request);

        assertThat(result.response().getAccessToken()).isEqualTo("mock-access-token");
        assertThat(result.refreshToken()).isEqualTo("mock-refresh-token");
        assertThat(result.response().getEmail()).isEqualTo("test@varellion.com");
        assertThat(testUser.getFailedAttempts()).isEqualTo(0);
        verify(userRepository).save(testUser);
        verify(customerService).getOrCreateCustomerForUser(testUser.getUsername());
    }

    @Test
    @DisplayName("Should NOT auto-provision customer profile when admin logs in")
    void testAdminLoginDoesNotAutoProvisionCustomer() {
        testUser.setRole("ADMIN");
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("correctPassword", testUser.getPassword())).thenReturn(true);
        when(customUserDetailsService.loadUserByUsername(testUser.getEmail())).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("mock-access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("mock-refresh-token");

        LoginRequest request = new LoginRequest("test@varellion.com", "correctPassword");
        authService.login(request);

        verify(customerService, never()).getOrCreateCustomerForUser(anyString());
        verify(customerService, never()).getOrCreateCustomerForUser(anyString(), anyString());
    }

    @Test
    @DisplayName("Should increment failedAttempts and throw BadCredentialsException on wrong password")
    void testFailedLoginAttempt() {
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("wrongPassword", testUser.getPassword())).thenReturn(false);

        LoginRequest request = new LoginRequest("test@varellion.com", "wrongPassword");

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid username or password");

        assertThat(testUser.getFailedAttempts()).isEqualTo(1);
        verify(userRepository).save(testUser);
    }

    @Test
    @DisplayName("Should lock account for 15 minutes when reaching 5 failed attempts")
    void testAccountLockoutAfterFiveAttempts() {
        testUser.setFailedAttempts(4);
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("wrongPassword", testUser.getPassword())).thenReturn(false);

        LoginRequest request = new LoginRequest("test@varellion.com", "wrongPassword");

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account has been locked for 15 minutes");

        assertThat(testUser.getFailedAttempts()).isEqualTo(5);
        assertThat(testUser.getLockoutTime()).isNotNull();
        assertThat(testUser.getLockoutTime()).isAfter(LocalDateTime.now());
        verify(userRepository).save(testUser);
    }

    @Test
    @DisplayName("Should block login if account is currently locked")
    void testBlockedLoginWhenLocked() {
        testUser.setLockoutTime(LocalDateTime.now().plusMinutes(10));
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        LoginRequest request = new LoginRequest("test@varellion.com", "anyPassword");

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account is temporarily locked");
    }

    @Test
    @DisplayName("Should successfully register a new user and hash password")
    void testRegisterUser() {
        RegisterRequest request = new RegisterRequest("newuser", "new@varellion.com", "password123");

        when(userRepository.existsByEmail("new@varellion.com")).thenReturn(false);
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("$2a$10$encodedpassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(customUserDetailsService.loadUserByUsername("new@varellion.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("mock-access");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("mock-refresh");

        AuthResult result = authService.register(request);

        assertThat(result.response().getAccessToken()).isEqualTo("mock-access");
        assertThat(result.refreshToken()).isEqualTo("mock-refresh");
        assertThat(result.response().getEmail()).isEqualTo("new@varellion.com");
        verify(customerService).getOrCreateCustomerForUser("newuser");
    }

    @Test
    @DisplayName("Should successfully authenticate existing user via Google")
    void testGoogleLoginExistingUser() {
        com.varellion.store.security.dto.GoogleIdentity identity =
                new com.varellion.store.security.dto.GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("google-access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("google-refresh-token");

        com.varellion.store.security.dto.GoogleLoginRequest request =
                new com.varellion.store.security.dto.GoogleLoginRequest("valid-token");
        AuthResult result = authService.googleLogin(request);

        assertThat(result.response().getAccessToken()).isEqualTo("google-access-token");
        assertThat(result.refreshToken()).isEqualTo("google-refresh-token");
        assertThat(result.response().getEmail()).isEqualTo("test@varellion.com");
        assertThat(result.response().getMessage()).isEqualTo("Google login successful");
        verify(userRepository, never()).save(any(User.class));
        verify(customerService).getOrCreateCustomerForUser(testUser.getUsername(), "Test User");
    }

    @Test
    @DisplayName("Should automatically register and authenticate new user via Google")
    void testGoogleLoginNewUser() {
        com.varellion.store.security.dto.GoogleIdentity identity =
                new com.varellion.store.security.dto.GoogleIdentity("google-sub-456", "newgoogle@varellion.com", "Google Guy");

        when(googleTokenVerifier.verify("valid-new-token")).thenReturn(identity);
        when(userRepository.findByEmail("newgoogle@varellion.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any(String.class))).thenReturn("$2a$10$randompass");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDetails newUserDetails = new org.springframework.security.core.userdetails.User(
                "newgoogle@varellion.com",
                "$2a$10$randompass",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        when(customUserDetailsService.loadUserByUsername("newgoogle@varellion.com")).thenReturn(newUserDetails);
        when(jwtService.generateToken(newUserDetails)).thenReturn("new-access-token");
        when(jwtService.generateRefreshToken(newUserDetails)).thenReturn("new-refresh-token");

        com.varellion.store.security.dto.GoogleLoginRequest request =
                new com.varellion.store.security.dto.GoogleLoginRequest("valid-new-token");
        AuthResult result = authService.googleLogin(request);

        assertThat(result.response().getAccessToken()).isEqualTo("new-access-token");
        assertThat(result.refreshToken()).isEqualTo("new-refresh-token");
        assertThat(result.response().getEmail()).isEqualTo("newgoogle@varellion.com");
        verify(userRepository).save(any(User.class));
        verify(customerService).getOrCreateCustomerForUser(anyString(), eq("Google Guy"));
    }

    @Test
    @DisplayName("Should throw exception if Google user account is disabled")
    void testGoogleLoginDisabledUser() {
        testUser.setEnabled(false);
        com.varellion.store.security.dto.GoogleIdentity identity =
                new com.varellion.store.security.dto.GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        com.varellion.store.security.dto.GoogleLoginRequest request =
                new com.varellion.store.security.dto.GoogleLoginRequest("valid-token");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Account is disabled");
    }

    @Test
    @DisplayName("Should throw exception if Google identity lacks email")
    void testGoogleLoginMissingEmail() {
        com.varellion.store.security.dto.GoogleIdentity identity =
                new com.varellion.store.security.dto.GoogleIdentity("google-sub-123", "", "Test User");

        when(googleTokenVerifier.verify("token-no-email")).thenReturn(identity);

        com.varellion.store.security.dto.GoogleLoginRequest request =
                new com.varellion.store.security.dto.GoogleLoginRequest("token-no-email");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Google identity does not contain an email address");
    }

    @Test
    @DisplayName("Should successfully refresh tokens when valid refresh token is provided")
    void testRefreshTokenSuccess() {
        when(jwtService.extractUsername("valid-refresh-token")).thenReturn("test@varellion.com");
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(userDetails);
        when(jwtService.isRefreshTokenValid("valid-refresh-token", userDetails)).thenReturn(true);
        when(jwtService.generateToken(userDetails)).thenReturn("new-access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("new-refresh-token");
        when(userRepository.findByUsername("test@varellion.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        AuthResult result = authService.refreshToken("valid-refresh-token");

        assertThat(result.response().getAccessToken()).isEqualTo("new-access-token");
        assertThat(result.refreshToken()).isEqualTo("new-refresh-token");
        assertThat(result.response().getEmail()).isEqualTo("test@varellion.com");
        assertThat(result.response().getUsername()).isEqualTo("testuser");
        assertThat(result.response().getRole()).isEqualTo("USER");
        assertThat(result.response().getMessage()).isEqualTo("Token refreshed successfully");
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException when refresh token is null or blank")
    void testRefreshTokenNullOrBlank() {
        assertThatThrownBy(() -> authService.refreshToken(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Refresh token is required");

        assertThatThrownBy(() -> authService.refreshToken("   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Refresh token is required");
    }

    @Test
    @DisplayName("Should throw BadCredentialsException when username cannot be extracted from refresh token")
    void testRefreshTokenInvalidUsername() {
        when(jwtService.extractUsername("malformed-token")).thenReturn(null);

        assertThatThrownBy(() -> authService.refreshToken("malformed-token"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid refresh token");
    }

    @Test
    @DisplayName("Should throw BadCredentialsException when refresh token is expired or invalid")
    void testRefreshTokenInvalidOrExpired() {
        when(jwtService.extractUsername("expired-token")).thenReturn("test@varellion.com");
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(userDetails);
        when(jwtService.isRefreshTokenValid("expired-token", userDetails)).thenReturn(false);

        assertThatThrownBy(() -> authService.refreshToken("expired-token"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Expired or invalid refresh token");
    }

    @Test
    @DisplayName("P0 Fix: refreshToken MUST reject disabled users with BadCredentialsException")
    void testRefreshTokenFailsWhenUserDisabled() {
        UserDetails disabledDetails = new org.springframework.security.core.userdetails.User(
                "test@varellion.com",
                "$2a$10$hashedpassword",
                false, true, true, true,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        when(jwtService.extractUsername("valid-refresh-token")).thenReturn("test@varellion.com");
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(disabledDetails);

        assertThatThrownBy(() -> authService.refreshToken("valid-refresh-token"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Account is disabled");

        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
    }

    @Test
    @DisplayName("P0 Fix: refreshToken MUST reject locked users with LockedException")
    void testRefreshTokenFailsWhenUserLocked() {
        UserDetails lockedDetails = new org.springframework.security.core.userdetails.User(
                "test@varellion.com",
                "$2a$10$hashedpassword",
                true, true, true, false,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );

        when(jwtService.extractUsername("valid-refresh-token")).thenReturn("test@varellion.com");
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(lockedDetails);

        assertThatThrownBy(() -> authService.refreshToken("valid-refresh-token"))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account is locked");

        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
    }

    @Test
    @DisplayName("SEC-02: Should reject registration with reserved admin email with FORBIDDEN")
    void testRegisterRejectsReservedAdminEmail() {
        RegisterRequest request = new RegisterRequest("admin_wannabe", " Admin@Varellion.com ", "password123");

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(userRepository, never()).save(any(User.class));
        verify(customerService, never()).getOrCreateCustomerForUser(anyString());
        verify(customerService, never()).getOrCreateCustomerForUser(anyString(), anyString());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    @DisplayName("SEC-02: Should reject silent Google login linking to unverified local account with CONFLICT")
    void testGoogleLoginRejectsSilentLinkingToUnverifiedLocalAccount() {
        testUser.setEmailVerified(false);
        testUser.setRole("USER");
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
        verify(userRepository, never()).save(any(User.class));
        verify(customerService, never()).getOrCreateCustomerForUser(anyString(), anyString());
    }

    @Test
    @DisplayName("SEC-02: Should reject Google login for unverified admin email even when password is provided")
    void testGoogleLoginRejectsUnverifiedAdminEmailEvenWithPassword() {
        User unverifiedAdmin = User.builder()
                .id(99L)
                .email("admin@varellion.com")
                .username("admin")
                .password("$2a$10$hashedpassword")
                .role("ADMIN")
                .enabled(true)
                .emailVerified(false)
                .failedAttempts(0)
                .build();
        GoogleIdentity identity = new GoogleIdentity("google-sub-admin", "admin@varellion.com", "Admin User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("admin@varellion.com")).thenReturn(Optional.of(unverifiedAdmin));

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token", "correctPassword");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("SEC-02: Should link unverified account via Google when valid password is provided and mark verified")
    void testGoogleLoginLinksUnverifiedAccountWithValidPasswordAndMarksVerified() {
        testUser.setEmailVerified(false);
        testUser.setFailedAttempts(3);
        testUser.setLockoutTime(LocalDateTime.now().minusMinutes(5));
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("correctPassword", testUser.getPassword())).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(customUserDetailsService.loadUserByUsername("test@varellion.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("google-access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("google-refresh-token");

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token", "correctPassword");
        AuthResult result = authService.googleLogin(request);

        assertThat(result.response().getAccessToken()).isEqualTo("google-access-token");
        assertThat(result.refreshToken()).isEqualTo("google-refresh-token");
        assertThat(testUser.isEmailVerified()).isTrue();
        assertThat(testUser.getFailedAttempts()).isEqualTo(0);
        assertThat(testUser.getLockoutTime()).isNull();
        verify(userRepository, atLeastOnce()).save(testUser);
        verify(customerService).getOrCreateCustomerForUser(testUser.getUsername(), "Test User");
    }

    @Test
    @DisplayName("SEC-02: Should increment failedAttempts, lock on 5th wrong password, and block when locked during Google linking")
    void testGoogleLoginUnverifiedAccountWrongPasswordIncrementsFailedAttemptsAndLocks() {
        testUser.setEmailVerified(false);
        testUser.setFailedAttempts(0);
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("wrongPassword", testUser.getPassword())).thenReturn(false);

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token", "wrongPassword");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid username or password");
        assertThat(testUser.getFailedAttempts()).isEqualTo(1);
        assertThat(testUser.isEmailVerified()).isFalse();
        verify(userRepository).save(testUser);

        // 5th consecutive failed attempt locks the account
        testUser.setFailedAttempts(4);
        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account has been locked for 15 minutes");
        assertThat(testUser.getFailedAttempts()).isEqualTo(5);
        assertThat(testUser.getLockoutTime()).isNotNull();
        assertThat(testUser.getLockoutTime()).isAfter(LocalDateTime.now());
        assertThat(testUser.isEmailVerified()).isFalse();

        // Already locked account rejects without checking password
        reset(passwordEncoder);
        testUser.setLockoutTime(LocalDateTime.now().plusMinutes(10));
        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account is temporarily locked");
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    @DisplayName("SEC-02: Should create brand-new admin user with verified email via Google without provisioning customer")
    void testGoogleLoginNewAdminEmailCreatesAdminWithVerifiedEmail() {
        GoogleIdentity identity = new GoogleIdentity("google-sub-admin", "admin@varellion.com", "Admin User");

        when(googleTokenVerifier.verify("valid-admin-token")).thenReturn(identity);
        when(userRepository.findByEmail("admin@varellion.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(any(String.class))).thenReturn("$2a$10$randompass");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDetails adminDetails = new org.springframework.security.core.userdetails.User(
                "admin@varellion.com",
                "$2a$10$randompass",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        when(customUserDetailsService.loadUserByUsername("admin@varellion.com")).thenReturn(adminDetails);
        when(jwtService.generateToken(adminDetails)).thenReturn("admin-access-token");
        when(jwtService.generateRefreshToken(adminDetails)).thenReturn("admin-refresh-token");

        AuthResult result = authService.googleLogin(new GoogleLoginRequest("valid-admin-token"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedAdmin = userCaptor.getValue();

        assertThat(savedAdmin.getEmail()).isEqualTo("admin@varellion.com");
        assertThat(savedAdmin.getRole()).isEqualTo("ADMIN");
        assertThat(savedAdmin.isEmailVerified()).isTrue();
        assertThat(result.response().getRole()).isEqualTo("ADMIN");
        verify(customerService, never()).getOrCreateCustomerForUser(anyString());
        verify(customerService, never()).getOrCreateCustomerForUser(anyString(), anyString());
    }

    @Test
    @DisplayName("SEC-02: Should reject admin email registration even with multi-entry whitespace adminEmails config")
    void testRegisterRejectsAdminEmailWithMultiEntryWhitespaceConfig() {
        ReflectionTestUtils.setField(authService, "adminEmails", "other@varellion.com, , Admin@Varellion.com ,");
        RegisterRequest request = new RegisterRequest("admin_wannabe", "admin@varellion.com", "password123");

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(userRepository, never()).save(any(User.class));
        verify(customerService, never()).getOrCreateCustomerForUser(anyString());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    @DisplayName("SEC-02: Should throw 409 CONFLICT when unverified account links Google with blank password")
    void testGoogleLoginUnverifiedAccountBlankPasswordThrows409() {
        testUser.setEmailVerified(false);
        testUser.setRole("USER");
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token", "   ");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(userRepository, never()).save(any(User.class));
        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
    }

    @Test
    @DisplayName("SEC-02: Should reject verified Google login when account is actively locked")
    void testGoogleLoginRejectsVerifiedUserWhenAccountLocked() {
        testUser.setEmailVerified(true);
        testUser.setLockoutTime(LocalDateTime.now().plusMinutes(10));
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(LockedException.class)
                .hasMessageContaining("Account is temporarily locked");

        verify(jwtService, never()).generateToken(any());
        verify(jwtService, never()).generateRefreshToken(any());
        verify(userRepository, never()).save(any(User.class));
        verify(customerService, never()).getOrCreateCustomerForUser(anyString(), anyString());
    }

    @Test
    @DisplayName("SEC-02: Should reject unverified legacy ADMIN role via Google even if email is not in adminEmails")
    void testGoogleLoginRejectsUnverifiedLegacyAdminRole() {
        testUser.setEmailVerified(false);
        testUser.setRole("ADMIN");
        GoogleIdentity identity = new GoogleIdentity("google-sub-123", "test@varellion.com", "Test User");

        when(googleTokenVerifier.verify("valid-token")).thenReturn(identity);
        when(userRepository.findByEmail("test@varellion.com")).thenReturn(Optional.of(testUser));

        GoogleLoginRequest request = new GoogleLoginRequest("valid-token", "correctPassword");

        assertThatThrownBy(() -> authService.googleLogin(request))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(jwtService, never()).generateToken(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("SEC-02: login and googleLogin @Transactional must configure noRollbackFor BadCredentialsException and LockedException")
    void testTransactionalNoRollbackForSecurityExceptions() throws NoSuchMethodException {
        Transactional loginTx = AuthService.class.getMethod("login", LoginRequest.class)
                .getAnnotation(Transactional.class);
        Transactional googleLoginTx = AuthService.class.getMethod("googleLogin", GoogleLoginRequest.class)
                .getAnnotation(Transactional.class);

        assertThat(loginTx).isNotNull();
        assertThat(loginTx.noRollbackFor())
                .contains(BadCredentialsException.class, LockedException.class);

        assertThat(googleLoginTx).isNotNull();
        assertThat(googleLoginTx.noRollbackFor())
                .contains(BadCredentialsException.class, LockedException.class);
    }
}
