package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.ActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionLogRepository extends JpaRepository<ActionLog, Long> {
	java.util.List<ActionLog> findAllByOrderByCreatedAtDesc();
}
