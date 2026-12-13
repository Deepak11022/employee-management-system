package com.ems.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Singleton database lock + claim for serializing initial administrator registration. */
@Entity
@Table(name = "admin_registration_lock")
public class AdminRegistrationLock {

    public static final Long SINGLETON_ID = 1L;

    @Id
    private Long id;

    @Column(nullable = false)
    private boolean claimed;

    public AdminRegistrationLock() { this.id = SINGLETON_ID; this.claimed = false; }
    public AdminRegistrationLock(Long id, boolean claimed) { this.id = id; this.claimed = claimed; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public boolean isClaimed() { return claimed; }
    public void setClaimed(boolean claimed) { this.claimed = claimed; }
}
