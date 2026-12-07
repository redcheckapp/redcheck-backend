package com.redcheck.backend.security;

import java.util.Optional;

/**
 * Looks up an MCP token for JwtAuthenticationFilter. An interface the filter
 * gets through an ObjectProvider, so the @WebMvcTest slices (which load the
 * filter but not the services) don't need one.
 */
public interface McpTokenAuthenticator {

    String TOKEN_PREFIX = "rcm_";

    /** Empty when the token is unknown, revoked or expired. */
    Optional<McpTokenAuthentication> authenticate(String rawToken);
}
