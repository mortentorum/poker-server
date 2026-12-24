package com.poker.server.auth;

import com.poker.server.model.PlayerAccount;
import com.poker.server.repo.PlayerAccountRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;
import org.mindrot.jbcrypt.BCrypt;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Creates the default admin account on first startup if it does not already
 * exist.
 *
 * <p>The initial password must be supplied through configuration. No fallback
 * password is embedded in the application.
 */
@ApplicationScoped
public class DataSeeder {

    private static final Logger LOG = Logger.getLogger(DataSeeder.class);

    private static final String ADMIN_USERNAME = "admin";
    private static final int MIN_INITIAL_PASSWORD_LENGTH = 12;

    @Inject
    PlayerAccountRepository playerRepo;

    @Inject
    @ConfigProperty(name = "poker.admin.initial-password")
    Optional<String> configuredInitialAdminPassword;

    @Transactional
    void onStart(@Observes StartupEvent ev) {
        if (playerRepo.findByUsername(ADMIN_USERNAME).isPresent()) {
            LOG.debug("Admin account already exists — skipping seed");
            return;
        }

        String initialAdminPassword = configuredInitialAdminPassword.orElse("");
        if (initialAdminPassword.isBlank()) {
            throw new IllegalStateException(
                    "No admin account exists. Set POKER_ADMIN_PASSWORD before first startup.");
        }
        if (initialAdminPassword.length() < MIN_INITIAL_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "POKER_ADMIN_PASSWORD must contain at least "
                            + MIN_INITIAL_PASSWORD_LENGTH + " characters.");
        }

        PlayerAccount admin = new PlayerAccount();
        admin.id           = UUID.randomUUID().toString();
        admin.username     = ADMIN_USERNAME;
        admin.displayName  = "Admin";
        admin.passwordHash = BCrypt.hashpw(initialAdminPassword, BCrypt.gensalt());
        admin.role         = "ADMIN";
        admin.createdAt    = Instant.now();

        playerRepo.persist(admin);
        LOG.infof("Seeded admin account (username='%s')", ADMIN_USERNAME);
    }
}
