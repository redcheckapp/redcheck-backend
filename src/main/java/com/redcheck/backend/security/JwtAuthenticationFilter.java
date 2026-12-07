package com.redcheck.backend.security;

import com.redcheck.backend.entity.User;
import com.redcheck.backend.event.UserSeenEvent;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final ApplicationEventPublisher eventPublisher;
    // Through a provider so the @WebMvcTest slices, which load this filter but
    // no services, start without one (see McpTokenAuthenticator).
    private final ObjectProvider<McpTokenAuthenticator> mcpTokenAuthenticator;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        if (request.getServletPath().contains("/auth/")) {
            filterChain.doFilter(request, response);
            return;
        }

        final String authHeader = request.getHeader("Authorization");
        
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        final String jwt = authHeader.substring(7);

        if (jwt.startsWith(McpTokenAuthenticator.TOKEN_PREFIX)) {
            authenticateMcpToken(jwt, request);
            filterChain.doFilter(request, response);
            return;
        }

        final String userEmail = jwtService.extractUsername(jwt);

        if (userEmail != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = this.userDetailsService.loadUserByUsername(userEmail);

            if (jwtService.isTokenValid(jwt, userDetails)) {
                UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities()
                );
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);

                if (userDetails instanceof User user) {
                    eventPublisher.publishEvent(new UserSeenEvent(user));
                }
            }
        }
        
        filterChain.doFilter(request, response);
    }

    // An invalid, revoked or expired MCP token leaves the request
    // unauthenticated, the same as an invalid JWT.
    private void authenticateMcpToken(String token, HttpServletRequest request) {
        McpTokenAuthenticator authenticator = mcpTokenAuthenticator.getIfAvailable();
        if (authenticator == null || SecurityContextHolder.getContext().getAuthentication() != null) {
            return;
        }
        authenticator.authenticate(token).ifPresent(authentication -> {
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            eventPublisher.publishEvent(new UserSeenEvent(authentication.getPrincipal()));
        });
    }
}