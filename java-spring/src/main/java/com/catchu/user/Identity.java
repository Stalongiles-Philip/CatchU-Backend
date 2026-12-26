package com.catchu.user;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** One way of signing in to an account, such as a Google account. */
@Entity
@Table(name = "auth_identities")
class Identity {

    @Id private UUID id;
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private IdentityProvider provider;

    private String subject;
    private String email;
    private boolean emailVerified;
    private Instant createdAt;
    private Instant lastSignInAt;

    protected Identity() {} // for JPA

    Identity(UUID userId, ProviderIdentity identity, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.provider = identity.provider();
        this.subject = identity.subject();
        this.email = identity.email();
        this.emailVerified = identity.emailVerified();
        this.createdAt = now;
        this.lastSignInAt = now;
    }

    UUID getUserId() {
        return userId;
    }

    IdentityProvider getProvider() {
        return provider;
    }

    /** The provider's latest answer wins: people change their email. */
    void signedIn(ProviderIdentity latest, Instant now) {
        this.email = latest.email();
        this.emailVerified = latest.emailVerified();
        this.lastSignInAt = now;
    }
}
