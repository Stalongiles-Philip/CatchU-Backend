package com.catchu.testing;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Google's and Firebase's key endpoints and the two Facebook Graph API calls, on a local port.
 * Google ID tokens are signed with {@link #googleKey}, Firebase ID tokens with {@link #firebaseKey},
 * and Facebook tokens are whatever {@link #addFacebookToken} registered. Nothing leaves the machine.
 */
public final class ProviderStub {

    public static final String GOOGLE_CLIENT_ID = "test-web-client.apps.googleusercontent.com";
    public static final String FACEBOOK_APP_ID = "1234567890";
    public static final String FACEBOOK_APP_SECRET = "test-app-secret";
    public static final String FIREBASE_PROJECT_ID = "test-catchu";

    private static ProviderStub shared;

    /** A Facebook user as debug_token and /me describe them. */
    public record FacebookUser(String appId, String id, String name, String email) {}

    public final RSAKey googleKey;
    public final RSAKey firebaseKey;
    private final HttpServer server;
    private final Map<String, FacebookUser> facebookTokens = new ConcurrentHashMap<>();
    private volatile boolean googleDown;
    private volatile boolean facebookDown;
    private volatile boolean firebaseDown;

    public ProviderStub() {
        try {
            googleKey = new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
            firebaseKey = new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException | JOSEException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/google/certs", this::googleCerts);
        server.createContext("/firebase/jwks", this::firebaseKeys);
        server.createContext("/facebook/", this::facebook);
        server.start();
    }

    /** One stub for all integration tests, which share one application. */
    public static synchronized ProviderStub shared() {
        if (shared == null) {
            shared = new ProviderStub();
        }
        return shared;
    }

    public URI googleJwksUri() {
        return URI.create(baseUrl() + "/google/certs");
    }

    public URI facebookGraphUrl() {
        return URI.create(baseUrl() + "/facebook");
    }

    public URI firebaseJwksUri() {
        return URI.create(baseUrl() + "/firebase/jwks");
    }

    public void setGoogleDown(boolean down) {
        googleDown = down;
    }

    public void setFirebaseDown(boolean down) {
        firebaseDown = down;
    }

    public void setFacebookDown(boolean down) {
        facebookDown = down;
    }

    /** A Google ID token for CatchU's web client, valid for an hour. {@code changes} can break it. */
    public String googleIdToken(String subject, String email, boolean emailVerified, String name,
            Consumer<JWTClaimsSet.Builder> changes) {
        return signGoogleToken(googleKey, subject, email, emailVerified, name, changes);
    }

    public String googleIdToken(String subject, String email, boolean emailVerified, String name) {
        return googleIdToken(subject, email, emailVerified, name, claims -> {});
    }

    /** Signs like Google, with any key: pass another key to forge a token. */
    public static String signGoogleToken(RSAKey key, String subject, String email, boolean emailVerified,
            String name, Consumer<JWTClaimsSet.Builder> changes) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer("https://accounts.google.com")
                .audience(GOOGLE_CLIENT_ID)
                .subject(subject)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .claim("azp", "test-android-client.apps.googleusercontent.com")
                .claim("email", email)
                .claim("email_verified", emailVerified)
                .claim("name", name)
                .claim("picture", "https://lh3.googleusercontent.com/a/" + subject);
        changes.accept(claims);
        return sign(key, claims.build());
    }

    /**
     * A Firebase ID token from phone sign-in for CatchU's project, valid for an hour. {@code changes}
     * can break it.
     */
    public String firebasePhoneToken(String uid, String phoneNumber, Consumer<JWTClaimsSet.Builder> changes) {
        return signFirebaseToken(firebaseKey, uid, phoneNumber, changes);
    }

    public String firebasePhoneToken(String uid, String phoneNumber) {
        return firebasePhoneToken(uid, phoneNumber, claims -> {});
    }

    /** Signs like Firebase, with any key: pass another key to forge a token. */
    public static String signFirebaseToken(RSAKey key, String uid, String phoneNumber,
            Consumer<JWTClaimsSet.Builder> changes) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer("https://securetoken.google.com/" + FIREBASE_PROJECT_ID)
                .audience(FIREBASE_PROJECT_ID)
                .subject(uid)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)))
                .claim("auth_time", now.getEpochSecond())
                .claim("user_id", uid)
                .claim("phone_number", phoneNumber)
                .claim("firebase", Map.of(
                        "identities", Map.of("phone", List.of(phoneNumber)),
                        "sign_in_provider", "phone"));
        changes.accept(claims);
        return sign(key, claims.build());
    }

    public void addFacebookToken(String token, FacebookUser user) {
        facebookTokens.put(token, user);
    }

    private static String sign(RSAKey key, JWTClaimsSet claims) {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).type(JOSEObjectType.JWT).build(),
                claims);
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private void firebaseKeys(HttpExchange exchange) throws IOException {
        if (firebaseDown) {
            respond(exchange, 503, "{}");
            return;
        }
        respond(exchange, 200, new JWKSet(firebaseKey.toPublicJWK()).toString());
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void googleCerts(HttpExchange exchange) throws IOException {
        if (googleDown) {
            respond(exchange, 503, "{}");
            return;
        }
        respond(exchange, 200, new JWKSet(googleKey.toPublicJWK()).toString());
    }

    private void facebook(HttpExchange exchange) throws IOException {
        if (facebookDown) {
            respond(exchange, 500, "{\"error\":{\"message\":\"Service temporarily unavailable\"}}");
            return;
        }
        Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
        String path = exchange.getRequestURI().getPath();
        if (path.endsWith("/debug_token")) {
            if (!(FACEBOOK_APP_ID + "|" + FACEBOOK_APP_SECRET).equals(query.get("access_token"))) {
                respond(exchange, 400, oauthError("Invalid OAuth access token signature."));
                return;
            }
            FacebookUser user = facebookTokens.get(query.get("input_token"));
            respond(exchange, 200, user == null
                    ? "{\"data\":{\"is_valid\":false,\"error\":{\"code\":190,\"message\":\"Invalid token\"}}}"
                    : "{\"data\":{\"app_id\":\"%s\",\"type\":\"USER\",\"is_valid\":true,\"user_id\":\"%s\"}}"
                            .formatted(user.appId(), user.id()));
        } else if (path.endsWith("/me")) {
            String token = query.get("access_token");
            FacebookUser user = facebookTokens.get(token);
            if (user == null || !appSecretProof(token).equals(query.get("appsecret_proof"))
                    || !"id,name,email,picture.type(large)".equals(query.get("fields"))) {
                respond(exchange, 400, oauthError("Invalid OAuth access token data."));
                return;
            }
            String email = user.email() == null ? "" : ",\"email\":\"" + user.email() + "\"";
            respond(exchange, 200, ("{\"id\":\"%s\",\"name\":\"%s\"%s,\"picture\":{\"data\":"
                    + "{\"url\":\"https://platform-lookaside.fbsbx.com/%s\",\"is_silhouette\":false}}}")
                            .formatted(user.id(), user.name(), email, user.id()));
        } else {
            respond(exchange, 404, oauthError("Unknown path"));
        }
    }

    private static String oauthError(String message) {
        return "{\"error\":{\"message\":\"" + message + "\",\"type\":\"OAuthException\",\"code\":190}}";
    }

    private static String appSecretProof(String token) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(FACEBOOK_APP_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(token.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> values = new HashMap<>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                int equals = pair.indexOf('=');
                values.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
            }
        }
        return values;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
