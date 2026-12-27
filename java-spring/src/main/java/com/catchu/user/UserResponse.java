package com.catchu.user;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * The signed-in user, as the contract's User schema. Fields without a value are left out, as the
 * contract asks: the API never sends explicit nulls.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserResponse(
        String id,
        String displayName,
        String phoneNumber,
        String email,
        String avatarUrl,
        City city,
        boolean onboardingCompleted,
        List<IdentityProvider> identities) {

    /** The contract's City: a string id, and the state as {@code region}. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record City(String id, String name, String region, String countryCode) {}
}
