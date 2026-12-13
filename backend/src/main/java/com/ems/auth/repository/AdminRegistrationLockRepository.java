package com.ems.auth.repository;

import com.ems.auth.entity.AdminRegistrationLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Atomic singleton claim; DB serialization prevents concurrent first-admin creation. */
public interface AdminRegistrationLockRepository extends JpaRepository<AdminRegistrationLock, Long> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AdminRegistrationLock l SET l.claimed = true WHERE l.id = :id AND l.claimed = false")
    int tryAcquire(Long id);
}
