package com.ems.auth.repository;

import com.ems.auth.entity.User;
import com.ems.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByRoleAndEnabled(Role role, boolean enabled);

    long countByRole(Role role);
}
