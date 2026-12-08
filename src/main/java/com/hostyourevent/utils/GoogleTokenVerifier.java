package com.hostyourevent.utils;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.hostyourevent.exceptions.ApiException;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class GoogleTokenVerifier {

    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifier(@Value("${app.google.client-id}") String clientId) {
        if (!StringUtils.hasText(clientId)) {
            this.verifier = null;
        } else {
            this.verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(Collections.singletonList(clientId))
                    .build();
        }
    }

    public GoogleIdentity verify(String idToken) {
        if (!StringUtils.hasText(idToken)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Google idToken is required");
        }
        if (verifier == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Google sign-in is not configured");
        }
        try {
            GoogleIdToken googleIdToken = verifier.verify(idToken);
            if (googleIdToken == null) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Google ID token");
            }
            GoogleIdToken.Payload payload = googleIdToken.getPayload();
            String email = payload.getEmail();
            if (!StringUtils.hasText(email) || !Boolean.TRUE.equals(payload.getEmailVerified())) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Google account email is not verified");
            }
            String fullName = (String) payload.get("name");
            return new GoogleIdentity(payload.getSubject(), email.toLowerCase(), fullName);
        } catch (ApiException ex) {
            throw ex;
        } catch (GeneralSecurityException | IOException | IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Google ID token");
        }
    }

    public record GoogleIdentity(String subject, String email, String fullName) {
    }
}
