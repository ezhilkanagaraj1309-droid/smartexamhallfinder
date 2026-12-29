package com.college.exam.dto;

import java.time.Instant;

public class AdminProfileResponse {
    private String id;
    private String email;
    private String role;
    private boolean active;
    private Instant createdAt;

    public AdminProfileResponse() {
    }

    public AdminProfileResponse(String id, String email, String role, boolean active, Instant createdAt) {
        this.id = id;
        this.email = email;
        this.role = role;
        this.active = active;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
