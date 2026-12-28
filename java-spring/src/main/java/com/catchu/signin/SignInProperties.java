package com.catchu.signin;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Google, Facebook and phone (Firebase) settings. A provider whose values are blank is switched
 * off: its sign-in call answers 503 SIGN_IN_NOT_CONFIGURED. See docs/social-sign-in.md.
 *
 * @param httpTimeout connect and read timeout for calls to Google, Facebook and Firebase
 */
@ConfigurationProperties("catchu.sign-in")
record SignInProperties(Duration httpTimeout, Google google, Facebook facebook, Firebase firebase) {

    SignInProperties {
        httpTimeout = httpTimeout == null ? Duration.ofSeconds(5) : httpTimeout;
        google = google == null ? new Google(null, null, null) : google;
        facebook = facebook == null ? new Facebook(null, null, null, null) : facebook;
        firebase = firebase == null ? new Firebase(null, null) : firebase;
    }

    /**
     * @param clientIds OAuth client IDs of type "Web application" that ID tokens may be issued
     *     for (the "aud" claim). The Android app asks for tokens for this client
     *     ({@code catchu.googleWebClientId} in its local.properties)
     * @param androidClientIds optional OAuth client IDs of type "Android". When set, the token must
     *     also have been requested by one of them (the "azp" claim). Google only issues those to an
     *     app with the registered package name and SHA-1, so this proves the request came from a
     *     CatchU build
     * @param jwksUri where Google publishes the keys that sign ID tokens
     */
    record Google(List<String> clientIds, List<String> androidClientIds, URI jwksUri) {

        Google {
            clientIds = clean(clientIds);
            androidClientIds = clean(androidClientIds);
            jwksUri = jwksUri == null ? URI.create("https://www.googleapis.com/oauth2/v3/certs") : jwksUri;
        }

        boolean configured() {
            return !clientIds.isEmpty();
        }
    }

    /**
     * @param appId the Facebook app's ID, the same as {@code catchu.facebookAppId} in the app
     * @param appSecret App settings, Basic, App secret. Only the server has it; never put it in the app
     * @param graphVersion pinned so that Facebook's yearly changes arrive on purpose
     */
    record Facebook(String appId, String appSecret, URI graphUrl, String graphVersion) {

        Facebook {
            appId = appId == null ? "" : appId.strip();
            appSecret = appSecret == null ? "" : appSecret.strip();
            graphUrl = graphUrl == null ? URI.create("https://graph.facebook.com") : graphUrl;
            graphVersion = graphVersion == null || graphVersion.isBlank() ? "v26.0" : graphVersion.strip();
        }

        boolean configured() {
            return !appId.isEmpty() && !appSecret.isEmpty();
        }

        @Override
        public String toString() {
            return "Facebook[appId=" + appId + ", appSecret=" + (appSecret.isEmpty() ? "" : "******")
                    + ", graphUrl=" + graphUrl + ", graphVersion=" + graphVersion + "]";
        }
    }

    /**
     * Phone sign-in: the app texts and checks the code through Firebase Authentication, then sends
     * the Firebase ID token.
     *
     * @param projectId the Firebase project's ID (Project settings, General), the same project as
     *     the app's google-services.json. Tokens must be issued by it and for it
     * @param jwksUri where Firebase publishes the keys that sign ID tokens
     */
    record Firebase(String projectId, URI jwksUri) {

        Firebase {
            projectId = projectId == null ? "" : projectId.strip();
            jwksUri = jwksUri == null
                    ? URI.create("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com")
                    : jwksUri;
        }

        boolean configured() {
            return !projectId.isEmpty();
        }
    }

    private static List<String> clean(List<String> values) {
        return values == null
                ? List.of()
                : values.stream().map(String::strip).filter(value -> !value.isEmpty()).toList();
    }
}
