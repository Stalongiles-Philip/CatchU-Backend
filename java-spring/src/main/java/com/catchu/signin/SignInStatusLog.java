package com.catchu.signin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Says at startup which sign-in providers work, so a missing setting is not a mystery. */
@Component
class SignInStatusLog implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SignInStatusLog.class);

    private final SignInProperties properties;

    SignInStatusLog(SignInProperties properties) {
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        var google = properties.google();
        if (google.configured()) {
            log.info("Google sign-in: on, for web client {}{}", google.clientIds(),
                    google.androidClientIds().isEmpty() ? "" : ", from Android clients " + google.androidClientIds());
        } else {
            log.info("Google sign-in: off. Set CATCHU_GOOGLE_CLIENT_IDS (see docs/social-sign-in.md)");
        }
        var facebook = properties.facebook();
        if (facebook.configured()) {
            log.info("Facebook sign-in: on, for app {}, Graph API {}", facebook.appId(), facebook.graphVersion());
        } else {
            log.info("Facebook sign-in: off. Set CATCHU_FACEBOOK_APP_ID and CATCHU_FACEBOOK_APP_SECRET"
                    + " (see docs/social-sign-in.md)");
        }
        var firebase = properties.firebase();
        if (firebase.configured()) {
            log.info("Phone sign-in: on, for Firebase project {}", firebase.projectId());
        } else {
            log.info("Phone sign-in: off. Set CATCHU_FIREBASE_PROJECT_ID (see docs/social-sign-in.md)");
        }
    }
}
