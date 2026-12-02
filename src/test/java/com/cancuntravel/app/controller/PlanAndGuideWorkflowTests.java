package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.*;
import com.cancuntravel.app.repository.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PlanAndGuideWorkflowTests {
	@Autowired MockMvc mvc;
	@Autowired TravelPlanRepository plans;
	@Autowired DiscountRepository discounts;
	@Autowired PlanContractRepository contracts;
	@Autowired ActionLogRepository logs;
	@Autowired TripRepository trips;
	@Autowired UserRepository users;
	@Autowired TravelEventRepository events;

	@Test void plansDiscountsContractsAndActions() throws Exception {
		mvc.perform(post("/manage/discounts").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
			.param("code","PROMO10").param("description","Promo").param("percentage","10.00").param("active","true"))
			.andExpect(status().is3xxRedirection());
		Discount d = discounts.findByCodeIgnoreCase("PROMO10").orElseThrow();
		mvc.perform(post("/manage/plans").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
			.param("name","Plan Test").param("destination","Cancún").param("description","Desc").param("price","1000.00").param("discountId", d.getId().toString()).param("active","true"))
			.andExpect(status().is3xxRedirection());
		TravelPlan plan = plans.findAll().stream().filter(p -> "Plan Test".equals(p.getName())).findFirst().orElseThrow();

		mvc.perform(get("/plans")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Plan Test")));
		mvc.perform(post("/plans/" + plan.getId() + "/contract").with(user("cliente").roles("USUARIO")).with(csrf()).param("discountCode","PROMO10"))
			.andExpect(status().is3xxRedirection());
		assertThat(contracts.findByUsernameOrderByCreatedAtDesc("cliente")).hasSize(1);
		assertThat(contracts.findByUsernameOrderByCreatedAtDesc("cliente").get(0).getFinalPrice()).isEqualByComparingTo("900.00");

		mvc.perform(get("/my-plans").with(user("cliente").roles("USUARIO"))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Plan Test")));
		mvc.perform(get("/admin/actions").with(user("admin").roles("ADMINISTRADOR"))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("PLAN_CONTRACTED")));
		mvc.perform(get("/admin/actions").with(user("cliente").roles("USUARIO"))).andExpect(status().isForbidden());
	}

	@Test void guideRegistersEventsAndCompletesTrip() throws Exception {
		AppUser guide = users.save(new AppUser("guia_test", "pw", Role.GUIA));
		Trip trip = new Trip(); trip.setName("Viaje Guia"); trip.setDestination("Cancún"); trip.setDescription("Desc");
		trip.setStartDate(LocalDate.now().plusDays(5)); trip.setEndDate(LocalDate.now().plusDays(7)); trip.setPrice(new BigDecimal("100")); trip.setAvailable(5); trip.setGuide(guide); trips.save(trip);

		mvc.perform(get("/guide/trips").with(user("guia_test").roles("GUIA"))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Viaje Guia")));
		mvc.perform(post("/events").with(user("guia_test").roles("GUIA")).with(csrf())
			.param("description","Salida").param("eventAt","2035-01-01T09:00").param("tripId", trip.getId().toString()).param("tripCompleted","true"))
			.andExpect(status().is3xxRedirection());
		Trip updated = trips.findById(trip.getId()).orElseThrow();
		assertThat(updated.isCompletedByGuide()).isTrue();
		assertThat(events.findAll()).anyMatch(e -> "Salida".equals(e.getDescription()) && e.isTripCompleted());
		assertThat(logs.findAllByOrderByCreatedAtDesc()).anyMatch(l -> "TRIP_COMPLETED".equals(l.getAction()));
	}
}
