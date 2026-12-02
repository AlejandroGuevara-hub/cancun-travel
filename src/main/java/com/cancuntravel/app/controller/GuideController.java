package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.ActionLogRepository;
import com.cancuntravel.app.repository.TravelEventRepository;
import com.cancuntravel.app.repository.TripRepository;
import com.cancuntravel.app.service.ActionLogService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class GuideController {
	private final TripRepository trips;
	private final TravelEventRepository events;
	private final ActionLogRepository logs;
	private final ActionLogService actionLogs;

	public GuideController(TripRepository trips, TravelEventRepository events, ActionLogRepository logs, ActionLogService actionLogs) {
		this.trips = trips; this.events = events; this.logs = logs; this.actionLogs = actionLogs;
	}

	@GetMapping("/guide/trips")
	String guideTrips(Authentication auth, Model m) {
		m.addAttribute("trips", trips.findByGuideUsernameOrderByStartDateAsc(auth.getName()));
		return "guide-trips";
	}

	@PostMapping("/guide/trips/{id}/complete")
	@Transactional
	String completeTrip(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
		Trip trip = trips.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (trip.getGuide() == null || !auth.getName().equals(trip.getGuide().getUsername())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		if (trip.isCompletedByGuide()) {
			flash.addFlashAttribute("message", "El viaje ya estaba marcado como realizado.");
			return "redirect:/guide/trips";
		}
		trip.setCompletedByGuide(true);
		trips.save(trip);
		actionLogs.record(auth.getName(), "TRIP_COMPLETED", "Guía marcó viaje realizado id=" + id);
		flash.addFlashAttribute("message", "Viaje marcado como realizado.");
		return "redirect:/guide/trips";
	}

	@GetMapping("/admin/actions")
	String actions(Model m) {
		m.addAttribute("logs", logs.findAllByOrderByCreatedAtDesc());
		return "action-logs";
	}
}
