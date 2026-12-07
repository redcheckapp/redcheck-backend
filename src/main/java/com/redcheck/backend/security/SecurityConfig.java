package com.redcheck.backend.security;

import com.redcheck.backend.entity.User;
import com.redcheck.backend.service.AdminAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final AdminAccessService adminAccessService;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .authorizeHttpRequests(auth -> auth
                        // JwtAuthenticationFilter skips /auth/**, so an MCP token is never
                        // authenticated there; the rule says so anyway.
                        .requestMatchers("/auth/**").access((authentication, context) ->
                                new AuthorizationDecision(!isMcpToken(authentication.get())))
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll()
                        // MCP tokens (see McpTokenService): an agent can check and revoke
                        // its own token, but can't mint more, touch the account or reach
                        // the developer dashboard.
                        .requestMatchers(HttpMethod.GET, "/mcp-tokens/current").hasAuthority(McpTokenAuthentication.AUTHORITY)
                        .requestMatchers(HttpMethod.DELETE, "/mcp-tokens/current").hasAuthority(McpTokenAuthentication.AUTHORITY)
                        .requestMatchers("/mcp-tokens/**", "/users/**").access((authentication, context) ->
                                new AuthorizationDecision(isWebUser(authentication.get())))
                        // Developer dashboard: only emails listed in ADMIN_EMAILS.
                        .requestMatchers("/admin/**").access((authentication, context) ->
                                new AuthorizationDecision(
                                        isWebUser(authentication.get())
                                                && authentication.get().getPrincipal() instanceof User user
                                                && adminAccessService.isAdmin(user)))
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new McpDemoReadOnlyFilter(), JwtAuthenticationFilter.class);

        return http.build();
    }

    private static boolean isMcpToken(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> McpTokenAuthentication.AUTHORITY.equals(a.getAuthority()));
    }

    // Signed in through the web app (a JWT), not with an MCP token.
    private static boolean isWebUser(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)
                && !isMcpToken(authentication);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}