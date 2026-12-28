package com.catchu.signin;

import com.catchu.shared.ServiceUnavailableException;
import com.catchu.shared.UnauthorizedException;
import com.catchu.user.IdentityProvider;
import com.catchu.user.ProviderIdentity;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.net.MalformedURLException;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Checks a Firebase ID token from phone sign-in, as Firebase asks servers to: signed by one of
 * Firebase's published keys, issued by CatchU's Firebase project and for it, not expired, and from
 * a sign-in with a phone number.
 *
 * <p>The app texts the code and checks it through Firebase, then sends the ID token here. The
 * server keeps Firebase's user id and not the number itself.
 *
 * <p>See https://firebase.google.com/docs/auth/admin/verify-id-tokens.
 */
@Component
class FirebaseTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(FirebaseTokenVerifier.class);
    private static final String ISSUER_PREFIX = "https://securetoken.google.com/";
    private static final int JWKS_SIZE_LIMIT = 50 * 1024;
    private static final int MAX_SUBJECT_LENGTH = 128;
    /** The same allowance Nimbus gives the expiry, for a server clock that runs a little slow. */
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(60);

    private final DefaultJWTProcessor<SecurityContext> processor;

    FirebaseTokenVerifier(SignInProperties properties) {
        this.processor = properties.firebase().configured() ? createProcessor(properties) : null;
    }

    ProviderIdentity verify(String idToken) {
        if (processor == null) {
            throw new ServiceUnavailableException(
                    "SIGN_IN_NOT_CONFIGURED", "Phone sign-in is not set up on this server");
        }
        JWTClaimsSet claims;
        try {
            claims = processor.process(idToken, null);
        } catch (KeySourceException e) {
            log.warn("Could not load Firebase's signing keys", e);
            throw new ServiceUnavailableException("PROVIDER_UNAVAILABLE", "Could not reach Firebase. Try again.");
        } catch (ParseException | BadJOSEException | JOSEException e) {
            log.info("Rejected a Firebase ID token: {}", e.getMessage());
            throw rejected();
        }
        Instant latest = Instant.now().plus(CLOCK_SKEW);
        if (!inThePast(claims.getIssueTime(), latest) || !inThePast(authTime(claims), latest)) {
            log.info("Rejected a Firebase ID token issued in the future");
            throw rejected();
        }
        String subject = claims.getSubject();
        if (subject == null || subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
            log.info("Rejected a Firebase ID token without a usable user id");
            throw rejected();
        }
        // Firebase also signs tokens for other ways in, such as anonymous sign-in. Only a checked
        // phone number counts here.
        Object provider = claims.getClaim("firebase") instanceof Map<?, ?> firebase
                ? firebase.get("sign_in_provider")
                : null;
        if (!"phone".equals(provider) || !(claims.getClaim("phone_number") instanceof String number)
                || number.isBlank()) {
            log.info("Rejected a Firebase ID token that is not from phone sign-in ({})", provider);
            throw rejected();
        }
        return new ProviderIdentity(IdentityProvider.PHONE, subject, null, false, null, null);
    }

    private static DefaultJWTProcessor<SecurityContext> createProcessor(SignInProperties properties) {
        SignInProperties.Firebase settings = properties.firebase();
        int timeoutMillis = (int) properties.httpTimeout().toMillis();
        JWKSource<SecurityContext> firebaseKeys;
        try {
            // Cached, refreshed when Firebase rotates its keys, and retried once on a network error.
            firebaseKeys = JWKSourceBuilder.<SecurityContext>create(
                            settings.jwksUri().toURL(),
                            new DefaultResourceRetriever(timeoutMillis, timeoutMillis, JWKS_SIZE_LIMIT))
                    .retrying(true)
                    .build();
        } catch (MalformedURLException | IllegalArgumentException e) {
            throw new IllegalStateException("catchu.sign-in.firebase.jwks-uri is not a URL", e);
        }
        var processor = new DefaultJWTProcessor<SecurityContext>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, firebaseKeys));
        processor.setJWTClaimsSetVerifier(
                new DefaultJWTClaimsVerifier<>(
                        Set.of(settings.projectId()),
                        new JWTClaimsSet.Builder().issuer(ISSUER_PREFIX + settings.projectId()).build(),
                        Set.of("iss", "sub", "aud", "exp", "iat", "auth_time"),
                        Set.of()));
        return processor;
    }

    private static Date authTime(JWTClaimsSet claims) {
        try {
            return claims.getDateClaim("auth_time");
        } catch (ParseException e) {
            return null;
        }
    }

    private static boolean inThePast(Date time, Instant latest) {
        return time != null && !time.toInstant().isAfter(latest);
    }

    private static UnauthorizedException rejected() {
        return new UnauthorizedException("Firebase did not confirm this sign-in");
    }
}
