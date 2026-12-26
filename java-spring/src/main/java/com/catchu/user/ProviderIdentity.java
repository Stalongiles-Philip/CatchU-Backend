package com.catchu.user;

/**
 * A person as a sign-in provider vouched for them, after their token was verified.
 *
 * @param subject the provider's stable id for the person
 * @param emailVerified whether the provider checked that the person owns {@code email}. Only
 *     verified emails are used to join a new sign-in method to an existing account
 */
public record ProviderIdentity(
        IdentityProvider provider,
        String subject,
        String email,
        boolean emailVerified,
        String displayName,
        String avatarUrl) {}
