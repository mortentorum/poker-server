package com.poker.server.repo;

import com.poker.server.model.PlayerAccount;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

@ApplicationScoped
public class PlayerAccountRepository implements PanacheRepositoryBase<PlayerAccount, String> {

    public Optional<PlayerAccount> findByUsername(String username) {
        return find("username", username).firstResultOptional();
    }
}
