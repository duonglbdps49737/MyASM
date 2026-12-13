package poly.asmjav203.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import java.util.stream.Collectors;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Centralized request audit interceptor (Slide 8 / SECURITY-02).
 * Logs URL, HTTP method, authenticated username/roles, UTC timestamp, and allowed/blocked outcome.
 */
@Component
public class LogInterceptor implements HandlerInterceptor {
    private static final Logger logger = LoggerFactory.getLogger(LogInterceptor.class);

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            @NonNull Object handler,
            Exception ex) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean signedIn = authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
        String username = signedIn ? authentication.getName() : "anonymous";
        String roles = signedIn
                ? authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(authority -> authority.startsWith("ROLE_"))
                        .collect(Collectors.joining(","))
                : "GUEST";
        int status = response.getStatus();
        String outcome = (status == HttpServletResponse.SC_UNAUTHORIZED
                        || status == HttpServletResponse.SC_FORBIDDEN)
                ? "BLOCKED"
                : "ALLOWED";
        logger.info(
                "[AUDIT] time={} method={} uri={} user={} roles={} status={} outcome={}",
                Instant.now(),
                request.getMethod(),
                request.getRequestURI(),
                username,
                roles,
                status,
                outcome);
    }
}
