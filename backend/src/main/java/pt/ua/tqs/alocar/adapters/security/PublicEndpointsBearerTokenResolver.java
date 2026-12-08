package pt.ua.tqs.alocar.adapters.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * BR12: ignores the Authorization header on the public endpoints, so a stale or invalid token left in
 * the client does not turn a login, an activation or a sign-up into a 401. Everywhere else the token
 * is read as usual by {@link DefaultBearerTokenResolver}.
 */
class PublicEndpointsBearerTokenResolver implements BearerTokenResolver {

    private final RequestMatcher publicEndpoints;
    private final BearerTokenResolver delegate = new DefaultBearerTokenResolver();

    PublicEndpointsBearerTokenResolver(RequestMatcher publicEndpoints) {
        this.publicEndpoints = publicEndpoints;
    }

    @Override
    public String resolve(HttpServletRequest request) {
        return publicEndpoints.matches(request) ? null : delegate.resolve(request);
    }
}
