package com.poker.server.repo;

import com.poker.server.model.HandHistory;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class HandHistoryRepository implements PanacheRepositoryBase<HandHistory, String> {

    public List<HandHistory> findByGame(String gameRecordId) {
        return list("gameRecordId = ?1 order by handNumber", gameRecordId);
    }
}
