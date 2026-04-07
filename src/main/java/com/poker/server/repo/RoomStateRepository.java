package com.poker.server.repo;

import com.poker.server.model.RoomState;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RoomStateRepository implements PanacheRepositoryBase<RoomState, String> {}
