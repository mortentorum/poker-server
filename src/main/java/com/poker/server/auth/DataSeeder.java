package com.poker.server.auth;

import com.poker.server.model.PlayerAccount;
import com.poker.server.repo.PlayerAccountRepository;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.mindrot.jbcrypt.BCrypt;

import java.time.Instant;
import java.util.UUID;

/**
 * Creates the default admin account on first startup if it does not already
 * exist.
 *
 * <p><strong>Change the admin password immediately after first login.</strong>
 * The default credentials are {@code admin / admin123}.
 */
@ApplicationScoped
public class DataSeeder {

    private static final Logger LOG = Logger.getLogger(DataSeeder.class);

    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_DEFAULT_PASSWORD = "admin123";

    @Inject
    PlayerAccountRepository playerRepo;

    @Transactional
    void onStart(@Observes StartupEvent ev) {
        if (playerRepo.findByUsername(ADMIN_USERNAME).isPresent()) {
            LOG.debug("Admin account already exists — skipping seed");
            return;
        }

        PlayerAccount admin = new PlayerAccount();
        admin.id           = UUID.randomUUID().toString();
        admin.username     = ADMIN_USERNAME;
        admin.displayName  = "Admin";
        admin.passwordHash = BCrypt.hashpw(ADMIN_DEFAULT_PASSWORD, BCrypt.gensalt());
        admin.role         = "ADMIN";
        admin.createdAt    = Instant.now();

        playerRepo.persist(admin);
        LOG.infof("Seeded admin account (username='%s'). CHANGE THE PASSWORD!", ADMIN_USERNAME);
    }
}
