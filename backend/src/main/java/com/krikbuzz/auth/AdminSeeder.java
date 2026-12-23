package com.krikbuzz.auth;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admin account on first start from ADMIN_EMAIL and ADMIN_PASSWORD. Does nothing if it exists. */
@Component
public class AdminSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuthProperties props;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder, AuthProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = props.adminEmail() == null ? "" : props.adminEmail().trim().toLowerCase();
        String password = props.adminPassword() == null ? "" : props.adminPassword();
        if (email.isEmpty() || password.isEmpty()) {
            log.info("ADMIN_EMAIL / ADMIN_PASSWORD not set, so no admin account is created.");
            return;
        }
        if (password.length() < 8) {
            log.warn("ADMIN_PASSWORD must be at least 8 characters. Admin account not created.");
            return;
        }
        if (users.findByEmail(email).isPresent()) {
            log.info("Admin account {} already exists.", email);
            return;
        }
        String name = props.adminName() == null || props.adminName().isBlank() ? "Admin" : props.adminName();
        users.insert(new AppUser(UUID.randomUUID(), email, name, encoder.encode(password), "admin", true), null, null);
        log.info("Created admin account {}.", email);
    }
}
