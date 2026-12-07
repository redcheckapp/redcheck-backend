package com.redcheck.backend.service;

import com.redcheck.backend.dto.request.McpTokenRequestDTO;
import com.redcheck.backend.dto.response.McpTokenCreatedResponseDTO;
import com.redcheck.backend.dto.response.McpTokenCurrentResponseDTO;
import com.redcheck.backend.dto.response.McpTokenResponseDTO;
import com.redcheck.backend.entity.McpToken;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.McpTokenNotFoundException;
import com.redcheck.backend.exception.McpTokenNotOwnedException;
import com.redcheck.backend.repository.McpTokenRepository;
import com.redcheck.backend.security.McpTokenAuthentication;
import com.redcheck.backend.security.McpTokenAuthenticator;
import com.redcheck.backend.util.DemoAccountUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Tokens for redcheck-mcp: longer-lived than the web JWT, revocable one by
 * one, and limited by SecurityConfig to what an agent needs. Demo accounts get
 * short-lived ones, since everybody shares them.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpTokenService implements McpTokenAuthenticator {

    static final Duration LIFETIME = Duration.ofDays(90);
    static final Duration DEMO_LIFETIME = Duration.ofHours(24);
    // Same reasoning as UserActivityService: "last used" needs no more
    // precision than this, and most requests then cost no write.
    static final Duration LAST_USED_REFRESH_INTERVAL = Duration.ofHours(1);

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final McpTokenRepository mcpTokenRepository;

    @Transactional
    public McpTokenCreatedResponseDTO createToken(McpTokenRequestDTO requestDTO, User currentUser) {
        String name = validName(requestDTO);
        String rawToken = newRawToken();
        LocalDateTime now = LocalDateTime.now();
        Duration lifetime = DemoAccountUtils.isDemoAccount(currentUser.getEmail()) ? DEMO_LIFETIME : LIFETIME;

        McpToken token = McpToken.builder()
                .name(name)
                .tokenHash(hash(rawToken))
                .createdAt(now)
                .expiresAt(now.plus(lifetime))
                .user(currentUser)
                .build();
        mcpTokenRepository.save(token);

        return McpTokenCreatedResponseDTO.builder()
                .id(token.getId())
                .name(token.getName())
                .token(rawToken)
                .createdAt(token.getCreatedAt())
                .expiresAt(token.getExpiresAt())
                .build();
    }

    // Valid tokens only, most recent first.
    public List<McpTokenResponseDTO> getTokens(User currentUser) {
        return mcpTokenRepository
                .findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                        currentUser.getId(), LocalDateTime.now())
                .stream()
                .map(this::toResponseDTO)
                .toList();
    }

    @Transactional
    public void revokeToken(Long tokenId, User currentUser) {
        McpToken token = mcpTokenRepository.findById(tokenId)
                .orElseThrow(() -> new McpTokenNotFoundException(tokenId));
        if (!token.getUser().getId().equals(currentUser.getId())) {
            throw new McpTokenNotOwnedException();
        }
        revoke(token);
    }

    // The token the request was made with. Revoking it twice is fine.
    @Transactional
    public void revokeCurrentToken(McpTokenAuthentication authentication) {
        mcpTokenRepository.findById(authentication.getTokenId()).ifPresent(this::revoke);
    }

    public McpTokenCurrentResponseDTO getCurrentToken(McpTokenAuthentication authentication) {
        McpToken token = mcpTokenRepository.findById(authentication.getTokenId())
                .orElseThrow(() -> new McpTokenNotFoundException(authentication.getTokenId()));
        return McpTokenCurrentResponseDTO.builder()
                .id(token.getId())
                .name(token.getName())
                .username(authentication.getPrincipal().getActualUsername())
                .demo(authentication.isDemo())
                .expiresAt(token.getExpiresAt())
                .build();
    }

    @Override
    public Optional<McpTokenAuthentication> authenticate(String rawToken) {
        if (rawToken == null || !rawToken.startsWith(TOKEN_PREFIX)) {
            return Optional.empty();
        }
        LocalDateTime now = LocalDateTime.now();
        Optional<McpToken> found = mcpTokenRepository.findByTokenHash(hash(rawToken))
                .filter(token -> token.isValidAt(now));
        if (found.isEmpty()) {
            return Optional.empty();
        }

        McpToken token = found.get();
        touch(token, now);
        User user = token.getUser();
        return Optional.of(new McpTokenAuthentication(
                user, token.getId(), DemoAccountUtils.isDemoAccount(user.getEmail())));
    }

    // --- Auxiliary methods ---

    private void touch(McpToken token, LocalDateTime now) {
        if (token.getLastUsedAt() != null
                && token.getLastUsedAt().isAfter(now.minus(LAST_USED_REFRESH_INTERVAL))) {
            return;
        }
        // Never let bookkeeping fail the actual request.
        try {
            mcpTokenRepository.updateLastUsedAt(token.getId(), now);
        } catch (Exception e) {
            log.warn("Failed to update lastUsedAt for MCP token {}", token.getId(), e);
        }
    }

    private void revoke(McpToken token) {
        if (token.getRevokedAt() == null) {
            token.setRevokedAt(LocalDateTime.now());
            mcpTokenRepository.save(token);
        }
    }

    // The controller's @Valid already rejects these with a 400; this keeps
    // the rule in the service for any caller that skips it.
    private String validName(McpTokenRequestDTO requestDTO) {
        String name = requestDTO == null ? null : requestDTO.name();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (name.length() > McpToken.MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Name must not exceed " + McpToken.MAX_NAME_LENGTH + " characters");
        }
        return name.strip();
    }

    static String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // Every JVM must ship SHA-256.
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private McpTokenResponseDTO toResponseDTO(McpToken token) {
        return McpTokenResponseDTO.builder()
                .id(token.getId())
                .name(token.getName())
                .createdAt(token.getCreatedAt())
                .lastUsedAt(token.getLastUsedAt())
                .expiresAt(token.getExpiresAt())
                .build();
    }
}
