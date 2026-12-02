package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.domain.TravelPlan;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.PlanContractRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;
import com.cancuntravel.app.service.ActionLogService;
import com.cancuntravel.app.service.TravelService;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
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
public class PlanController {
	private final TravelPlanRepository plans;
	private final DiscountRepository discounts;
	private final PlanContractRepository contracts;
	private final TravelService travelService;
	private final ActionLogService logs;

	public PlanController(TravelPlanRepository plans, DiscountRepository discounts, PlanContractRepository contracts, TravelService travelService, ActionLogService logs) {
		this.plans = plans; this.discounts = discounts; this.contracts = contracts; this.travelService = travelService; this.logs = logs;
	}

	@InitBinder("plan")
	void bindPlan(WebDataBinder binder) {
		binder.setAllowedFields("name", "destination", "description", "price", "active");
	}

	@InitBinder("discount")
	void bindDiscount(WebDataBinder binder) {
		binder.setAllowedFields("code", "description", "percentage", "active");
	}

	@GetMapping("/plans")
	String plans(Model m, Authentication auth) {
		m.addAttribute("plans", plans.findByActiveTrueOrderByNameAsc());
		m.addAttribute("contracts", null);
		m.addAttribute("authenticated", auth != null && auth.isAuthenticated());
		m.addAttribute("canContract", auth != null && auth.getAuthorities().stream()
			.anyMatch(authority -> "ROLE_USUARIO".equals(authority.getAuthority())));
		return "plans";
	}

	@PostMapping("/plans/{id}/contract")
	String contract(@PathVariable Long id, @RequestParam(defaultValue = "") String discountCode, Authentication auth, RedirectAttributes flash) {
		try {
			travelService.contractPlan(id, auth.getName(), discountCode);
			flash.addFlashAttribute("message", "Plan contratado correctamente.");
		} catch (ResponseStatusException ex) {
			flash.addFlashAttribute("message", ex.getReason() == null ? "No se pudo contratar el plan." : ex.getReason());
		}
		return "redirect:/plans";
	}

	@GetMapping("/my-plans")
	String myPlans(Authentication auth, Model m) {
		m.addAttribute("contracts", contracts.findByUsernameOrderByCreatedAtDesc(auth.getName()));
		return "my-plans";
	}

	@GetMapping("/manage/plans")
	String manage(Model m) {
		m.addAttribute("plans", plans.findAll());
		m.addAttribute("discounts", discounts.findAll());
		m.addAttribute("plan", new TravelPlan());
		m.addAttribute("discount", new Discount());
		return "plan-management";
	}

	@PostMapping("/manage/plans")
	String savePlan(@Valid @ModelAttribute("plan") TravelPlan plan, BindingResult errors, @RequestParam(required = false) Long discountId, Authentication auth, Model m, RedirectAttributes flash) {
		m.addAttribute("selectedDiscountId", discountId);
		if (discountId != null) {
			Discount discount = discounts.findById(discountId).orElse(null);
			if (discount == null) errors.reject("discountMissing", "El descuento seleccionado ya no existe. Selecciona otro descuento.");
			plan.setDiscount(discount);
		}
		if (errors.hasErrors()) return manageWithErrors(m, plan, new Discount());
		plans.save(plan);
		logs.record(auth.getName(), "PLAN_SAVED", "Plan: " + plan.getName());
		flash.addFlashAttribute("message", "Plan guardado.");
		return "redirect:/manage/plans";
	}

	@PostMapping("/manage/discounts")
	String saveDiscount(@Valid @ModelAttribute("discount") Discount discount, BindingResult errors, Authentication auth, Model m, RedirectAttributes flash) {
		if (discount.getCode() != null) discount.setCode(discount.getCode().trim().toUpperCase(Locale.ROOT));
		if (!errors.hasFieldErrors("code") && discounts.existsByCodeIgnoreCase(discount.getCode())) errors.rejectValue("code", "duplicate", "Ese código ya existe");
		if (errors.hasErrors()) return manageWithErrors(m, new TravelPlan(), discount);
		try {
			discounts.save(discount);
		} catch (DataIntegrityViolationException ex) {
			if (!discounts.existsByCodeIgnoreCase(discount.getCode())) throw ex;
			errors.rejectValue("code", "duplicate", "Ese código ya existe");
			return manageWithErrors(m, new TravelPlan(), discount);
		}
		logs.record(auth.getName(), "DISCOUNT_SAVED", "Descuento: " + discount.getCode());
		flash.addFlashAttribute("message", "Descuento guardado.");
		return "redirect:/manage/plans";
	}

	@PostMapping("/manage/discounts/{id}/toggle")
	String toggleDiscount(@PathVariable Long id, Authentication auth, RedirectAttributes flash) {
		Discount d = discounts.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		d.setActive(!d.isActive());
		discounts.save(d);
		logs.record(auth.getName(), "DISCOUNT_TOGGLED", "Descuento " + d.getCode() + " activo=" + d.isActive());
		flash.addFlashAttribute("message", "Estado de descuento actualizado.");
		return "redirect:/manage/plans";
	}

	private String manageWithErrors(Model m, TravelPlan plan, Discount discount) {
		m.addAttribute("plans", plans.findAll());
		m.addAttribute("discounts", discounts.findAll());
		m.addAttribute("plan", plan);
		m.addAttribute("discount", discount);
		return "plan-management";
	}
}
