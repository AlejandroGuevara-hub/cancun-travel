package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.TravelPlan;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TravelPlanRepository extends JpaRepository<TravelPlan, Long> {
	List<TravelPlan> findByActiveTrueOrderByNameAsc();
}
