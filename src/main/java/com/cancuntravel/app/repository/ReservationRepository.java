package com.cancuntravel.app.repository;

import com.cancuntravel.app.domain.Reservation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ReservationRepository extends JpaRepository<Reservation, Long> { List<Reservation> findByUsernameOrderByCreatedAtDesc(String username); }
