package com.cancuntravel.app.service;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.domain.PlanContract;
import com.cancuntravel.app.domain.Reservation;
import com.cancuntravel.app.domain.TravelPlan;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.PlanContractRepository;
import com.cancuntravel.app.repository.ReservationRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;
import com.cancuntravel.app.repository.TripRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TravelService {
	private final TripRepository trips;
	private final ReservationRepository reservations;
	private final TravelPlanRepository plans;
	private final DiscountRepository discounts;
	private final PlanContractRepository contracts;
	private final ActionLogService logs;

	public TravelService(TripRepository trips, ReservationRepository reservations, TravelPlanRepository plans,
			DiscountRepository discounts, PlanContractRepository contracts, ActionLogService logs) {
		this.trips = trips; this.reservations = reservations; this.plans = plans; this.discounts = discounts; this.contracts = contracts; this.logs = logs;
	}

	@Transactional
	public void updateTrip(Long id, Trip form, String actor) {
		Trip t = trips.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (form.getVersion() == null || !form.getVersion().equals(t.getVersion()))
			throw new ResponseStatusException(HttpStatus.CONFLICT, "El viaje cambió; actualice la página antes de guardar");
		t.setName(form.getName()); t.setDestination(form.getDestination()); t.setDescription(form.getDescription());
		t.setStartDate(form.getStartDate()); t.setEndDate(form.getEndDate()); t.setPrice(form.getPrice()); t.setAvailable(form.getAvailable());
		logs.record(actor, "TRIP_UPDATE", "Viaje actualizado id=" + id);
	}

	@Transactional
	public void organize(Long id, AppUser guide, String notes, String actor) {
		Trip t = trips.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		t.setGuide(guide); t.setOrganizationNotes(notes);
		logs.record(actor, "TRIP_ORGANIZED", "Viaje id=" + id + (guide == null ? " sin guía" : " guía=" + guide.getUsername()));
	}

	@Transactional
	public boolean reserve(Long id, String username) {
		Trip trip = trips.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (trip.getAvailable() < 1 || trip.getStartDate().isBefore(LocalDate.now())) return false;
		trip.setAvailable(trip.getAvailable() - 1);
		reservations.save(new Reservation(trip, username));
		logs.record(username, "RESERVATION_CREATED", "Reserva de viaje id=" + id);
		return true;
	}

	@Transactional
	public PlanContract contractPlan(Long planId, String username, String discountCode) {
		TravelPlan plan = plans.findById(planId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!plan.isActive()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Plan no disponible");
		BigDecimal finalPrice = plan.getPrice();
		String appliedCode = null;
		if (discountCode != null && !discountCode.isBlank()) {
			Discount d = discounts.findByCodeIgnoreCase(discountCode.trim()).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código de descuento no válido"));
			if (!d.isActive()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código de descuento inactivo");
			finalPrice = applyDiscount(plan.getPrice(), d);
			appliedCode = d.getCode();
		} else if (plan.getDiscount() != null && plan.getDiscount().isActive()) {
			Discount d = plan.getDiscount();
			finalPrice = applyDiscount(plan.getPrice(), d);
			appliedCode = d.getCode();
		}
		PlanContract contract = new PlanContract(plan, username, finalPrice, appliedCode);
		contracts.save(contract);
		logs.record(username, "PLAN_CONTRACTED", "Plan id=" + planId + " precioFinal=" + finalPrice + (appliedCode == null ? "" : " desc=" + appliedCode));
		return contract;
	}

	private BigDecimal applyDiscount(BigDecimal price, Discount d) {
		return price.multiply(BigDecimal.ONE.subtract(d.getPercentage().divide(new BigDecimal("100")))).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
	}
}
