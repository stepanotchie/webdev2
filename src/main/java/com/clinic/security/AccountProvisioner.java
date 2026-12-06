package com.clinic.security;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.clinic.model.StaffAccount;
import com.clinic.repository.StaffAccountRepository;

/**
 * Local, opt-in way to create (or reset) my two FICTIONAL test accounts. It does NOT run on a normal start.
 *
 *   PROVISION_MANAGER_PASSWORD and PROVISION_READER_PASSWORD are read from my local .env (never committed),
 *   hashed with the same BCrypt encoder the login uses, and stored in staff_account. Raw passwords are
 *   never printed or logged. After the work is done the application exits by itself.
 *
 *   ./mvnw spring-boot:run -Dspring-boot.run.profiles=provision
 *
 * The profile also sets server.port=0 (application-provision.properties), so it cannot clash with a running app.
 */
@Profile("provision")
@Component
public class AccountProvisioner implements CommandLineRunner {

    static final int MIN_PASSWORD_LENGTH = 12;

    private final StaffAccountRepository accounts;
    private final PasswordEncoder encoder;
    private final Environment env;
    private final ConfigurableApplicationContext context;

    public AccountProvisioner(StaffAccountRepository accounts, PasswordEncoder encoder, Environment env,
            ConfigurableApplicationContext context) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.env = env;
        this.context = context;
    }

    @Override
    public void run(String... args) {
        int code = 0;
        try {
            provision("clinic.manager", env.getProperty("PROVISION_MANAGER_PASSWORD"), StaffAccount.ROLE_MANAGER);
            provision("clinic.reader", env.getProperty("PROVISION_READER_PASSWORD"), StaffAccount.ROLE_READER);
            System.out.println("Provisioning finished. The application will now exit.");
        } catch (RuntimeException e) {
            System.out.println("PROVISIONING FAILED: " + e.getMessage());
            code = 1;
        }
        final int exitCode = code;
        System.exit(SpringApplication.exit(context, () -> exitCode));
    }

    private void provision(String username, String password, String role) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Set a password of at least " + MIN_PASSWORD_LENGTH
                    + " characters for " + username + " in .env (see .env.example).");
        }
        if (password.toLowerCase().contains(username.toLowerCase())) {
            throw new IllegalStateException("The password for " + username + " must not contain the username.");
        }
        String hash = encoder.encode(password);
        StaffAccount existing = accounts.findByUsername(username).orElse(null);
        if (existing == null) {
            accounts.save(new StaffAccount(username, hash, role));
            System.out.println("Created account '" + username + "' with role " + role + ".");
        } else {
            existing.setPasswordHash(hash);
            existing.setRole(role);
            accounts.save(existing);
            System.out.println("Reset the password of existing account '" + username + "' (role " + role + ").");
        }
    }
}
