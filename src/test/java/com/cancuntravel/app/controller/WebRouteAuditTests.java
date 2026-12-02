package com.cancuntravel.app.controller;

import com.cancuntravel.app.domain.ActionLog;
import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Budget;
import com.cancuntravel.app.domain.BudgetStatus;
import com.cancuntravel.app.domain.Discount;
import com.cancuntravel.app.domain.PlanContract;
import com.cancuntravel.app.domain.Reservation;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.domain.TravelEvent;
import com.cancuntravel.app.domain.TravelPlan;
import com.cancuntravel.app.domain.Trip;
import com.cancuntravel.app.repository.ActionLogRepository;
import com.cancuntravel.app.repository.BudgetRepository;
import com.cancuntravel.app.repository.DiscountRepository;
import com.cancuntravel.app.repository.PlanContractRepository;
import com.cancuntravel.app.repository.ReservationRepository;
import com.cancuntravel.app.repository.TravelEventRepository;
import com.cancuntravel.app.repository.TravelPlanRepository;
import com.cancuntravel.app.repository.TripRepository;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "spring.datasource.url=jdbc:h2:mem:webrouteaudit;DB_CLOSE_DELAY=-1")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WebRouteAuditTests {
	private static final String PASSWORD = "web-route-audit-password";
	private static final String MISSING_ID = "9223372036854775807";
	private static final Set<Role> ALL_ROLES = Set.of(Role.values());
	private static final Set<Role> ADMIN = Set.of(Role.ADMINISTRADOR);
	private static final Set<Role> MANAGERS = Set.of(Role.ADMINISTRADOR, Role.DUENO);
	private static final Set<Role> EMPLOYEE = Set.of(Role.EMPLEADO);
	private static final Set<Role> OWNER = Set.of(Role.DUENO);
	private static final Set<Role> GUIDE = Set.of(Role.GUIA);
	private static final Set<Role> CUSTOMER = Set.of(Role.USUARIO);
	private static final Pattern CSRF_INPUT = Pattern.compile(
			"<input\\b(?=[^>]*\\bname=\"_csrf\")(?=[^>]*\\bvalue=\"([^\"]+)\")[^>]*>");

	@Autowired UserRepository users;
	@Autowired TripRepository trips;
	@Autowired BudgetRepository budgets;
	@Autowired TravelEventRepository events;
	@Autowired ReservationRepository reservations;
	@Autowired DiscountRepository discounts;
	@Autowired TravelPlanRepository plans;
	@Autowired PlanContractRepository contracts;
	@Autowired ActionLogRepository logs;
	@Autowired PasswordEncoder encoder;
	@Value("${local.server.port}") int port;

	private final Map<Role, AppUser> accounts = new EnumMap<>(Role.class);
	private final Map<Role, HttpClient> sessions = new EnumMap<>(Role.class);
	private final List<HttpClient> clients = new ArrayList<>();
	private Trip trip;
	private Budget budget;
	private Discount discount;
	private List<Route> protectedPages;
	private List<Route> protectedPosts;

	@BeforeAll void createFixturesAndSessions() throws Exception {
		String encodedPassword = encoder.encode(PASSWORD);
		for (Role role : Role.values()) {
			accounts.put(role, users.save(new AppUser("audit_" + role.name().toLowerCase(Locale.ROOT), encodedPassword, role)));
		}
		trip = new Trip();
		trip.setName("Viaje Caribe de auditoria");
		trip.setDestination("Cancun");
		trip.setDescription("Datos para recorrer las paginas completas");
		trip.setStartDate(LocalDate.now().plusDays(30));
		trip.setEndDate(LocalDate.now().plusDays(33));
		trip.setPrice(new BigDecimal("1500.00"));
		trip.setAvailable(5);
		trip.setGuide(accounts.get(Role.GUIA));
		trip.setOrganizationNotes("Recoger en el hotel");
		trips.save(trip);

		budget = new Budget();
		budget.setConcept("Transporte de auditoria");
		budget.setAmount(new BigDecimal("350.00"));
		budget.setCreatedBy(accounts.get(Role.EMPLEADO).getUsername());
		budgets.save(budget);
		Budget presentedBudget = new Budget();
		presentedBudget.setConcept("Hospedaje presentado");
		presentedBudget.setAmount(new BigDecimal("700.00"));
		presentedBudget.setCreatedBy(accounts.get(Role.EMPLEADO).getUsername());
		presentedBudget.setPresentedBy(accounts.get(Role.ADMINISTRADOR).getUsername());
		presentedBudget.setStatus(BudgetStatus.PENDIENTE_DUENO);
		budgets.save(presentedBudget);

		TravelEvent event = new TravelEvent();
		event.setDescription("Salida del hotel");
		event.setEventAt(LocalDateTime.now().plusDays(30).withNano(0));
		event.setGuide(accounts.get(Role.GUIA).getUsername());
		event.setTrip(trip);
		events.save(event);
		reservations.save(new Reservation(trip, accounts.get(Role.USUARIO).getUsername()));

		discount = new Discount();
		discount.setCode("AUDIT10");
		discount.setDescription("Descuento de auditoria");
		discount.setPercentage(new BigDecimal("10.00"));
		discounts.save(discount);
		TravelPlan plan = new TravelPlan();
		plan.setName("Plan Caribe de auditoria");
		plan.setDestination("Cancun");
		plan.setDescription("Plan con descuento para comprobar listas");
		plan.setPrice(new BigDecimal("1000.00"));
		plan.setDiscount(discount);
		plans.save(plan);
		contracts.save(new PlanContract(plan, accounts.get(Role.USUARIO).getUsername(), new BigDecimal("900.00"), discount.getCode()));
		logs.save(new ActionLog(accounts.get(Role.ADMINISTRADOR).getUsername(), "AUDIT_FIXTURE", "Datos de prueba para las paginas"));

		protectedPages = List.of(
				new Route("/", ALL_ROLES),
				new Route("/admin/users", ADMIN),
				new Route("/admin/users/new", ADMIN),
				new Route("/admin/actions", ADMIN),
				new Route("/manage/trips/new", MANAGERS),
				new Route("/manage/trips/" + trip.getId() + "/edit", MANAGERS),
				new Route("/manage/plans", MANAGERS),
				new Route("/organization/" + trip.getId(), EMPLOYEE),
				new Route("/budgets", Set.of(Role.ADMINISTRADOR, Role.DUENO, Role.EMPLEADO)),
				new Route("/budgets/new", Set.of(Role.ADMINISTRADOR, Role.EMPLEADO)),
				new Route("/guide/trips", GUIDE),
				new Route("/events", GUIDE),
				new Route("/reservations", CUSTOMER),
				new Route("/my-plans", CUSTOMER));
		protectedPosts = List.of(
				new Route("/admin/users", ADMIN),
				new Route("/admin/users/" + accounts.get(Role.USUARIO).getId() + "/status", ADMIN),
				new Route("/manage/trips", MANAGERS),
				new Route("/manage/trips/" + trip.getId(), MANAGERS),
				new Route("/manage/plans", MANAGERS),
				new Route("/manage/discounts", MANAGERS),
				new Route("/manage/discounts/" + discount.getId() + "/toggle", MANAGERS),
				new Route("/organization/" + trip.getId(), EMPLOYEE),
				new Route("/budgets", Set.of(Role.ADMINISTRADOR, Role.EMPLEADO)),
				new Route("/budgets/" + budget.getId() + "/submit", ADMIN),
				new Route("/budgets/" + budget.getId() + "/decision", OWNER),
				new Route("/reservations/" + trip.getId(), CUSTOMER),
				new Route("/events", GUIDE),
				new Route("/guide/trips/" + trip.getId() + "/complete", GUIDE));

		for (Role role : Role.values()) sessions.put(role, login(role));
	}

	@AfterAll void closeClients() { clients.forEach(HttpClient::close); }

	@Test void publicPagesAndAssetsSupportGetAndHeadWithoutLogin() throws Exception {
		HttpClient visitor = newClient();
		for (String path : List.of("/login", "/welcome", "/trips", "/trips?q=Caribe", "/trips/" + trip.getId(), "/plans")) {
			assertHtml(get(visitor, path), 200, "visitante GET " + path);
			HttpResponse<String> head = request(visitor, "HEAD", path, Map.of());
			assertThat(head.statusCode()).as("visitante HEAD %s", path).isEqualTo(200);
			assertThat(head.body()).isEmpty();
		}
		for (String path : List.of("/css/app.css", "/images/caribe.svg")) {
			HttpResponse<String> response = get(visitor, path);
			assertThat(response.statusCode()).as("recurso GET %s", path).isEqualTo(200);
			assertThat(response.body()).isNotBlank();
			assertThat(request(visitor, "HEAD", path, Map.of()).statusCode()).isEqualTo(200);
		}
		assertDenied(get(visitor, "/access-denied"), "pagina publica de acceso denegado");
	}

	@Test void everyProtectedPageRendersForItsRolesAndRejectsTheOthers() throws Exception {
		for (Route route : protectedPages) {
			HttpResponse<String> anonymous = get(newClient(), route.path());
			assertThat(anonymous.statusCode()).as("visitante GET %s", route.path()).isEqualTo(302);
			assertThat(URI.create(anonymous.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/login");
			for (Role role : Role.values()) {
				HttpResponse<String> response = get(sessions.get(role), route.path());
				String context = role + " GET " + route.path();
				if (route.roles().contains(role)) assertHtml(response, 200, context);
				else assertDenied(response, context);
			}
		}
	}

	@Test void forbiddenPostsKeepTheir403PageWithValidOrMissingCsrf() throws Exception {
		Map<String, Long> before = databaseCounts();
		for (Role role : Role.values()) {
			HttpClient client = sessions.get(role);
			String token = csrfToken(client);
			for (Route route : protectedPosts) {
				if (route.roles().contains(role)) continue;
				assertDenied(post(client, route.path(), Map.of("_csrf", token)), role + " POST " + route.path());
				assertDenied(post(client, route.path(), Map.of()), role + " POST sin CSRF " + route.path());
			}
		}
		assertThat(databaseCounts()).isEqualTo(before);
	}

	@Test void allowedRolesAndVisitorsCannotPostWithoutCsrfOrLogOutByMistake() throws Exception {
		Map<String, Long> before = databaseCounts();
		HttpClient visitor = newClient();
		for (Route route : protectedPosts) {
			Role allowedRole = route.roles().iterator().next();
			assertDenied(post(sessions.get(allowedRole), route.path(), Map.of()), allowedRole + " POST sin CSRF " + route.path());
			assertDenied(post(visitor, route.path(), Map.of()), "visitante POST sin CSRF " + route.path());
		}
		for (Role role : Role.values()) {
			assertDenied(post(sessions.get(role), "/logout", Map.of()), role + " logout sin CSRF");
			assertHtml(get(sessions.get(role), "/"), 200, role + " mantiene su sesion");
		}
		assertThat(databaseCounts()).isEqualTo(before);
	}

	@Test void missingResourcesMalformedRequestsAndWrongMethodsRenderControlledErrors() throws Exception {
		HttpClient visitor = newClient();
		assertHtml(get(visitor, "/trips/" + MISSING_ID), 404, "viaje inexistente");
		assertHtml(get(visitor, "/css/audit-missing.css"), 404, "CSS inexistente");
		assertHtml(get(visitor, "/images/audit-missing.svg"), 404, "imagen inexistente");
		assertHtml(get(sessions.get(Role.ADMINISTRADOR), "/audit-missing-page"), 404, "ruta inexistente");
		assertHtml(get(visitor, "/trips/not-a-number"), 400, "identificador de viaje invalido");
		assertHtml(get(sessions.get(Role.ADMINISTRADOR), "/manage/trips/not-a-number/edit"), 400, "identificador de edicion invalido");
		assertHtml(get(sessions.get(Role.ADMINISTRADOR), "/admin/users/" + accounts.get(Role.USUARIO).getId() + "/status"), 405, "estado de usuario solo admite POST");
		assertHtml(request(sessions.get(Role.ADMINISTRADOR), "PUT", "/manage/plans", Map.of("_csrf", csrfToken(sessions.get(Role.ADMINISTRADOR)))), 405, "planes no admiten PUT");
		assertHtml(post(sessions.get(Role.ADMINISTRADOR), "/welcome", Map.of("_csrf", csrfToken(sessions.get(Role.ADMINISTRADOR)))), 405, "bienvenida no admite POST");

		assertPostError(Role.DUENO, "/budgets/" + budget.getId() + "/decision", Map.of(), 400);
		assertPostError(Role.DUENO, "/budgets/" + budget.getId() + "/decision", Map.of("status", "INVALID"), 400);
		assertPostError(Role.DUENO, "/budgets/" + budget.getId() + "/decision", Map.of("status", "PENDIENTE_ADMIN"), 400);
		assertPostError(Role.ADMINISTRADOR, "/admin/users/" + accounts.get(Role.USUARIO).getId() + "/status", Map.of(), 400);
		assertPostError(Role.ADMINISTRADOR, "/admin/users/" + accounts.get(Role.USUARIO).getId() + "/status", Map.of("enabled", "invalid"), 400);
		assertPostError(Role.EMPLEADO, "/organization/" + trip.getId(), Map.of("guideId", "invalid"), 400);
		assertPostError(Role.ADMINISTRADOR, "/admin/users/" + MISSING_ID + "/status", Map.of("enabled", "true"), 404);
		assertPostError(Role.ADMINISTRADOR, "/budgets/" + MISSING_ID + "/submit", Map.of(), 404);
		assertPostError(Role.GUIA, "/guide/trips/" + MISSING_ID + "/complete", Map.of(), 404);
		assertPostError(Role.USUARIO, "/reservations/" + MISSING_ID, Map.of(), 404);
		assertPostError(Role.EMPLEADO, "/organization/" + MISSING_ID, Map.of(), 404);
	}

	private void assertPostError(Role role, String path, Map<String, String> fields, int expectedStatus) throws Exception {
		Map<String, String> body = new java.util.HashMap<>(fields);
		body.put("_csrf", csrfToken(sessions.get(role)));
		assertHtml(post(sessions.get(role), path, body), expectedStatus, role + " POST " + path + " " + fields);
	}

	private HttpClient login(Role role) throws Exception {
		HttpClient client = newClient();
		HttpResponse<String> response = post(client, "/login", Map.of("username", accounts.get(role).getUsername(),
				"password", PASSWORD, "_csrf", csrfToken(client)));
		assertThat(response.statusCode()).as("login %s", role).isEqualTo(302);
		assertThat(URI.create(response.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/");
		return client;
	}

	private HttpClient newClient() {
		HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL))
				.followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(5)).build();
		clients.add(client);
		return client;
	}

	private HttpResponse<String> get(HttpClient client, String path) throws Exception {
		return request(client, "GET", path, Map.of());
	}

	private HttpResponse<String> post(HttpClient client, String path, Map<String, String> fields) throws Exception {
		return request(client, "POST", path, fields);
	}

	private HttpResponse<String> request(HttpClient client, String method, String path, Map<String, String> fields) throws Exception {
		String body = fields.entrySet().stream().map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8)
				+ "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.timeout(Duration.ofSeconds(15)).header("Accept", "text/html");
		if (method.equals("GET") || method.equals("HEAD")) request.method(method, HttpRequest.BodyPublishers.noBody());
		else request.header("Content-Type", "application/x-www-form-urlencoded").method(method, HttpRequest.BodyPublishers.ofString(body));
		return client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
	}

	private String csrfToken(HttpClient client) throws Exception {
		HttpResponse<String> response = get(client, "/login");
		assertHtml(response, 200, "formulario de login para CSRF");
		var matcher = CSRF_INPUT.matcher(response.body());
		assertThat(matcher.find()).as("El formulario contiene un token CSRF").isTrue();
		return matcher.group(1);
	}

	private void assertDenied(HttpResponse<String> response, String context) {
		assertHtml(response, 403, context);
		assertThat(response.body()).as(context).contains("ACCESO DENEGADO").doesNotContain("Method Not Allowed");
	}

	private void assertHtml(HttpResponse<String> response, int expectedStatus, String context) {
		assertThat(response.statusCode()).as(context).isEqualTo(expectedStatus);
		assertThat(response.headers().firstValue("Content-Type").orElse("")).as(context).contains("text/html");
		assertThat(response.body().toLowerCase(Locale.ROOT)).as(context).contains("<!doctype html", "</html>");
		assertThat(response.body()).as(context).doesNotContain("Whitelabel Error Page", "TemplateProcessingException", "org.springframework.", "at java.");
	}

	private Map<String, Long> databaseCounts() {
		return Map.of("users", users.count(), "trips", trips.count(), "budgets", budgets.count(), "events", events.count(),
				"reservations", reservations.count(), "discounts", discounts.count(), "plans", plans.count(), "contracts", contracts.count(), "logs", logs.count());
	}

	private record Route(String path, Set<Role> roles) {}
}
