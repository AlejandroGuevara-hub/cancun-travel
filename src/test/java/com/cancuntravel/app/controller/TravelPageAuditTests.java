package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.TripRepository;
import com.cancuntravel.app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:travelpageaudit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Transactional
class TravelPageAuditTests {
	@Autowired MockMvc mvc;
	@Autowired TripRepository trips;
	@Autowired UserRepository users;

	@Test void organizationValidationPreservesEnteredNotesAndSelectedGuide() throws Exception {
		AppUser originalGuide = guide();
		AppUser selectedGuide = guide();
		Trip trip = sample();
		trip.setGuide(originalGuide);
		trip.setOrganizationNotes("Notas anteriores");
		trips.saveAndFlush(trip);
		String enteredNotes = "Nueva nota ".repeat(101);

		mvc.perform(post("/organization/{id}", trip.getId()).with(user("empleado").roles("EMPLEADO")).with(csrf())
				.param("guideId", selectedGuide.getId().toString()).param("notes", enteredNotes))
				.andExpect(status().isOk()).andExpect(view().name("organization"))
				.andExpect(model().attribute("selectedGuideId", selectedGuide.getId()))
				.andExpect(model().attribute("organizationNotes", enteredNotes))
				.andExpect(model().attributeExists("error"))
				.andExpect(content().string(containsString(enteredNotes)));

		Trip unchanged = trips.findById(trip.getId()).orElseThrow();
		assertThat(unchanged.getGuide().getId()).isEqualTo(originalGuide.getId());
		assertThat(unchanged.getOrganizationNotes()).isEqualTo("Notas anteriores");
	}

	@Test void invalidGuidePreservesNotesWithoutChangingTrip() throws Exception {
		Trip trip = sample();
		String enteredNotes = "Esperar al grupo en recepción";
		mvc.perform(post("/organization/{id}", trip.getId()).with(user("empleado").roles("EMPLEADO")).with(csrf())
				.param("guideId", "9223372036854775807").param("notes", enteredNotes))
				.andExpect(status().isOk()).andExpect(model().attributeExists("error"))
				.andExpect(content().string(containsString(enteredNotes)));
		assertThat(trips.findById(trip.getId()).orElseThrow().getGuide()).isNull();
	}

	@Test void invalidTripEditKeepsItsUpdateActionAndVersionForCorrection() throws Exception {
		Trip trip = sample();
		String version = trip.getVersion().toString();
		long previousTrips = trips.count();
		mvc.perform(post("/manage/trips/{id}", trip.getId()).with(user("dueno").roles("DUENO")).with(csrf())
				.param("version", version).param("name", "").param("destination", "Cancún")
				.param("description", "Corrección").param("startDate", "2035-01-01").param("endDate", "2035-01-02")
				.param("price", "100.00").param("available", "2"))
				.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("trip", "name"))
				.andExpect(content().string(containsString("action=\"/manage/trips/" + trip.getId() + "\"")))
				.andExpect(content().string(containsString("name=\"version\"")));

		mvc.perform(post("/manage/trips/{id}", trip.getId()).with(user("dueno").roles("DUENO")).with(csrf())
				.param("version", version).param("name", "Viaje corregido").param("destination", "Cancún")
				.param("description", "Corrección").param("startDate", "2035-01-01").param("endDate", "2035-01-02")
				.param("price", "100.00").param("available", "2"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/trips/" + trip.getId()));
		assertThat(trips.count()).isEqualTo(previousTrips);
		assertThat(trips.findById(trip.getId()).orElseThrow().getName()).isEqualTo("Viaje corregido");
	}

	@Test void creatingTripIgnoresSubmittedVersionAndOrganizationFields() throws Exception {
		String name = "Nuevo " + UUID.randomUUID();
		AppUser guide = guide();
		mvc.perform(post("/manage/trips").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
				.param("version", "42").param("name", name).param("destination", "Cancún")
				.param("description", "Viaje nuevo").param("startDate", "2035-01-01").param("endDate", "2035-01-02")
				.param("price", "100.00").param("available", "2").param("guide.id", guide.getId().toString())
				.param("organizationNotes", "No autorizado").param("completedByGuide", "true"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/trips"));
		Trip created = trips.findAll().stream().filter(t -> name.equals(t.getName())).findFirst().orElseThrow();
		assertThat(created.getVersion()).isZero();
		assertThat(created.getGuide()).isNull();
		assertThat(created.getOrganizationNotes()).isNull();
		assertThat(created.isCompletedByGuide()).isFalse();
	}

	private AppUser guide() {
		return users.save(new AppUser("guide_" + UUID.randomUUID().toString().replace("-", ""), "unused", Role.GUIA));
	}

	private Trip sample() {
		Trip trip = new Trip();
		trip.setName("Viaje de prueba");
		trip.setDestination("Cancún");
		trip.setDescription("Descripción de prueba");
		trip.setStartDate(LocalDate.now().plusDays(30));
		trip.setEndDate(LocalDate.now().plusDays(33));
		trip.setPrice(new BigDecimal("100.00"));
		trip.setAvailable(5);
		return trips.saveAndFlush(trip);
	}
}
