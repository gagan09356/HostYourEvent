package com.hostyourevent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hostyourevent.exceptions.ApiException;
import com.hostyourevent.entity.AuthProvider;
import com.hostyourevent.entity.Role;
import com.hostyourevent.entity.User;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class JwtServiceTest {

    private static final String SECRET = "test-only-jwt-secret-key-at-least-32-characters-long";

    private JwtService jwtService;
    private User user;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, Duration.ofHours(1), Duration.ofDays(7));
        user = new User();
        user.setId(42L);
        user.setEmail("alice@example.com");
        user.setRole(Role.USER);
        user.setAuthProvider(AuthProvider.LOCAL);
    }

    @Test
    void createAccessToken_containsClaimsAndIsParsable() {
        String token = jwtService.createAccessToken(user);

        JwtService.AccessTokenClaims claims = jwtService.parseAccessToken(token);

        assertThat(claims.userId()).isEqualTo(42L);
        assertThat(claims.email()).isEqualTo("alice@example.com");
        assertThat(claims.role()).isEqualTo(Role.USER);
    }

    @Test
    void createRefreshToken_isRejectedByParseAccessToken() {
        String refreshToken = jwtService.createRefreshToken(user);

        assertThatThrownBy(() -> jwtService.parseAccessToken(refreshToken))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(api.getMessage()).isEqualTo("Access token required");
                });
    }

    @Test
    void parseAccessToken_rejectsTamperedToken() {
        String token = jwtService.createAccessToken(user);
        String[] parts = token.split("\\.");
        char flipped = parts[2].charAt(0) == 'a' ? 'b' : 'a';
        String tampered = parts[0] + "." + parts[1] + "." + flipped + parts[2].substring(1);

        assertThatThrownBy(() -> jwtService.parseAccessToken(tampered))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void parseAccessToken_rejectsTokenSignedWithDifferentSecret() {
        JwtService other = new JwtService(
                "another-test-jwt-secret-key-at-least-32-chars!!", Duration.ofHours(1), Duration.ofDays(7));
        String foreignToken = other.createAccessToken(user);

        assertThatThrownBy(() -> jwtService.parseAccessToken(foreignToken))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void parseAccessToken_rejectsGarbage() {
        assertThatThrownBy(() -> jwtService.parseAccessToken("not-a-jwt"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(api.getMessage()).isEqualTo("Invalid or expired token");
                });
    }

    @Test
    void parseClaims_returnsSubjectForAccessAndRefresh() {
        String access = jwtService.createAccessToken(user);
        String refresh = jwtService.createRefreshToken(user);

        assertThat(jwtService.parseClaims(access).getSubject()).isEqualTo("42");
        assertThat(jwtService.parseClaims(refresh).get(JwtService.CLAIM_TOKEN_TYPE, String.class))
                .isEqualTo(JwtService.TOKEN_TYPE_REFRESH);
    }
}
