package com.hostyourevent.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public class SignupRequest {

    @Email
    @Size(max = 255)
    private String email;

    @Size(min = 8, max = 128)
    private String password;

    @Size(max = 255)
    private String fullName;

    private String provider;

    private String idToken;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getIdToken() {
        return idToken;
    }

    public void setIdToken(String idToken) {
        this.idToken = idToken;
    }
}
