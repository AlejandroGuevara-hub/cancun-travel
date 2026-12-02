package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.repository.UserRepository;
import com.cancuntravel.app.service.ActionLogService;
import com.cancuntravel.app.web.form.UserForm;

import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
public class UserController {
	private final UserRepository users;
	private final PasswordEncoder encoder;
	private final ActionLogService logs;
	public UserController(UserRepository users, PasswordEncoder encoder, ActionLogService logs) { this.users = users; this.encoder = encoder; this.logs = logs; }
	@GetMapping
	String list(Model model, Authentication auth) {
		model.addAttribute("users", users.findAll());
		model.addAttribute("currentUsername", auth.getName());
		return "users";
	}
	@GetMapping("/new")
	String createForm(Model model) {
		model.addAttribute("userForm", new UserForm());
		model.addAttribute("roles", Role.values());
		return "user-form";
	}
	@PostMapping
	String create(@Valid @ModelAttribute UserForm userForm, BindingResult result, Model model, RedirectAttributes flash, Authentication auth) {
		if (!result.hasFieldErrors("username") && users.existsByUsername(userForm.getUsername()))
			result.rejectValue("username", "duplicate", "Este usuario ya existe");
		if (!result.hasErrors()) {
			try {
				users.saveAndFlush(new AppUser(userForm.getUsername(), encoder.encode(userForm.getPassword()), userForm.getRole()));
				logs.record(auth.getName(), "USER_CREATED", "Usuario creado: " + userForm.getUsername());
				flash.addFlashAttribute("message", "Usuario creado correctamente");
				return "redirect:/admin/users";
			} catch (DataIntegrityViolationException ex) {
				result.rejectValue("username", "duplicate", "Este usuario ya existe");
			}
		}
		userForm.setPassword(null);
		model.addAttribute("roles", Role.values());
		return "user-form";
	}
	@PostMapping("/{id}/status")
	@Transactional
	String status(@PathVariable Long id, @RequestParam boolean enabled, Authentication auth, RedirectAttributes flash) {
		AppUser user = users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!enabled && user.getUsername().equals(auth.getName())) {
			flash.addFlashAttribute("message", "No puede desactivar su propia cuenta");
		} else if (user.isEnabled() == enabled) {
			flash.addFlashAttribute("message", "La cuenta ya tiene el estado solicitado");
		} else {
			user.setEnabled(enabled);
			users.save(user);
			logs.record(auth.getName(), "USER_STATUS", "Usuario " + user.getUsername() + " enabled=" + enabled);
			flash.addFlashAttribute("message", "Estado actualizado correctamente");
		}
		return "redirect:/admin/users";
	}
}
