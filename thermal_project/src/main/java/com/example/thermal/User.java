package com.example.thermal;

import java.time.LocalDateTime;

public class User {
    private int id;
    private String username;
    private String role;
    private LocalDateTime createdAt;
    private LocalDateTime lastLogin;

    public User() {}

    public User(int id, String username, String role) {
        this.id = id;
        this.username = username;
        this.role = role;
    }

    public int getId()               { return id; }
    public void setId(int id)        { this.id = id; }

    public String getUsername()              { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getRole()          { return role; }
    public void setRole(String role) { this.role = role; }

    public LocalDateTime getCreatedAt()                    { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt)      { this.createdAt = createdAt; }

    public LocalDateTime getLastLogin()                    { return lastLogin; }
    public void setLastLogin(LocalDateTime lastLogin)      { this.lastLogin = lastLogin; }

    public boolean isAdmin()         { return "admin".equalsIgnoreCase(role); }

    @Override
    public String toString() {
        return username + " (" + role + ")";
    }
}
