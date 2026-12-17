package com.catchu.friends;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

interface ConnectionRepository extends Repository<Connection, Connection.Key> {

    @Query("select c.id.friendId from Connection c where c.id.userId = :userId")
    List<UUID> findFriendIds(@Param("userId") UUID userId);
}
