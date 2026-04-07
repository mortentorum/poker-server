package com.poker.server.repo;

import com.poker.server.model.PlayerGameResult;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class PlayerGameResultRepository implements PanacheRepositoryBase<PlayerGameResult, String> {

    public List<PlayerGameResult> findByPlayer(String playerId) {
        return list("playerId", playerId);
    }

    public List<PlayerGameResult> findByGame(String gameRecordId) {
        return list("gameRecordId", gameRecordId);
    }

    /** All results, used for leaderboard aggregation. */
    public List<PlayerGameResult> getAllResults() {
        return list("id is not null");
    }
}
