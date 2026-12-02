package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.TravelPlan;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.PlanContractRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;
import com.cancuntravel.app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "spring.datasource.url=jdbc:h2:mem:plancontractsecurity;DB_CLOSE_DELAY=-1")
class PlanContractSecurityTests {
	private static final String PASSWORD = "plan-contract-test-password";
	private static final Pattern CSRF_INPUT = Pattern.compile(
			"<input\\b(?=[^>]*\\bname=\"_csrf\")(?=[^>]*\\bvalue=\"([^\"]+)\")[^>]*>");

	@Autowired UserRepository users;
	@Autowired TravelPlanRepository plans;
	@Autowired DiscountRepository discounts;
	@Autowired PlanContractRepository contracts;
	@Autowired PasswordEncoder encoder;
	@Value("${local.server.port}") int port;

	private TravelPlan plan;
	private String discountCode;

	@BeforeEach void createPlan() {
		discountCode = "SECURITY" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
		Discount discount = new Discount();
		discount.setCode(discountCode);
		discount.setDescription("Descuento de prueba");
		discount.setPercentage(new BigDecimal("10.00"));
		discounts.save(discount);

		plan = new TravelPlan();
		plan.setName("Plan de seguridad " + discountCode);
		plan.setDestination("Cancun");
		plan.setDescription("Plan para comprobar permisos de contratacion");
		plan.setPrice(new BigDecimal("1000.00"));
		plans.save(plan);
	}

	@Test void visitorCatalogOffersLoginInsteadOfContractForm() throws Exception {
		HttpResponse<String> response = get(newClient(), "/plans");
		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains(plan.getName(), "href=\"/login\"")
				.doesNotContain(contractAction());
	}

	@Test void otherRolesSeeExplanationAndForbiddenPageInsteadOfMethodError() throws Exception {
		for (Role role : Role.values()) {
			if (role == Role.USUARIO) continue;
			Session session = login(role);
			HttpResponse<String> catalog = get(session.client(), "/plans");
			assertThat(catalog.statusCode()).isEqualTo(200);
			assertThat(catalog.body()).contains("Solo las cuentas de cliente pueden contratar planes.")
					.doesNotContain(contractAction());
			long previousContracts = contracts.count();

			HttpResponse<String> response = post(session.client(), contractPath(),
					Map.of("_csrf", csrfToken(session.client()), "discountCode", discountCode));
			assertForbiddenPage(response);
			assertThat(contracts.count()).isEqualTo(previousContracts);
			assertThat(contracts.findByUsernameOrderByCreatedAtDesc(session.username())).isEmpty();
		}
	}

	@Test void customerCanContractWithCsrfAndDiscount() throws Exception {
		Session session = login(Role.USUARIO);
		HttpResponse<String> catalog = get(session.client(), "/plans");
		assertThat(catalog.statusCode()).isEqualTo(200);
		assertThat(catalog.body()).contains(contractAction());

		HttpResponse<String> response = post(session.client(), contractPath(),
				Map.of("_csrf", csrfToken(catalog.body()), "discountCode", discountCode));
		assertThat(response.statusCode()).isEqualTo(302);
		assertThat(URI.create(response.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/plans");
		assertThat(contracts.findByUsernameOrderByCreatedAtDesc(session.username())).singleElement()
				.satisfies(contract -> {
					assertThat(contract.getPlan().getId()).isEqualTo(plan.getId());
					assertThat(contract.getFinalPrice()).isEqualByComparingTo("900.00");
					assertThat(contract.getDiscountCode()).isEqualTo(discountCode);
				});
	}

	@Test void missingCsrfShowsForbiddenPageForCustomerAndVisitorWithoutCreatingContract() throws Exception {
		Session session = login(Role.USUARIO);
		long previousContracts = contracts.count();
		assertForbiddenPage(post(session.client(), contractPath(), Map.of("discountCode", discountCode)));
		assertForbiddenPage(post(newClient(), contractPath(), Map.of("discountCode", discountCode)));
		assertThat(contracts.count()).isEqualTo(previousContracts);
		assertThat(contracts.findByUsernameOrderByCreatedAtDesc(session.username())).isEmpty();
	}

	private Session login(Role role) throws Exception {
		String username = "contract_" + UUID.randomUUID().toString().replace("-", "");
		users.save(new AppUser(username, encoder.encode(PASSWORD), role));
		HttpClient client = newClient();
		HttpResponse<String> response = post(client, "/login", Map.of(
				"username", username, "password", PASSWORD, "_csrf", csrfToken(client)));
		assertThat(response.statusCode()).isEqualTo(302);
		assertThat(URI.create(response.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/");
		return new Session(client, username);
	}

	private HttpClient newClient() {
		return HttpClient.newBuilder()
				.cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
				.followRedirects(HttpClient.Redirect.NEVER)
				.connectTimeout(Duration.ofSeconds(5))
				.build();
	}

	private HttpResponse<String> get(HttpClient client, String path) throws Exception {
		return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15)).GET().build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private HttpResponse<String> post(HttpClient client, String path, Map<String, String> fields) throws Exception {
		String body = fields.entrySet().stream().map(entry ->
				URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8) + "="
						+ URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
				.collect(Collectors.joining("&"));
		return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15))
				.header("Content-Type", "application/x-www-form-urlencoded")
				.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
				HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private String csrfToken(HttpClient client) throws Exception {
		HttpResponse<String> response = get(client, "/login");
		assertThat(response.statusCode()).isEqualTo(200);
		return csrfToken(response.body());
	}

	private String csrfToken(String html) {
		var matcher = CSRF_INPUT.matcher(html);
		assertThat(matcher.find()).as("El formulario contiene un token CSRF").isTrue();
		return matcher.group(1);
	}

	private void assertForbiddenPage(HttpResponse<String> response) {
		assertThat(response.statusCode()).isEqualTo(403);
		assertThat(response.body()).contains("ACCESO DENEGADO")
				.doesNotContain("Whitelabel Error Page", "Method Not Allowed");
	}

	private URI uri(String path) { return URI.create("http://localhost:" + port + path); }
	private String contractPath() { return "/plans/" + plan.getId() + "/contract"; }
	private String contractAction() { return "action=\"" + contractPath() + "\""; }
	private record Session(HttpClient client, String username) {}
}
