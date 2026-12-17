package com.catchu.friends;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;

/** userId knows friendId. Every friendship is stored once in each direction. */
@Entity
@Table(name = "connections")
class Connection {

    @EmbeddedId private Key id;

    protected Connection() {} // for JPA

    @Embeddable
    record Key(UUID userId, UUID friendId) implements Serializable {}
}
