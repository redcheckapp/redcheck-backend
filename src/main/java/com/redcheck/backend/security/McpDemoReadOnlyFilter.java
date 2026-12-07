package com.redcheck.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Demo accounts are shared by everyone trying the app, so through MCP they
 * may only read: one agent must not be able to wreck the demo data for
 * everybody else. The web app's demo (a JWT) is not affected.
 *
 * Not a bean on purpose: Spring Boot would also register a Filter bean in the
 * servlet chain, before authentication. SecurityConfig adds it right after
 * JwtAuthenticationFilter.
 */
public class McpDemoReadOnlyFilter extends OncePerRequestFilter {

    static final String DETAIL = "Demo accounts are read-only through MCP";

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() instanceof McpTokenAuthentication auth
                && auth.isDemo()
                && !READ_METHODS.contains(request.getMethod())
                && !isRevokeCurrent(request)) {
            writeForbidden(request, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    // A token revoking itself does no harm.
    private static boolean isRevokeCurrent(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return "DELETE".equals(request.getMethod()) && "/mcp-tokens/current".equals(path);
    }

    // Same shape as GlobalExceptionHandler's ProblemDetail bodies. The values
    // are fixed or the request path, JSON-escaped below.
    private static void writeForbidden(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpStatus status = HttpStatus.FORBIDDEN;
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + status.getReasonPhrase()
                + "\",\"status\":" + status.value()
                + ",\"detail\":\"" + DETAIL
                + "\",\"instance\":\"" + jsonEscape(request.getRequestURI()) + "\"}");
    }

    private static String jsonEscape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') {
                escaped.append('\\').append(c);
            } else if (c < 0x20) {
                escaped.append(String.format("\\u%04x", (int) c));
            } else {
                escaped.append(c);
            }
        }
        return escaped.toString();
    }
}
