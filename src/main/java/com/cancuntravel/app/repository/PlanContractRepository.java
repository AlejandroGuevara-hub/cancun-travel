package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.PlanContract;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanContractRepository extends JpaRepository<PlanContract, Long> {
	List<PlanContract> findByUsernameOrderByCreatedAtDesc(String username);
}
