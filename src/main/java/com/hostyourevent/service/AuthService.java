package com.hostyourevent.service;

import com.hostyourevent.dtos.AuthTokensResponse;
import com.hostyourevent.dtos.LoginRequest;
import com.hostyourevent.dtos.SignupRequest;
import com.hostyourevent.dtos.UserResponse;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.repository.UserRepository;
import com.hostyourevent.utils.GoogleTokenVerifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuthService {

    private static final String PROVIDER_GOOGLE = "GOOGLE";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleTokenVerifier googleTokenVerifier;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            GoogleTokenVerifier googleTokenVerifier) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleTokenVerifier = googleTokenVerifier;
    }

    @Transactional
    public AuthTokensResponse signup(SignupRequest request) {
        if (isGoogleProvider(request.getProvider())) {
            return signupWithGoogle(request.getIdToken());
        }
        return signupLocal(request);
    }

    @Transactional
    public AuthTokensResponse login(LoginRequest request) {
        if (isGoogleProvider(request.getProvider())) {
            return loginWithGoogle(request.getIdToken());
        }
        return loginLocal(request);
    }

    @Transactional(readOnly = true)
    public UserResponse me(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole());
    }

    private AuthTokensResponse signupLocal(SignupRequest request) {
        requireLocalCredentials(request.getEmail(), request.getPassword());
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setFullName(trimToNull(request.getFullName()));
        user.setRole(Role.USER);
        user.setAuthProvider(AuthProvider.LOCAL);
        userRepository.save(user);
        return issueTokens(user);
    }

    private AuthTokensResponse signupWithGoogle(String idToken) {
        GoogleTokenVerifier.GoogleIdentity identity = googleTokenVerifier.verify(idToken);

        var bySubject = userRepository.findByGoogleSubject(identity.subject());
        if (bySubject.isPresent()) {
            return issueTokens(bySubject.get());
        }

        var byEmail = userRepository.findByEmailIgnoreCase(identity.email());
        if (byEmail.isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }

        User user = newGoogleUser(identity);
        userRepository.save(user);
        return issueTokens(user);
    }

    private AuthTokensResponse loginLocal(LoginRequest request) {
        requireLocalCredentials(request.getEmail(), request.getPassword());
        String email = normalizeEmail(request.getEmail());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (user.getAuthProvider() != AuthProvider.LOCAL || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return issueTokens(user);
    }

    private AuthTokensResponse loginWithGoogle(String idToken) {
        GoogleTokenVerifier.GoogleIdentity identity = googleTokenVerifier.verify(idToken);

        var bySubject = userRepository.findByGoogleSubject(identity.subject());
        if (bySubject.isPresent()) {
            return issueTokens(bySubject.get());
        }

        var byEmail = userRepository.findByEmailIgnoreCase(identity.email());
        if (byEmail.isPresent()) {
            User existing = byEmail.get();
            if (existing.getAuthProvider() != AuthProvider.GOOGLE
                    || (existing.getGoogleSubject() != null
                    && !existing.getGoogleSubject().equals(identity.subject()))) {
                throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
            }
            existing.setGoogleSubject(identity.subject());
            if (!StringUtils.hasText(existing.getFullName()) && StringUtils.hasText(identity.fullName())) {
                existing.setFullName(identity.fullName());
            }
            return issueTokens(existing);
        }

        User user = newGoogleUser(identity);
        userRepository.save(user);
        return issueTokens(user);
    }

    private User newGoogleUser(GoogleTokenVerifier.GoogleIdentity identity) {
        User user = new User();
        user.setEmail(identity.email());
        user.setFullName(trimToNull(identity.fullName()));
        user.setRole(Role.USER);
        user.setAuthProvider(AuthProvider.GOOGLE);
        user.setGoogleSubject(identity.subject());
        user.setPasswordHash(null);
        return user;
    }

    private AuthTokensResponse issueTokens(User user) {
        return new AuthTokensResponse(jwtService.createAccessToken(user), jwtService.createRefreshToken(user));
    }

    private boolean isGoogleProvider(String provider) {
        return PROVIDER_GOOGLE.equalsIgnoreCase(provider);
    }

    private void requireLocalCredentials(String email, String password) {
        if (!StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email and password are required");
        }
        if (password.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
