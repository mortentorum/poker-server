package com.poker.server.repo;

import com.poker.server.model.GameRecord;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class GameRecordRepository implements PanacheRepositoryBase<GameRecord, String> {

    public List<GameRecord> listCompleted() {
        return list("status = 'COMPLETED' order by completedAt desc");
    }
}
