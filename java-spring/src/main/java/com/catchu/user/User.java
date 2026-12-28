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
    private String email;
    private String avatarUrl;

    protected User() {} // for JPA

    /** A new account from a sign-in provider. The name is a suggestion; onboarding confirms it. */
    static User signedUpWith(ProviderIdentity identity) {
        User user = new User();
        user.id = UUID.randomUUID();
        user.displayName = blankToNull(identity.displayName());
        user.email = blankToNull(identity.email());
        user.avatarUrl = blankToNull(identity.avatarUrl());
        return user;
    }

    /** Fills in what the account does not have yet. Never overwrites what the user chose. */
    void fillMissing(ProviderIdentity identity) {
        if (email == null) {
            email = blankToNull(identity.email());
        }
        if (avatarUrl == null) {
            avatarUrl = blankToNull(identity.avatarUrl());
        }
    }

    /** The name the user chose. {@link UserService} checks it first. */
    void rename(String name) {
        this.displayName = name;
    }

    /** Onboarding is finished for good. Needs a name (the database checks it too). */
    void completeOnboarding() {
        if (displayName == null) {
            throw new IllegalStateException("A user without a name cannot finish onboarding");
        }
        this.onboardingComplete = true;
    }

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

    String getEmail() {
        return email;
    }

    String getAvatarUrl() {
        return avatarUrl;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
