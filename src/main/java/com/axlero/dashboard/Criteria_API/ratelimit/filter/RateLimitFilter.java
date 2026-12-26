package com.axlero.dashboard.Criteria_API.ratelimit.filter;

import com.axlero.dashboard.Criteria_API.authentication.security.CustomUserDetails;
import com.axlero.dashboard.Criteria_API.ratelimit.service.RateLimiter;
import com.axlero.dashboard.Criteria_API.ratelimit.util.ClientIpResolver;
import com.axlero.dashboard.Criteria_API.security.handler.SecurityErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String name, int capacity, Duration period, boolean perUser) {}

    private static final Rule LOGIN = new Rule("login", 10, Duration.ofMinutes(1), false);
    private static final Rule REGISTER = new Rule("register", 5, Duration.ofMinutes(1), false);
    private static final Rule REFRESH = new Rule("refresh", 10, Duration.ofMinutes(1), false);
    // Stage 2. unlock sends mail, so it is tight (5 per 15 minutes per IP; the service adds 3 per 15 minutes per address).
    private static final Rule UNLOCK = new Rule("unlock", 5, Duration.ofMinutes(15), false);
    private static final Rule RESET_PASSWORD = new Rule("reset-password", 10, Duration.ofMinutes(15), false);
    private static final Rule METRICS_QUERY = new Rule("metrics-query", 60, Duration.ofMinutes(1), true);
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final RateLimiter rateLimiter;
    private final ClientIpResolver clientIpResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Rule rule = resolve(request);
        if (rule != null) {
            RateLimiter.Decision decision = rateLimiter.tryConsume(
                    rule.name() + ":" + clientKey(request, rule), rule.capacity(), rule.period());
            if (!decision.allowed()) {
                response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
                SecurityErrorWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS,
                        "Too many requests. Try again later");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private Rule resolve(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) return null;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return switch (path) {
            case "/api/v1/auth/login" -> LOGIN;
            case "/api/v1/auth/register" -> REGISTER;
            case "/api/v1/auth/refresh" -> REFRESH;
            case "/api/v1/auth/unlock" -> UNLOCK;
            case "/api/v1/auth/reset-password" -> RESET_PASSWORD;
            default -> MATCHER.match("/api/v1/workspaces/*/metrics/query", path) ? METRICS_QUERY : null;
        };
    }

    private String clientKey(HttpServletRequest request, Rule rule) {
        if (rule.perUser()) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof CustomUserDetails user) {
                return "user:" + user.getId();
            }
        }
        return "ip:" + clientIpResolver.resolve(request);
    }
}