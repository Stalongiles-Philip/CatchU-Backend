package com.catchu.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sessions: a short-lived access token (JWT) plus a single-use refresh token.
 *
 * <p>Each sign-in starts a token family. A refresh uses up the presented token and issues the
 * next one in the same family. If a used token comes back, someone has a copy of it, so the whole
 * family is revoked and the user has to sign in again (contract: {@code POST /v1/auth/refresh}).
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    private static final int TOKEN_BYTES = 32;

    private final AccessTokens accessTokens;
    private final RefreshTokenRepository refreshTokens;
    private final AuthProperties properties;
    private final SecureRandom random = new SecureRandom();
    private final Clock clock = Clock.systemUTC();

    SessionService(AccessTokens accessTokens, RefreshTokenRepository refreshTokens, AuthProperties properties) {
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
    }

    /** Signs the user in on one more device. */
    @Transactional
    public TokenPair start(UUID userId) {
        return issue(userId, UUID.randomUUID());
    }

    /** The next token pair, or empty if the refresh token is unknown, expired, revoked or reused. */
    @Transactional
    Optional<TokenPair> refresh(String refreshToken) {
        Instant now = clock.instant();
        Optional<RefreshToken> found = refreshTokens.findByTokenHash(hash(refreshToken));
        if (found.isEmpty() || !found.get().isUsable(now)) {
            return Optional.empty();
        }
        RefreshToken token = found.get();
        if (refreshTokens.markUsed(token.getId(), now) == 0) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            log.warn("A used refresh token was presented again; signed out user {} on that device",
                    token.getUserId());
            return Optional.empty();
        }
        return Optional.of(issue(token.getUserId(), token.getFamilyId()));
    }

    /** Signs out the device that holds this refresh token. Unknown tokens, or another user's, are ignored. */
    @Transactional
    void end(UUID userId, String refreshToken) {
        refreshTokens.findByTokenHash(hash(refreshToken))
                .filter(token -> token.getUserId().equals(userId))
                .ifPresent(token -> refreshTokens.revokeFamily(token.getFamilyId(), clock.instant()));
    }

    /** Signs the user out everywhere. Access tokens already issued stay valid until they expire. */
    @Transactional
    void endAll(UUID userId) {
        refreshTokens.revokeAllOf(userId, clock.instant());
    }

    private TokenPair issue(UUID userId, UUID familyId) {
        Instant now = clock.instant();
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(
                userId, familyId, hash(refreshToken), now, now.plus(properties.refreshTokenLifetime())));
        return new TokenPair(
                accessTokens.issue(userId), refreshToken, accessTokens.lifetime().toSeconds());
    }

    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every JVM has SHA-256
        }
    }
}
