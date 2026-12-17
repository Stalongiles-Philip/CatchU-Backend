package com.catchu.auth;

import java.util.Map;
import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Demo tokens and the user each one signs in. Empty unless application-local.yml fills it. */
@ConfigurationProperties("catchu.auth")
record AuthProperties(Map<String, UUID> devTokens) {

    AuthProperties {
        devTokens = devTokens == null ? Map.of() : Map.copyOf(devTokens);
    }
}
