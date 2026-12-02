package com.cancuntravel.app.config;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class ProductionDataTests {
	private final ProductionData configuration = new ProductionData();
	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
	private final Map<String, AppUser> stored = new LinkedHashMap<>();
	private UserRepository users;

	@BeforeEach
	void setup() {
		users = mock(UserRepository.class);
		when(users.existsByUsername(anyString())).thenAnswer(invocation -> stored.containsKey(invocation.getArgument(0)));
		when(users.saveAll(any())).thenAnswer(invocation -> {
			List<AppUser> batch = new ArrayList<>();
			invocation.<Iterable<AppUser>>getArgument(0).forEach(account -> {
				stored.put(account.getUsername(), account);
				batch.add(account);
			});
			return batch;
		});
	}

	@Test
	void createsFiveAccountsWithTheirRolesAndBcryptPasswordsInOneBatch() throws Exception {
		configuration.bootstrapProductionUsers(users, encoder, environment("UserPassword!2026")).run();
		assertThat(stored).containsOnlyKeys("administrador", "dueno", "empleado", "guia", "usuario");
		assertAccount("administrador", Role.ADMINISTRADOR, "AdminPassword!2026");
		assertAccount("dueno", Role.DUENO, "OwnerPassword!2026");
		assertAccount("empleado", Role.EMPLEADO, "EmployeePassword!2026");
		assertAccount("guia", Role.GUIA, "GuidePassword!2026");
		assertAccount("usuario", Role.USUARIO, "UserPassword!2026");
		verify(users, times(1)).saveAll(any());
	}

	@Test
	void rerunPreservesExistingPasswordRoleAndDisabledStateWithoutRequiringItsPassword() throws Exception {
		String originalHash = encoder.encode("OriginalPassword!2026");
		AppUser existing = new AppUser("administrador", originalHash, Role.USUARIO);
		existing.setEnabled(false);
		stored.put(existing.getUsername(), existing);
		MockEnvironment environment = environment("UserPassword!2026");
		environment.setProperty("APP_BOOTSTRAP_ADMIN_PASSWORD", "invalid");
		configuration.bootstrapProductionUsers(users, encoder, environment).run();
		Map<String, String> originalPasswords = new LinkedHashMap<>();
		stored.forEach((username, account) -> originalPasswords.put(username, account.getPassword()));

		configuration.bootstrapProductionUsers(users, encoder, new MockEnvironment()).run();

		assertThat(stored).hasSize(5);
		assertThat(stored.get("administrador")).isSameAs(existing);
		assertThat(existing.getPassword()).isEqualTo(originalHash);
		assertThat(existing.getRole()).isEqualTo(Role.USUARIO);
		assertThat(existing.isEnabled()).isFalse();
		stored.forEach((username, account) -> assertThat(account.getPassword()).isEqualTo(originalPasswords.get(username)));
		verify(users, times(1)).saveAll(any());
	}

	@ParameterizedTest
	@MethodSource("invalidPasswords")
	void missingOrInvalidLastPasswordFailsBeforeAnyWrite(String invalidPassword) {
		assertThatThrownBy(() -> configuration.bootstrapProductionUsers(users, encoder, environment(invalidPassword)).run())
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("Configure APP_BOOTSTRAP_USER_PASSWORD con una contraseña de 12 a 72 caracteres ASCII imprimibles.");
		assertThat(stored).isEmpty();
		verify(users, never()).saveAll(any());
	}

	@Test
	void acceptsTheBcryptAsciiLengthBoundaries() throws Exception {
		MockEnvironment environment = environment("u".repeat(72));
		environment.setProperty("APP_BOOTSTRAP_ADMIN_PASSWORD", "a".repeat(12));
		configuration.bootstrapProductionUsers(users, encoder, environment).run();
		assertAccount("administrador", Role.ADMINISTRADOR, "a".repeat(12));
		assertAccount("usuario", Role.USUARIO, "u".repeat(72));
	}

	private static Stream<String> invalidPasswords() {
		return Stream.of(null, "", "too-short", " ".repeat(12), "p".repeat(73),
			"ContraseñaLarga2026", "Password\t2026!", "Password\n2026!", "Password\u007f2026!");
	}

	private static MockEnvironment environment(String userPassword) {
		MockEnvironment environment = new MockEnvironment()
			.withProperty("APP_BOOTSTRAP_ADMIN_PASSWORD", "AdminPassword!2026")
			.withProperty("APP_BOOTSTRAP_OWNER_PASSWORD", "OwnerPassword!2026")
			.withProperty("APP_BOOTSTRAP_EMPLOYEE_PASSWORD", "EmployeePassword!2026")
			.withProperty("APP_BOOTSTRAP_GUIDE_PASSWORD", "GuidePassword!2026");
		if (userPassword != null) environment.setProperty("APP_BOOTSTRAP_USER_PASSWORD", userPassword);
		return environment;
	}

	private void assertAccount(String username, Role role, String plaintext) {
		AppUser account = stored.get(username);
		assertThat(account.getRole()).isEqualTo(role);
		assertThat(account.isEnabled()).isTrue();
		assertThat(account.getPassword()).isNotEqualTo(plaintext).startsWith("$2");
		assertThat(encoder.matches(plaintext, account.getPassword())).isTrue();
	}
}
