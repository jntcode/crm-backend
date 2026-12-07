package com.crm.backend.auth;

public class AuthResponse {
    private String token;
    private String name;
    private String email;
    /** True when the session belongs to the shared public demo account. */
    private boolean demo;

    public AuthResponse() {
    }

    public AuthResponse(String token, String name, String email) {
        this(token, name, email, false);
    }

    public AuthResponse(String token, String name, String email, boolean demo) {
        this.token = token;
        this.name = name;
        this.email = email;
        this.demo = demo;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public boolean isDemo() {
        return demo;
    }

    public void setDemo(boolean demo) {
        this.demo = demo;
    }
}
