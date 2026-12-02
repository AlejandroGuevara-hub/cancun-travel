package com.cancuntravel.app.config;

import com.cancuntravel.app.domain.AppUser;
import com.cancuntravel.app.domain.Role;
import com.cancuntravel.app.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("prod")
@ConditionalOnProperty(name = "app.bootstrap.enabled", havingValue = "true")
public class ProductionData {
	private static final List<BootstrapAccount> ACCOUNTS = List.of(
		new BootstrapAccount("administrador", Role.ADMINISTRADOR, "APP_BOOTSTRAP_ADMIN_PASSWORD"),
		new BootstrapAccount("dueno", Role.DUENO, "APP_BOOTSTRAP_OWNER_PASSWORD"),
		new BootstrapAccount("empleado", Role.EMPLEADO, "APP_BOOTSTRAP_EMPLOYEE_PASSWORD"),
		new BootstrapAccount("guia", Role.GUIA, "APP_BOOTSTRAP_GUIDE_PASSWORD"),
		new BootstrapAccount("usuario", Role.USUARIO, "APP_BOOTSTRAP_USER_PASSWORD")
	);

	@Bean
	CommandLineRunner bootstrapProductionUsers(UserRepository users, PasswordEncoder encoder, Environment environment) {
		return args -> {
			List<AppUser> accountsToCreate = new ArrayList<>();
			for (BootstrapAccount account : ACCOUNTS) {
				if (users.existsByUsername(account.username())) continue;
				String password = environment.getProperty(account.passwordVariable());
				if (!validPassword(password)) {
					throw new IllegalStateException("Configure " + account.passwordVariable()
						+ " con una contraseña de 12 a 72 caracteres ASCII imprimibles.");
				}
				accountsToCreate.add(new AppUser(account.username(), encoder.encode(password), account.role()));
			}
			if (!accountsToCreate.isEmpty()) {
				// JpaRepository saves the whole batch in one transaction after every password passes validation.
				users.saveAll(accountsToCreate);
			}
		};
	}

	private static boolean validPassword(String password) {
		return password != null && !password.isBlank() && password.length() >= 12 && password.length() <= 72
			&& password.chars().allMatch(character -> character >= 0x20 && character <= 0x7e);
	}

	private record BootstrapAccount(String username, Role role, String passwordVariable) {}
}
