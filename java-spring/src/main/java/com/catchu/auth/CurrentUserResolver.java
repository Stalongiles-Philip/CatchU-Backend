package com.catchu.auth;

import com.catchu.shared.UnauthorizedException;
import java.util.UUID;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Who is calling? The bearer token is an access token issued at sign-in or refresh.
 *
 * <p>In development and tests it can also be one of the fixed demo tokens from the settings
 * ({@code catchu.auth.dev-tokens}), which production does not have.
 */
@Component
class CurrentUserResolver implements HandlerMethodArgumentResolver {

    private static final String PREFIX = "Bearer ";

    private final AuthProperties properties;
    private final AccessTokens accessTokens;

    CurrentUserResolver(AuthProperties properties, AccessTokens accessTokens) {
        this.properties = properties;
        this.accessTokens = accessTokens;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                && parameter.getParameterType() == UUID.class;
    }

    @Override
    public UUID resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer container,
            NativeWebRequest request,
            WebDataBinderFactory binderFactory) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            throw new UnauthorizedException();
        }
        String token = header.substring(PREFIX.length()).strip();
        UUID devUser = properties.devTokens().get(token);
        if (devUser != null) {
            return devUser;
        }
        return accessTokens.verify(token).orElseThrow(UnauthorizedException::new);
    }
}
