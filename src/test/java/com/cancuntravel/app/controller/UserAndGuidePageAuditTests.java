package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.ActionLogRepository;
import com.cancuntravel.app.repository.TravelEventRepository;
import com.cancuntravel.app.repository.TripRepository;
import com.cancuntravel.app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:userguideaudit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserAndGuidePageAuditTests {
	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired TripRepository trips;
	@Autowired TravelEventRepository events;
	@Autowired ActionLogRepository logs;
	@Autowired PasswordEncoder encoder;
	private AppUser admin;
	private AppUser guide;
	private AppUser otherGuide;

	@BeforeEach
	void setup() {
		events.deleteAll();
		trips.deleteAll();
		logs.deleteAll();
		users.deleteAll();
		admin = users.save(new AppUser("audit_admin", "encoded", Role.ADMINISTRADOR));
		guide = users.save(new AppUser("audit_guide", "encoded", Role.GUIA));
		otherGuide = users.save(new AppUser("audit_other", "encoded", Role.GUIA));
	}

	@Test
	void authorizedPagesRenderTheirForms() throws Exception {
		Trip assigned = trip("Viaje asignado de auditoría", guide);
		mvc.perform(get("/admin/users").with(user(admin.getUsername()).roles("ADMINISTRADOR")))
			.andExpect(status().isOk()).andExpect(view().name("users"))
			.andExpect(content().string(containsString("TU CUENTA")))
			.andExpect(result -> assertThat(result.getResponse().getContentAsString())
				.doesNotContain("action=\"/admin/users/" + admin.getId() + "/status\""));
		mvc.perform(get("/admin/users/new").with(user(admin.getUsername()).roles("ADMINISTRADOR")))
			.andExpect(status().isOk()).andExpect(view().name("user-form"))
			.andExpect(content().string(containsString("action=\"/admin/users\"")));
		mvc.perform(get("/guide/trips").with(user(guide.getUsername()).roles("GUIA")))
			.andExpect(status().isOk()).andExpect(view().name("guide-trips"))
			.andExpect(content().string(containsString("action=\"/guide/trips/" + assigned.getId() + "/complete\"")));
		mvc.perform(get("/events").with(user(guide.getUsername()).roles("GUIA")))
			.andExpect(status().isOk()).andExpect(view().name("events"))
			.andExpect(content().string(containsString("action=\"/events\"")));
		mvc.perform(get("/admin/actions").with(user(admin.getUsername()).roles("ADMINISTRADOR")))
			.andExpect(status().isOk()).andExpect(view().name("action-logs"));
	}

	@Test
	void administrationAndGuideMutationsEnforceRolesAndCsrf() throws Exception {
		Trip assigned = trip("Viaje protegido", guide);
		for (String role : new String[]{"DUENO", "EMPLEADO", "GUIA", "USUARIO"}) {
			mvc.perform(get("/admin/users/new").with(user("other").roles(role))).andExpect(status().isForbidden());
			mvc.perform(post("/admin/users/{id}/status", guide.getId()).with(user("other").roles(role))
				.with(csrf()).param("enabled", "false")).andExpect(status().isForbidden());
		}
		mvc.perform(post("/admin/users/{id}/status", guide.getId()).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.param("enabled", "false")).andExpect(status().isForbidden());
		mvc.perform(post("/guide/trips/{id}/complete", assigned.getId()).with(user(guide.getUsername()).roles("GUIA")))
			.andExpect(status().isForbidden());
		mvc.perform(post("/guide/trips/{id}/complete", assigned.getId()).with(user("visitor").roles("USUARIO")).with(csrf()))
			.andExpect(status().isForbidden());
		assertThat(users.findById(guide.getId()).orElseThrow().isEnabled()).isTrue();
		assertThat(trips.findById(assigned.getId()).orElseThrow().isCompletedByGuide()).isFalse();
	}

	@Test
	void invalidUserFieldsRenderErrorsWithoutSavingOrEncodingAnInvalidPassword() throws Exception {
		mvc.perform(post("/admin/users").with(user(admin.getUsername()).roles("ADMINISTRADOR")).with(csrf())
			.param("username", "bad user").param("password", "contraseña123").param("role", "UNKNOWN"))
			.andExpect(status().isOk()).andExpect(view().name("user-form"))
			.andExpect(model().attributeHasFieldErrors("userForm", "username", "password", "role"));
		mvc.perform(post("/admin/users").with(user(admin.getUsername()).roles("ADMINISTRADOR")).with(csrf())
			.param("username", "audit_invalid").param("password", "a".repeat(73)).param("role", "GUIA"))
			.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("userForm", "password"));
		assertThat(users.count()).isEqualTo(3);
	}

	@Test
	void createUserHashesPasswordAndRejectsDuplicate() throws Exception {
		mvc.perform(post("/admin/users").with(user(admin.getUsername()).roles("ADMINISTRADOR")).with(csrf())
			.param("username", "audit_created").param("password", "LongPass123!").param("role", "GUIA"))
			.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/users"));
		AppUser created = users.findByUsername("audit_created").orElseThrow();
		assertThat(encoder.matches("LongPass123!", created.getPassword())).isTrue();
		mvc.perform(post("/admin/users").with(user(admin.getUsername()).roles("ADMINISTRADOR")).with(csrf())
			.param("username", "audit_created").param("password", "LongPass123!").param("role", "GUIA"))
			.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("userForm", "username"))
			.andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("LongPass123!"));
		assertThat(users.count()).isEqualTo(4);
	}

	@Test
	void statusChangesRejectInvalidIdsAndDoNotRepeatAuditEntries() throws Exception {
		mvc.perform(post("/admin/users/{id}/status", Long.MAX_VALUE).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.with(csrf()).param("enabled", "false")).andExpect(status().isNotFound());
		mvc.perform(post("/admin/users/not-a-number/status").with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.with(csrf()).param("enabled", "false")).andExpect(status().isBadRequest());
		mvc.perform(post("/admin/users/{id}/status", guide.getId()).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.with(csrf()).param("enabled", "invalid")).andExpect(status().isBadRequest());
		mvc.perform(post("/admin/users/{id}/status", admin.getId()).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.with(csrf()).param("enabled", "false")).andExpect(redirectedUrl("/admin/users"));
		assertThat(users.findById(admin.getId()).orElseThrow().isEnabled()).isTrue();
		for (int attempt = 0; attempt < 2; attempt++) {
			mvc.perform(post("/admin/users/{id}/status", guide.getId()).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
				.with(csrf()).param("enabled", "false")).andExpect(redirectedUrl("/admin/users"));
		}
		assertThat(users.findById(guide.getId()).orElseThrow().isEnabled()).isFalse();
		assertThat(logs.findAll()).filteredOn(log -> log.getAction().equals("USER_STATUS")).hasSize(1);
		mvc.perform(post("/admin/users/{id}/status", guide.getId()).with(user(admin.getUsername()).roles("ADMINISTRADOR"))
			.with(csrf()).param("enabled", "true")).andExpect(redirectedUrl("/admin/users"));
		assertThat(users.findById(guide.getId()).orElseThrow().isEnabled()).isTrue();
	}

	@Test
	void onlyAssignedGuideCanCompleteTripAndRepeatingPostDoesNotChangeItAgain() throws Exception {
		Trip assigned = trip("Viaje propio", guide);
		Trip unassigned = trip("Viaje sin guía", null);
		mvc.perform(post("/guide/trips/{id}/complete", Long.MAX_VALUE).with(user(guide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(status().isNotFound());
		mvc.perform(post("/guide/trips/not-a-number/complete").with(user(guide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/guide/trips/{id}/complete", assigned.getId()).with(user(otherGuide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(status().isForbidden());
		mvc.perform(post("/guide/trips/{id}/complete", unassigned.getId()).with(user(guide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(status().isForbidden());
		mvc.perform(post("/guide/trips/{id}/complete", assigned.getId()).with(user(guide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(redirectedUrl("/guide/trips"));
		Trip completed = trips.findById(assigned.getId()).orElseThrow();
		assertThat(completed.isCompletedByGuide()).isTrue();
		mvc.perform(post("/guide/trips/{id}/complete", assigned.getId()).with(user(guide.getUsername()).roles("GUIA")).with(csrf()))
			.andExpect(redirectedUrl("/guide/trips"));
		assertThat(trips.findById(assigned.getId()).orElseThrow().getVersion()).isEqualTo(completed.getVersion());
		assertThat(logs.findAll()).filteredOn(log -> log.getAction().equals("TRIP_COMPLETED")).hasSize(1);
	}

	@Test
	void eventSubmissionRejectsUnknownForeignAndMissingTripsWithoutWrites() throws Exception {
		Trip foreign = trip("Viaje de otro guía", otherGuide);
		mvc.perform(post("/events").with(user(guide.getUsername()).roles("GUIA")).with(csrf())
			.param("description", "Evento inválido").param("eventAt", "2035-01-01T09:00").param("tripId", Long.toString(Long.MAX_VALUE)))
			.andExpect(status().isOk()).andExpect(model().attributeHasErrors("event"));
		mvc.perform(post("/events").with(user(guide.getUsername()).roles("GUIA")).with(csrf())
			.param("description", "Evento ajeno").param("eventAt", "2035-01-01T09:00").param("tripId", foreign.getId().toString()))
			.andExpect(status().isForbidden());
		mvc.perform(post("/events").with(user(guide.getUsername()).roles("GUIA")).with(csrf())
			.param("description", "Sin viaje").param("eventAt", "2035-01-01T09:00").param("tripCompleted", "true"))
			.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("event", "tripCompleted"));
		assertThat(events.count()).isZero();
		assertThat(logs.count()).isZero();
		assertThat(trips.findById(foreign.getId()).orElseThrow().isCompletedByGuide()).isFalse();
	}

	@Test
	void invalidEventPreservesSelectedTripAndValidEventCompletesOnlyThatTrip() throws Exception {
		Trip assigned = trip("Viaje para evento", guide);
		mvc.perform(post("/events").with(user(guide.getUsername()).roles("GUIA")).with(csrf())
			.param("description", "").param("eventAt", "2035-01-01T09:00").param("tripId", assigned.getId().toString()))
			.andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("event", "description"))
			.andExpect(model().attribute("selectedTripId", assigned.getId()))
			.andExpect(result -> assertThat(result.getResponse().getContentAsString())
				.containsPattern("<option(?=[^>]*value=\"" + assigned.getId() + "\")(?=[^>]*selected=\"selected\")[^>]*>"));
		assertThat(events.count()).isZero();
		mvc.perform(post("/events").with(user(guide.getUsername()).roles("GUIA")).with(csrf())
			.param("description", "Llegada del grupo").param("eventAt", "2035-01-01T09:00")
			.param("tripId", assigned.getId().toString()).param("tripCompleted", "true"))
			.andExpect(redirectedUrl("/events"));
		assertThat(events.findAll()).singleElement().satisfies(event -> {
			assertThat(event.getTrip().getId()).isEqualTo(assigned.getId());
			assertThat(event.getGuide()).isEqualTo(guide.getUsername());
			assertThat(event.isTripCompleted()).isTrue();
		});
		assertThat(trips.findById(assigned.getId()).orElseThrow().isCompletedByGuide()).isTrue();
	}

	private Trip trip(String name, AppUser assignedGuide) {
		Trip trip = new Trip();
		trip.setName(name);
		trip.setDestination("Cancún");
		trip.setDescription("Viaje de auditoría de formularios y permisos");
		trip.setPrice(new BigDecimal("100.00"));
		trip.setStartDate(LocalDate.now().plusDays(10));
		trip.setEndDate(LocalDate.now().plusDays(12));
		trip.setAvailable(3);
		trip.setGuide(assignedGuide);
		return trips.save(trip);
	}
}
