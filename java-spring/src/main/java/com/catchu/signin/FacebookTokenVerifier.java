package com.catchu.signin;

import com.catchu.shared.ServiceUnavailableException;
import com.catchu.shared.UnauthorizedException;
import com.catchu.user.IdentityProvider;
import com.catchu.user.ProviderIdentity;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Checks a Facebook user access token with the Graph API.
 *
 * <ol>
 *   <li>{@code debug_token}, with the app's own credentials: the token is valid and was issued to
 *       CatchU's Facebook app, not to another app that a user also signed in to.
 *   <li>{@code /me} with the token: the person's name, email and picture.
 * </ol>
 *
 * <p>Every call carries {@code appsecret_proof}, so a stolen token is useless without the secret.
 */
@Component
class FacebookTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(FacebookTokenVerifier.class);
    private static final String FIELDS = "id,name,email,picture.type(large)";

    record DebugToken(Data data) {

        record Data(
                @JsonProperty("app_id") String appId,
                @JsonProperty("is_valid") boolean isValid,
                @JsonProperty("user_id") String userId) {}
    }

    record Me(String id, String name, String email, Picture picture) {

        record Picture(PictureData data) {}

        record PictureData(String url, @JsonProperty("is_silhouette") boolean isSilhouette) {}
    }

    private final SignInProperties.Facebook settings;
    private final RestClient graph;

    FacebookTokenVerifier(SignInProperties properties, RestClient.Builder builder) {
        this.settings = properties.facebook();
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(properties.httpTimeout());
        requests.setReadTimeout(properties.httpTimeout());
        this.graph = builder.baseUrl(settings.graphUrl().toString()).requestFactory(requests).build();
    }

    ProviderIdentity verify(String accessToken) {
        if (!settings.configured()) {
            throw new ServiceUnavailableException(
                    "SIGN_IN_NOT_CONFIGURED", "Facebook sign-in is not set up on this server");
        }
        try {
            DebugToken debug =
                    graph.get()
                            .uri(uri -> uri.path("/{version}/debug_token")
                                    .queryParam("input_token", "{token}")
                                    .queryParam("access_token", "{appToken}")
                                    .build(Map.of(
                                            "version", settings.graphVersion(),
                                            "token", accessToken,
                                            "appToken", settings.appId() + "|" + settings.appSecret())))
                            .retrieve()
                            .body(DebugToken.class);
            DebugToken.Data token = debug == null ? null : debug.data();
            if (token == null || !token.isValid() || token.userId() == null) {
                log.info("Rejected a Facebook token that is not valid");
                throw rejected();
            }
            if (!settings.appId().equals(token.appId())) {
                log.info("Rejected a Facebook token issued to app {}", token.appId());
                throw rejected();
            }
            Me me =
                    graph.get()
                            .uri(uri -> uri.path("/{version}/me")
                                    .queryParam("fields", "{fields}")
                                    .queryParam("access_token", "{token}")
                                    .queryParam("appsecret_proof", "{proof}")
                                    .build(Map.of(
                                            "version", settings.graphVersion(),
                                            "fields", FIELDS,
                                            "token", accessToken,
                                            "proof", appSecretProof(accessToken))))
                            .retrieve()
                            .body(Me.class);
            if (me == null || !token.userId().equals(me.id())) {
                log.info("Rejected a Facebook token whose /me does not match debug_token");
                throw rejected();
            }
            boolean hasPhoto = me.picture() != null && me.picture().data() != null
                    && !me.picture().data().isSilhouette();
            // Facebook does not say whether it checked the email, so it never joins accounts.
            return new ProviderIdentity(
                    IdentityProvider.FACEBOOK,
                    me.id(),
                    me.email(),
                    false,
                    me.name(),
                    hasPhoto ? me.picture().data().url() : null);
        } catch (HttpClientErrorException e) {
            // 4xx: Facebook refused the token, or refused CatchU's app credentials. The body says which.
            log.info("Facebook answered {}: {}", e.getStatusCode().value(), e.getResponseBodyAsString());
            throw rejected();
        } catch (RestClientException e) {
            // Not the exception itself: its message has the URL, which holds the token and the secret.
            log.warn("Could not check a token with Facebook: {}", e.getMostSpecificCause().toString());
            throw new ServiceUnavailableException("PROVIDER_UNAVAILABLE", "Could not reach Facebook. Try again.");
        }
    }

    /** HMAC-SHA256 of the token with the app secret, as Graph API's "Require App Secret" expects. */
    private String appSecretProof(String accessToken) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(settings.appSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(accessToken.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e); // every JVM has HmacSHA256
        }
    }

    private static UnauthorizedException rejected() {
        return new UnauthorizedException("Facebook did not confirm this sign-in");
    }
}
