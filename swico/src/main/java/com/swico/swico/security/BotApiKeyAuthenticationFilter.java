package com.swico.swico.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication
        .UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority
        .SimpleGrantedAuthority;
import org.springframework.security.core.context
        .SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

public class BotApiKeyAuthenticationFilter
        extends OncePerRequestFilter {

    private final String apiKey;

    public BotApiKeyAuthenticationFilter(String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String providedKey =
                request.getHeader("X-MES-API-Key");

        if (providedKey == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getServletPath();

        boolean allowedEndpoint =
                "GET".equals(request.getMethod())
                && (
                    "/api/v1/production-reports".equals(path)
                    || "/api/v1/production-reports/dashboard"
                        .equals(path)
                );

        if (!allowedEndpoint) {
            response.sendError(
                    HttpServletResponse.SC_FORBIDDEN
            );
            return;
        }

        if (!isValidApiKey(providedKey)) {
            response.sendError(
                    HttpServletResponse.SC_UNAUTHORIZED
            );
            return;
        }

        var authentication =
                new UsernamePasswordAuthenticationToken(
                        "ZALO_BOT",
                        null,
                        List.of(
                            new SimpleGrantedAuthority(
                                "ROLE_MES_BOT"
                            )
                        )
                );

        SecurityContextHolder
                .getContext()
                .setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }

    private boolean isValidApiKey(String providedKey) {

        if (apiKey == null || apiKey.isBlank()) {
            return false;
        }

        return MessageDigest.isEqual(
                apiKey.getBytes(StandardCharsets.UTF_8),
                providedKey.getBytes(StandardCharsets.UTF_8)
        );
    }
}