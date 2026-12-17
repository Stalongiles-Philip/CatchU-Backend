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
 * Who is calling?
 *
 * <p>Day 2 looks the bearer token up in a fixed table from the settings. The table is empty
 * unless a developer fills it in, so nothing can sign in to a production server yet. Real JWTs
 * replace the lookup later; {@link CurrentUser} and every controller using it stay the same.
 */
@Component
class CurrentUserResolver implements HandlerMethodArgumentResolver {

    private static final String PREFIX = "Bearer ";

    private final AuthProperties properties;

    CurrentUserResolver(AuthProperties properties) {
        this.properties = properties;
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
        UUID userId = properties.devTokens().get(header.substring(PREFIX.length()).strip());
        if (userId == null) {
            throw new UnauthorizedException();
        }
        return userId;
    }
}
