package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Budget;
import com.cancuntravel.app.domain.BudgetStatus;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.TravelEvent;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.BudgetRepository;
import com.cancuntravel.app.repository.ReservationRepository;
import com.cancuntravel.app.repository.TravelEventRepository;
import com.cancuntravel.app.repository.TripRepository;
import com.cancuntravel.app.repository.UserRepository;
import com.cancuntravel.app.service.ActionLogService;
import com.cancuntravel.app.service.TravelService;
import java.time.LocalDate;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class TravelController {
	private final UserRepository users; private final TripRepository trips; private final ReservationRepository reservations; private final BudgetRepository budgets; private final TravelEventRepository events; private final TravelService service; private final ActionLogService logs;
	public TravelController(UserRepository users, TripRepository trips, ReservationRepository reservations, BudgetRepository budgets, TravelEventRepository events, TravelService service, ActionLogService logs){this.users=users;this.trips=trips;this.reservations=reservations;this.budgets=budgets;this.events=events;this.service=service;this.logs=logs;}
	@InitBinder("trip") void tripBinder(WebDataBinder b){b.setAllowedFields("name","destination","description","startDate","endDate","price","available","version");}
	@InitBinder("budget") void budgetBinder(WebDataBinder b){b.setAllowedFields("concept","amount");}
	@InitBinder("event") void eventBinder(WebDataBinder b){b.setAllowedFields("description","eventAt","tripCompleted");}
	private Trip trip(Long id){return trips.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));}
	@GetMapping("/welcome") String welcome(Model m){m.addAttribute("trips",trips.findAll());return "welcome";}
	@GetMapping("/trips") String list(@RequestParam(defaultValue="") String q, Model m){m.addAttribute("q",q);m.addAttribute("trips",q.isBlank()?trips.findAll():trips.search(q.trim())); return "trips";}
	@GetMapping("/trips/{id}") String detail(@PathVariable Long id, Model m, Authentication auth){m.addAttribute("trip",trip(id));m.addAttribute("today",LocalDate.now());m.addAttribute("role",auth == null ? "" : auth.getAuthorities().iterator().next().getAuthority());return "trip-detail";}
	@GetMapping("/manage/trips/new") String newTrip(Model m){m.addAttribute("trip",new Trip());return "trip-form";}
	@GetMapping("/manage/trips/{id}/edit") String edit(@PathVariable Long id,Model m){m.addAttribute("trip",trip(id));return "trip-form";}
	@PostMapping("/manage/trips") String create(@Valid @ModelAttribute("trip") Trip form, BindingResult errors, RedirectAttributes flash, Authentication auth){if(errors.hasErrors())return "trip-form"; form.setVersion(null); trips.save(form); logs.record(auth.getName(),"TRIP_CREATED","Viaje creado: "+form.getName()); flash.addFlashAttribute("message","Viaje creado correctamente.");return "redirect:/trips";}
	@PostMapping("/manage/trips/{id}") String update(@PathVariable Long id,@Valid @ModelAttribute("trip") Trip form, BindingResult errors, Model m, RedirectAttributes flash, Authentication auth){trip(id);if(errors.hasErrors()){m.addAttribute("editId",id);return "trip-form";} service.updateTrip(id,form, auth.getName());flash.addFlashAttribute("message","Viaje actualizado.");return "redirect:/trips/"+id;}
	@PostMapping("/reservations/{id}") String reserve(@PathVariable Long id,Authentication auth,RedirectAttributes flash){boolean ok=service.reserve(id,auth.getName());flash.addFlashAttribute("message",ok ? "Reserva de prueba registrada. No se ha realizado ningún pago." : "No hay cupos disponibles o la fecha ya pasó.");return "redirect:/trips/"+id;}
	@GetMapping("/reservations") String reservations(Authentication auth,Model m){m.addAttribute("reservations",reservations.findByUsernameOrderByCreatedAtDesc(auth.getName()));return "reservations";}
	@GetMapping("/budgets") String budgets(Model m,Authentication auth){m.addAttribute("budgets",budgets.findAll());m.addAttribute("role",auth.getAuthorities().iterator().next().getAuthority());return "budgets";}
	@GetMapping("/budgets/new") String newBudget(Model m){m.addAttribute("budget",new Budget());return "budget-form";}
	@PostMapping("/budgets") String createBudget(@Valid @ModelAttribute("budget") Budget budget,BindingResult errors,Authentication auth,RedirectAttributes flash){if(errors.hasErrors())return "budget-form";budget.setCreatedBy(auth.getName());budget.setStatus(BudgetStatus.PENDIENTE_ADMIN);budgets.save(budget);logs.record(auth.getName(),"BUDGET_CREATED","Presupuesto: "+budget.getConcept());flash.addFlashAttribute("message","Presupuesto enviado para revisión.");return "redirect:/budgets";}
	@Transactional @PostMapping("/budgets/{id}/decision") String decision(@PathVariable Long id,@RequestParam BudgetStatus status,Authentication auth,RedirectAttributes flash){if(status != BudgetStatus.APROBADO && status != BudgetStatus.RECHAZADO)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);Budget b=budgets.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));if(b.getStatus()!=BudgetStatus.PENDIENTE_DUENO)throw new ResponseStatusException(HttpStatus.CONFLICT,"El presupuesto ya fue revisado");b.setStatus(status);b.setDecidedBy(auth.getName());budgets.save(b);logs.record(auth.getName(),"BUDGET_DECISION","Presupuesto id="+id+" estado="+status);flash.addFlashAttribute("message","Presupuesto revisado.");return "redirect:/budgets";}
	@Transactional @PostMapping("/budgets/{id}/submit") String submit(@PathVariable Long id, Authentication auth, RedirectAttributes flash){Budget b=budgets.findForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));if(b.getStatus()!=BudgetStatus.PENDIENTE_ADMIN)throw new ResponseStatusException(HttpStatus.CONFLICT,"El presupuesto ya fue presentado");b.setStatus(BudgetStatus.PENDIENTE_DUENO);b.setPresentedBy(auth.getName());budgets.save(b);logs.record(auth.getName(),"BUDGET_SUBMITTED","Presupuesto id="+id);flash.addFlashAttribute("message","Presupuesto presentado al dueño.");return "redirect:/budgets";}
	@GetMapping("/organization/{id}") String organization(@PathVariable Long id,Model m){Trip t=trip(id);organizationForm(m,t,t.getGuide()==null?null:t.getGuide().getId(),t.getOrganizationNotes());return "organization";}
	@PostMapping("/organization/{id}") String organize(@PathVariable Long id,@RequestParam(required=false) Long guideId,@RequestParam(defaultValue="") String notes,Model m,RedirectAttributes flash, Authentication auth){Trip t=trip(id);AppUser guide=guideId==null?null:users.findById(guideId).filter(u->u.isEnabled() && u.getRole()==Role.GUIA).orElse(null);if(notes.length()>1000 || (guideId!=null && guide==null)){organizationForm(m,t,guideId,notes);m.addAttribute("error","Seleccione un guía activo y escriba hasta 1000 caracteres.");return "organization";}service.organize(id,guide,notes,auth.getName());flash.addFlashAttribute("message","Organización guardada.");return "redirect:/organization/"+id;}
	private void organizationForm(Model m,Trip trip,Long guideId,String notes){m.addAttribute("trip",trip);m.addAttribute("guides",users.findByRoleAndEnabledTrue(Role.GUIA));m.addAttribute("selectedGuideId",guideId);m.addAttribute("organizationNotes",notes);}
	@GetMapping("/events") String events(Model m, Authentication auth){m.addAttribute("events",events.findAll());m.addAttribute("event",new TravelEvent());m.addAttribute("guideTrips",trips.findByGuideUsernameOrderByStartDateAsc(auth.getName()));m.addAttribute("selectedTripId",null);return "events";}
	@Transactional
	@PostMapping("/events")
	String createEvent(@Valid @ModelAttribute("event") TravelEvent event,BindingResult errors,@RequestParam(required=false) Long tripId,Authentication auth,Model m,RedirectAttributes flash){
		Trip related=null;
		if(tripId!=null){
			related=trips.findById(tripId).orElse(null);
			if(related==null) errors.reject("trip.invalid","Seleccione un viaje asignado válido.");
			else if(related.getGuide()==null || !auth.getName().equals(related.getGuide().getUsername())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
			event.setTrip(related);
		}
		if(event.isTripCompleted() && tripId==null) errors.rejectValue("tripCompleted","trip.required","Seleccione un viaje para marcarlo como realizado.");
		if(errors.hasErrors()){
			m.addAttribute("events",events.findAll());m.addAttribute("guideTrips",trips.findByGuideUsernameOrderByStartDateAsc(auth.getName()));m.addAttribute("selectedTripId",tripId);return "events";
		}
		event.setGuide(auth.getName());
		if(related!=null && event.isTripCompleted()){related.setCompletedByGuide(true);trips.save(related);logs.record(auth.getName(),"TRIP_COMPLETED","Guía marcó viaje realizado id="+related.getId());}
		events.save(event);logs.record(auth.getName(),"EVENT_CREATED","Evento: "+event.getDescription());flash.addFlashAttribute("message","Evento registrado.");return "redirect:/events";
	}
}
