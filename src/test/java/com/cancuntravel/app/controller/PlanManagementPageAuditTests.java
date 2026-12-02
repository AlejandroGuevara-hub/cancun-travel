package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:planmanagementaudit;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class PlanManagementPageAuditTests {
	@Autowired MockMvc mvc;
	@Autowired DiscountRepository discounts;
	@Autowired TravelPlanRepository plans;

	@Test void duplicateDiscountCodesAreValidatedAfterNormalization() throws Exception {
		Discount existing = discount();
		long previousCount = discounts.count();
		for (String code : new String[]{existing.getCode().toLowerCase(java.util.Locale.ROOT), " " + existing.getCode() + " "}) {
			mvc.perform(post("/manage/discounts").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
					.param("code", code).param("description", "Promoción repetida").param("percentage", "10.00"))
					.andExpect(status().isOk()).andExpect(view().name("plan-management"))
					.andExpect(model().attributeHasFieldErrors("discount", "code"))
					.andExpect(content().string(containsString("Ese código ya existe")));
		}
		assertThat(discounts.count()).isEqualTo(previousCount);
	}

	@Test void invalidPlanPreservesInputAndSelectedDiscount() throws Exception {
		Discount existing = discount();
		long previousCount = plans.count();
		String html = mvc.perform(post("/manage/plans").with(user("owner").roles("DUENO")).with(csrf())
				.param("name", "Plan sin perder datos").param("destination", "Cancún").param("description", "Descripción conservada")
				.param("price", "-1").param("discountId", existing.getId().toString()))
				.andExpect(status().isOk()).andExpect(view().name("plan-management"))
				.andExpect(model().attributeHasFieldErrors("plan", "price"))
				.andExpect(content().string(containsString("Plan sin perder datos")))
				.andReturn().getResponse().getContentAsString();
		assertThat(Pattern.compile("<option[^>]*value=\"" + existing.getId() + "\"[^>]*selected=\"selected\"")
				.matcher(html).find()).as("El descuento sigue seleccionado al corregir el precio").isTrue();
		assertThat(plans.count()).isEqualTo(previousCount);
	}

	@Test void missingDiscountCannotSilentlyCreateAPlanWithoutDiscount() throws Exception {
		long previousCount = plans.count();
		mvc.perform(post("/manage/plans").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
				.param("name", "Plan con descuento eliminado").param("destination", "Cancún").param("description", "Prueba")
				.param("price", "1000.00").param("discountId", "9223372036854775807"))
				.andExpect(status().isOk()).andExpect(model().attributeHasErrors("plan"))
				.andExpect(content().string(containsString("El descuento seleccionado ya no existe")));
		assertThat(plans.count()).isEqualTo(previousCount);
	}

	@Test void nestedDiscountFieldsCannotCreateTransientRelationsOrServerErrors() throws Exception {
		String name = "Plan " + UUID.randomUUID();
		mvc.perform(post("/manage/plans").with(user("admin").roles("ADMINISTRADOR")).with(csrf())
				.param("name", name).param("destination", "Cancún").param("description", "Prueba de formulario")
				.param("price", "1000.00").param("discount.code", "NO_PERSISTIDO").param("discount.percentage", "10.00"))
				.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/manage/plans"));
		assertThat(plans.findAll().stream().filter(plan -> name.equals(plan.getName())).findFirst().orElseThrow().getDiscount()).isNull();
	}

	private Discount discount() {
		Discount discount = new Discount();
		discount.setCode("AUDIT" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(java.util.Locale.ROOT));
		discount.setDescription("Descuento de auditoría");
		discount.setPercentage(new BigDecimal("10.00"));
		return discounts.save(discount);
	}
}
