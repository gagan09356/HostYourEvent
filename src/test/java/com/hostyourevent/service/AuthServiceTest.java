package com.hostyourevent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.hostyourevent.dtos.AuthTokensResponse;
import com.hostyourevent.dtos.LoginRequest;
import com.hostyourevent.dtos.SignupRequest;
import com.hostyourevent.dtos.UserResponse;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.utils.GoogleTokenVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private GoogleTokenVerifier googleTokenVerifier;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void signupLocal_createsUserWithRoleUserAndReturnsTokens() {
        SignupRequest request = localSignup("Alice@Example.com", "password123", "Alice");

        AuthTokensResponse tokens = authService.signup(request);

        assertThat(tokens.getAccessToken()).isNotBlank();
        assertThat(tokens.getRefreshToken()).isNotBlank();

        User saved = userRepository.findByEmailIgnoreCase("alice@example.com").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getAuthProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(passwordEncoder.matches("password123", saved.getPasswordHash())).isTrue();
        assertThat(jwtService.parseAccessToken(tokens.getAccessToken()).email())
                .isEqualTo("alice@example.com");
    }

    @Test
    void signupLocal_duplicateEmail_throwsConflict() {
        authService.signup(localSignup("dup@example.com", "password123", "One"));

        assertThatThrownBy(() -> authService.signup(localSignup("DUP@example.com", "password456", "Two")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(api.getMessage()).isEqualTo("Email already registered");
                });
    }

    @Test
    void signupLocal_shortPassword_throwsBadRequest() {
        SignupRequest request = localSignup("short@example.com", "short", null);

        assertThatThrownBy(() -> authService.signup(request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void loginLocal_success_returnsTokens() {
        authService.signup(localSignup("login@example.com", "password123", "Login"));

        AuthTokensResponse tokens = authService.login(localLogin("login@example.com", "password123"));

        assertThat(tokens.getAccessToken()).isNotBlank();
        assertThat(jwtService.parseAccessToken(tokens.getAccessToken()).email()).isEqualTo("login@example.com");
    }

    @Test
    void loginLocal_badPassword_throwsUnauthorized() {
        authService.signup(localSignup("badpw@example.com", "password123", null));

        assertThatThrownBy(() -> authService.login(localLogin("badpw@example.com", "wrong-password")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void loginLocal_unknownEmail_throwsUnauthorized() {
        assertThatThrownBy(() -> authService.login(localLogin("missing@example.com", "password123")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void signupWithGoogle_createsNewUserAsRoleUser() {
        when(googleTokenVerifier.verify("google-id-token"))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("sub-1", "guser@example.com", "G User"));

        AuthTokensResponse tokens = authService.signup(googleSignup("google-id-token"));

        User saved = userRepository.findByGoogleSubject("sub-1").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(saved.getEmail()).isEqualTo("guser@example.com");
        assertThat(tokens.getAccessToken()).isNotBlank();
    }

    @Test
    void signupWithGoogle_sameSubject_returnsTokensWithoutDuplicating() {
        when(googleTokenVerifier.verify(anyString()))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("sub-reuse", "reuse@example.com", "Reuse"));

        authService.signup(googleSignup("tok-1"));
        AuthTokensResponse second = authService.signup(googleSignup("tok-2"));

        assertThat(userRepository.count()).isEqualTo(1);
        assertThat(second.getAccessToken()).isNotBlank();
    }

    @Test
    void signupWithGoogle_emailOwnedByLocalAccount_throwsConflict() {
        authService.signup(localSignup("taken@example.com", "password123", "Local"));
        when(googleTokenVerifier.verify("google-conflict"))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("sub-new", "taken@example.com", "Google"));

        assertThatThrownBy(() -> authService.signup(googleSignup("google-conflict")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void loginWithGoogle_upsertCreatesUserWhenNew() {
        when(googleTokenVerifier.verify("google-login-new"))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("sub-login", "newg@example.com", "New G"));

        AuthTokensResponse tokens = authService.login(googleLogin("google-login-new"));

        User saved = userRepository.findByGoogleSubject("sub-login").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getAuthProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(tokens.getRefreshToken()).isNotBlank();
    }

    @Test
    void loginWithGoogle_emailBelongsToLocal_throwsConflict() {
        authService.signup(localSignup("localonly@example.com", "password123", "Local"));
        when(googleTokenVerifier.verify("google-vs-local"))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("sub-x", "localonly@example.com", "X"));

        assertThatThrownBy(() -> authService.login(googleLogin("google-vs-local")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void loginWithGoogle_emailBelongsToOtherGoogleSubject_throwsConflict() {
        User existing = new User();
        existing.setEmail("gsame@example.com");
        existing.setRole(Role.USER);
        existing.setAuthProvider(AuthProvider.GOOGLE);
        existing.setGoogleSubject("subject-a");
        userRepository.save(existing);

        when(googleTokenVerifier.verify("google-other-sub"))
                .thenReturn(new GoogleTokenVerifier.GoogleIdentity("subject-b", "gsame@example.com", "Other"));

        assertThatThrownBy(() -> authService.login(googleLogin("google-other-sub")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void me_returnsProfile() {
        AuthTokensResponse tokens = authService.signup(localSignup("me@example.com", "password123", "Me User"));
        Long userId = jwtService.parseAccessToken(tokens.getAccessToken()).userId();

        UserResponse profile = authService.me(userId);

        assertThat(profile.getId()).isEqualTo(userId);
        assertThat(profile.getEmail()).isEqualTo("me@example.com");
        assertThat(profile.getFullName()).isEqualTo("Me User");
        assertThat(profile.getRole()).isEqualTo(Role.USER);
    }

    @Test
    void me_unknownUser_throwsUnauthorized() {
        assertThatThrownBy(() -> authService.me(999_999L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    private static SignupRequest localSignup(String email, String password, String fullName) {
        SignupRequest request = new SignupRequest();
        request.setEmail(email);
        request.setPassword(password);
        request.setFullName(fullName);
        return request;
    }

    private static SignupRequest googleSignup(String idToken) {
        SignupRequest request = new SignupRequest();
        request.setProvider("GOOGLE");
        request.setIdToken(idToken);
        return request;
    }

    private static LoginRequest localLogin(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private static LoginRequest googleLogin(String idToken) {
        LoginRequest request = new LoginRequest();
        request.setProvider("GOOGLE");
        request.setIdToken(idToken);
        return request;
    }
}
