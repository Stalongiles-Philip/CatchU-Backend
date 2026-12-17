package com.catchu.user;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "users")
class User {

    @Id private UUID id;
    private String displayName;
    private Long cityId; // an id, not a City: the city module owns that table
    private boolean onboardingComplete;

    protected User() {} // for JPA

    UUID getId() {
        return id;
    }

    String getDisplayName() {
        return displayName;
    }

    Long getCityId() {
        return cityId;
    }

    boolean isOnboardingComplete() {
        return onboardingComplete;
    }
}
