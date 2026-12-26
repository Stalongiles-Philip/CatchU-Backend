package com.catchu.auth;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Session settings.
 *
 * @param devTokens fixed bearer tokens and the user each one signs in. Empty unless
 *     application-local.yml or the test settings fill it, so a production server has none
 * @param accessTokenLifetime how long a JWT is accepted
 * @param refreshTokenLifetime how long a refresh token can be exchanged. Each refresh starts
 *     the lifetime again, so an app that is used at least this often stays signed in
 */
@ConfigurationProperties("catchu.auth")
record AuthProperties(
        Map<String, UUID> devTokens,
        Duration accessTokenLifetime,
        Duration refreshTokenLifetime,
        Jwt jwt) {

    AuthProperties {
        devTokens = devTokens == null ? Map.of() : Map.copyOf(devTokens);
        accessTokenLifetime = accessTokenLifetime == null ? Duration.ofMinutes(15) : accessTokenLifetime;
        refreshTokenLifetime = refreshTokenLifetime == null ? Duration.ofDays(30) : refreshTokenLifetime;
        jwt = jwt == null ? new Jwt(null, null, false) : jwt;
    }

    /**
     * @param issuer the "iss" claim of the access tokens
     * @param privateKey RSA private key (PKCS#8, PEM or plain base64) that signs access tokens.
     *     {@code ./gradlew signInSetup} generates one
     * @param ephemeralKeyAllowed when no key is set, make one up at startup instead of failing.
     *     Access tokens then stop working after a restart, which the app recovers from by
     *     refreshing. For development and tests only
     */
    record Jwt(String issuer, String privateKey, boolean ephemeralKeyAllowed) {

        Jwt {
            issuer = issuer == null || issuer.isBlank() ? "catchu" : issuer;
            privateKey = privateKey == null ? "" : privateKey.strip();
        }
    }
}
