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
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Checks a Google ID token as Google asks servers to: signed by one of Google's published keys,
 * issued by Google, meant for CatchU's web client, and not expired.
 *
 * <p>See https://developers.google.com/identity/gsi/web/guides/verify-google-id-token.
 */
@Component
class GoogleTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(GoogleTokenVerifier.class);
    private static final Set<String> ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");
    private static final int JWKS_SIZE_LIMIT = 50 * 1024;

    private final SignInProperties.Google settings;
    private final DefaultJWTProcessor<SecurityContext> processor;

    GoogleTokenVerifier(SignInProperties properties) {
        this.settings = properties.google();
        this.processor = settings.configured() ? createProcessor(properties) : null;
    }

    ProviderIdentity verify(String idToken) {
        if (processor == null) {
            throw new ServiceUnavailableException(
                    "SIGN_IN_NOT_CONFIGURED", "Google sign-in is not set up on this server");
        }
        JWTClaimsSet claims;
        try {
            claims = processor.process(idToken, null);
        } catch (KeySourceException e) {
            log.warn("Could not load Google's signing keys", e);
            throw new ServiceUnavailableException("PROVIDER_UNAVAILABLE", "Could not reach Google. Try again.");
        } catch (ParseException | BadJOSEException | JOSEException e) {
            log.info("Rejected a Google ID token: {}", e.getMessage());
            throw rejected();
        }
        if (!ISSUERS.contains(claims.getIssuer())) {
            log.info("Rejected a Google ID token from issuer {}", claims.getIssuer());
            throw rejected();
        }
        Object requestedBy = claims.getClaim("azp");
        if (!settings.androidClientIds().isEmpty() && !settings.androidClientIds().contains(requestedBy)) {
            log.info("Rejected a Google ID token requested by client {}", requestedBy);
            throw rejected();
        }
        Object emailVerified = claims.getClaim("email_verified");
        return new ProviderIdentity(
                IdentityProvider.GOOGLE,
                claims.getSubject(),
                stringClaim(claims, "email"),
                Boolean.TRUE.equals(emailVerified) || "true".equals(emailVerified),
                stringClaim(claims, "name"),
                stringClaim(claims, "picture"));
    }

    private static DefaultJWTProcessor<SecurityContext> createProcessor(SignInProperties properties) {
        int timeoutMillis = (int) properties.httpTimeout().toMillis();
        JWKSource<SecurityContext> googleKeys;
        try {
            // Cached, refreshed when Google rotates its keys, and retried once on a network error.
            googleKeys = JWKSourceBuilder.<SecurityContext>create(
                            properties.google().jwksUri().toURL(),
                            new DefaultResourceRetriever(timeoutMillis, timeoutMillis, JWKS_SIZE_LIMIT))
                    .retrying(true)
                    .build();
        } catch (MalformedURLException | IllegalArgumentException e) {
            throw new IllegalStateException("catchu.sign-in.google.jwks-uri is not a URL", e);
        }
        var processor = new DefaultJWTProcessor<SecurityContext>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, googleKeys));
        processor.setJWTClaimsSetVerifier(
                new DefaultJWTClaimsVerifier<>(
                        new HashSet<>(properties.google().clientIds()),
                        new JWTClaimsSet.Builder().build(),
                        Set.of("iss", "sub", "aud", "exp", "iat"),
                        Set.of()));
        return processor;
    }

    private static String stringClaim(JWTClaimsSet claims, String name) {
        return claims.getClaim(name) instanceof String value ? value : null;
    }

    private static UnauthorizedException rejected() {
        return new UnauthorizedException("Google did not confirm this sign-in");
    }
}
