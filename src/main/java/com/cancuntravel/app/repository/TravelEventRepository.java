package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.TravelEvent;
import org.springframework.data.jpa.repository.JpaRepository;
public interface TravelEventRepository extends JpaRepository<TravelEvent, Long> {}
