package com.poker.server.repo;

import com.poker.server.model.InviteCode;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class InviteCodeRepository implements PanacheRepositoryBase<InviteCode, String> {

    public Optional<InviteCode> findByCode(String code) {
        return find("code", code).firstResultOptional();
    }

    public List<InviteCode> listByCreator(String adminId) {
        return list("createdByPlayerId", adminId);
    }
}
