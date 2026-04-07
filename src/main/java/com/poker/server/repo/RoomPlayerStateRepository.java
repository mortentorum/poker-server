package com.poker.server.repo;

import com.poker.server.model.RoomPlayerState;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RoomPlayerStateRepository implements PanacheRepositoryBase<RoomPlayerState, String> {}
