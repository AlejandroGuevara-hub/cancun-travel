package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<AppUser, Long> {
	List<AppUser> findByRoleAndEnabledTrue(Role role);
	Optional<AppUser> findByUsername(String username);
	boolean existsByUsername(String username);
}
