package com.redcheck.backend.security;

import com.redcheck.backend.entity.User;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.ArrayList;
import java.util.List;

/**
 * A request authenticated with an MCP token (rcm_...) instead of the web JWT.
 * The principal is the token's user, as with a JWT, so controllers keep using
 * {@code @AuthenticationPrincipal User}. The extra MCP_TOKEN authority is what
 * SecurityConfig uses to close the paths an agent must not reach.
 */
public class McpTokenAuthentication extends AbstractAuthenticationToken {

    public static final String AUTHORITY = "MCP_TOKEN";

    private final User user;
    private final Long tokenId;
    private final boolean demo;

    public McpTokenAuthentication(User user, Long tokenId, boolean demo) {
        super(authoritiesFor(user));
        this.user = user;
        this.tokenId = tokenId;
        this.demo = demo;
        setAuthenticated(true);
    }

    private static List<GrantedAuthority> authoritiesFor(User user) {
        List<GrantedAuthority> authorities = new ArrayList<>(user.getAuthorities());
        authorities.add(new SimpleGrantedAuthority(AUTHORITY));
        return authorities;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public User getPrincipal() {
        return user;
    }

    public Long getTokenId() {
        return tokenId;
    }

    public boolean isDemo() {
        return demo;
    }
}
