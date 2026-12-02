package com.cancuntravel.app.config;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Budget;
import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.TravelEvent;
import com.cancuntravel.app.domain.TravelPlan;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.BudgetRepository;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.TravelEventRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;
import com.cancuntravel.app.repository.TripRepository;
import com.cancuntravel.app.repository.UserRepository;

import java.util.Locale;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("dev")
public class DevData {
	@Bean
	CommandLineRunner seedUsers(UserRepository users, PasswordEncoder encoder, TripRepository trips, BudgetRepository budgets, TravelEventRepository events, DiscountRepository discounts, TravelPlanRepository plans) {
		return args -> {
			for (Role role : Role.values()) {
				String name = role.name().toLowerCase(Locale.ROOT);
				if (!users.existsByUsername(name)) users.save(new AppUser(name, encoder.encode("Cancun2026!"), role));
			}
			if (budgets.count() == 0) {
				Budget budget = new Budget(); budget.setConcept("Transporte para excursión a cenotes"); budget.setAmount(new BigDecimal("3200.00")); budget.setCreatedBy("empleado"); budgets.save(budget);
			}
			if (events.count() == 0) {
				TravelEvent event = new TravelEvent(); event.setDescription("Salida de ejemplo hacia Isla Mujeres"); event.setEventAt(LocalDateTime.now().plusDays(30).withSecond(0).withNano(0)); event.setGuide("guia"); events.save(event);
			}
			Discount discount = null;
			if (discounts.count() == 0) {
				discount = new Discount(); discount.setCode("CARIBE10"); discount.setDescription("Descuento Caribe"); discount.setPercentage(new BigDecimal("10.00")); discount.setActive(true); discount = discounts.save(discount);
			} else {
				discount = discounts.findAll().stream().findFirst().orElse(null);
			}
			if (plans.count() == 0) {
				TravelPlan plan = new TravelPlan(); plan.setName("Plan Caribe Relax"); plan.setDestination("Cancún"); plan.setDescription("Plan con hospedaje y traslado."); plan.setPrice(new BigDecimal("4500.00")); plan.setDiscount(discount); plan.setActive(true); plans.save(plan);
			}
			if (trips.count() == 0) {
				String[][] samples = {{"Escapada Caribe", "Cancún", "Playas de arena blanca, aguas turquesas y tiempo para descubrir la zona hotelera.", "1850.00"}, {"Aventura Maya", "Chichén Itzá y cenotes", "Historia maya, sabores locales y un refrescante baño en un cenote.", "2400.00"}, {"Isla Mujeres", "Isla Mujeres", "Navega el Caribe y disfruta un día de playa en una isla inolvidable.", "1300.00"}};
				for (int i = 0; i < samples.length; i++) {
					Trip trip = new Trip(); trip.setName(samples[i][0]); trip.setDestination(samples[i][1]); trip.setDescription(samples[i][2]);
					trip.setPrice(new BigDecimal(samples[i][3])); trip.setStartDate(LocalDate.now().plusDays(30 + i * 15)); trip.setEndDate(trip.getStartDate().plusDays(3)); trip.setAvailable(12); trips.save(trip);
				}
			}
		};
	}
}
