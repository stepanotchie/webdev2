package com.clinic.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A person who may log in to the clinic system (week 15). This is NOT the pet owner: owners are AppUser rows
 * and never log in. The database stores only the BCrypt hash of the password.
 */
@Entity
@Table(name = "staff_account")
public class StaffAccount {

    public static final String ROLE_READER = "READER";
    public static final String ROLE_MANAGER = "MANAGER";
    public static final String STATUS_ACTIVE = "ACTIVE";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "role_name", nullable = false, length = 20)
    private String role;

    @Column(name = "account_status", nullable = false, length = 10)
    private String accountStatus = STATUS_ACTIVE;

    @Column(name = "created_at", nullable = false)
    private LocalDate createdAt;

    protected StaffAccount() {
    }

    public StaffAccount(String username, String passwordHash, String role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = LocalDate.now();
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getAccountStatus() { return accountStatus; }
    public boolean isActive() { return STATUS_ACTIVE.equals(accountStatus); }

    // The hash must never leak through logging.
    @Override
    public String toString() {
        return "StaffAccount{id=" + id + ", username=" + username + ", role=" + role + "}";
    }
}
