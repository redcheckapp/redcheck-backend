package com.redcheck.backend;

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
import com.redcheck.backend.service.McpTokenCleanupSchedulerService;
import com.redcheck.backend.service.McpTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unitary Tests - McpTokenService")
class McpTokenServiceTest {

    @Mock
    private McpTokenRepository mcpTokenRepository;

    @InjectMocks
    private McpTokenService mcpTokenService;

    private User user;
    private User other;
    private User demo;

    @BeforeEach
    void setUp() {
        user = User.builder().username("user").email("user@redcheck.com").build();
        user.setId(1L);
        other = User.builder().username("other").email("other@redcheck.com").build();
        other.setId(2L);
        demo = User.builder().username("demo").email("demo-en@redcheck.com").build();
        demo.setId(3L);
    }

    private static String sha256(String value) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private McpToken token(Long id, User owner) {
        LocalDateTime now = LocalDateTime.now();
        return McpToken.builder()
                .id(id)
                .name("Claude")
                .tokenHash("hash-" + id)
                .createdAt(now.minusDays(1))
                .expiresAt(now.plusDays(89))
                .user(owner)
                .build();
    }

    private McpToken savedToken() {
        ArgumentCaptor<McpToken> captor = ArgumentCaptor.forClass(McpToken.class);
        verify(mcpTokenRepository).save(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("createToken")
    class CreateTests {

        @Test
        @DisplayName("Returns an rcm_ token once and stores only its SHA-256 hash")
        void createToken_StoresOnlyTheHash() throws Exception {
            McpTokenCreatedResponseDTO response =
                    mcpTokenService.createToken(new McpTokenRequestDTO("Claude"), user);

            assertTrue(response.token().matches("rcm_[A-Za-z0-9_-]{43}"), response.token());
            McpToken saved = savedToken();
            assertEquals(sha256(response.token()), saved.getTokenHash());
            assertNotEquals(response.token(), saved.getTokenHash());
            assertEquals("Claude", saved.getName());
            assertSame(user, saved.getUser());
            assertNull(saved.getRevokedAt());
        }

        @Test
        @DisplayName("Two tokens are never the same")
        void createToken_IsRandom() {
            String first = mcpTokenService.createToken(new McpTokenRequestDTO("A"), user).token();
            String second = mcpTokenService.createToken(new McpTokenRequestDTO("B"), user).token();
            assertNotEquals(first, second);
        }

        @Test
        @DisplayName("Lasts 90 days for a regular account")
        void createToken_RegularAccount_Lasts90Days() {
            McpTokenCreatedResponseDTO response =
                    mcpTokenService.createToken(new McpTokenRequestDTO("Claude"), user);
            assertEquals(Duration.ofDays(90), Duration.between(response.createdAt(), response.expiresAt()));
        }

        @Test
        @DisplayName("Lasts 24 hours for a demo account")
        void createToken_DemoAccount_Lasts24Hours() {
            McpTokenCreatedResponseDTO response =
                    mcpTokenService.createToken(new McpTokenRequestDTO("Claude"), demo);
            assertEquals(Duration.ofHours(24), Duration.between(response.createdAt(), response.expiresAt()));
        }

        @Test
        @DisplayName("Rejects a blank or too long name")
        void createToken_InvalidName_Throws() {
            assertThrows(IllegalArgumentException.class,
                    () -> mcpTokenService.createToken(new McpTokenRequestDTO(" "), user));
            assertThrows(IllegalArgumentException.class,
                    () -> mcpTokenService.createToken(new McpTokenRequestDTO("x".repeat(101)), user));
            verify(mcpTokenRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("authenticate")
    class AuthenticateTests {

        @Test
        @DisplayName("A valid token authenticates its user with MCP_TOKEN")
        void authenticate_ValidToken_ReturnsAuthentication() throws Exception {
            McpToken token = token(10L, user);
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_abc"))).thenReturn(Optional.of(token));

            McpTokenAuthentication auth = mcpTokenService.authenticate("rcm_abc").orElseThrow();

            assertSame(user, auth.getPrincipal());
            assertEquals(10L, auth.getTokenId());
            assertFalse(auth.isDemo());
            assertTrue(auth.isAuthenticated());
            assertTrue(auth.getAuthorities().stream()
                    .anyMatch(a -> McpTokenAuthentication.AUTHORITY.equals(a.getAuthority())));
        }

        @Test
        @DisplayName("A demo account's token is marked as demo")
        void authenticate_DemoToken_IsDemo() throws Exception {
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_demo"))).thenReturn(Optional.of(token(11L, demo)));
            assertTrue(mcpTokenService.authenticate("rcm_demo").orElseThrow().isDemo());
        }

        @Test
        @DisplayName("Unknown, revoked and expired tokens don't authenticate")
        void authenticate_InvalidTokens_ReturnEmpty() throws Exception {
            McpToken revoked = token(12L, user);
            revoked.setRevokedAt(LocalDateTime.now().minusMinutes(1));
            McpToken expired = token(13L, user);
            expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_unknown"))).thenReturn(Optional.empty());
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_revoked"))).thenReturn(Optional.of(revoked));
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_expired"))).thenReturn(Optional.of(expired));

            assertTrue(mcpTokenService.authenticate("rcm_unknown").isEmpty());
            assertTrue(mcpTokenService.authenticate("rcm_revoked").isEmpty());
            assertTrue(mcpTokenService.authenticate("rcm_expired").isEmpty());
            verify(mcpTokenRepository, never()).updateLastUsedAt(anyLong(), any());
        }

        @Test
        @DisplayName("Something that isn't an rcm_ token is not looked up")
        void authenticate_NotAnMcpToken_ReturnsEmpty() {
            assertTrue(mcpTokenService.authenticate("eyJhbGciOiJIUzI1NiJ9.x.y").isEmpty());
            assertTrue(mcpTokenService.authenticate(null).isEmpty());
            verifyNoInteractions(mcpTokenRepository);
        }

        @Test
        @DisplayName("lastUsedAt is written when unset or older than an hour")
        void authenticate_StaleLastUsedAt_IsUpdated() throws Exception {
            McpToken neverUsed = token(14L, user);
            McpToken usedLongAgo = token(15L, user);
            usedLongAgo.setLastUsedAt(LocalDateTime.now().minusHours(2));
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_never"))).thenReturn(Optional.of(neverUsed));
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_old"))).thenReturn(Optional.of(usedLongAgo));

            mcpTokenService.authenticate("rcm_never");
            mcpTokenService.authenticate("rcm_old");

            verify(mcpTokenRepository).updateLastUsedAt(eq(14L), any());
            verify(mcpTokenRepository).updateLastUsedAt(eq(15L), any());
        }

        @Test
        @DisplayName("lastUsedAt is not written again within the hour")
        void authenticate_RecentLastUsedAt_IsNotUpdated() throws Exception {
            McpToken recent = token(16L, user);
            recent.setLastUsedAt(LocalDateTime.now().minusMinutes(10));
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_recent"))).thenReturn(Optional.of(recent));

            assertTrue(mcpTokenService.authenticate("rcm_recent").isPresent());
            verify(mcpTokenRepository, never()).updateLastUsedAt(anyLong(), any());
        }

        @Test
        @DisplayName("A failed lastUsedAt write doesn't fail the request")
        void authenticate_LastUsedAtWriteFails_StillAuthenticates() throws Exception {
            when(mcpTokenRepository.findByTokenHash(sha256("rcm_x"))).thenReturn(Optional.of(token(17L, user)));
            when(mcpTokenRepository.updateLastUsedAt(eq(17L), any())).thenThrow(new RuntimeException("db down"));

            assertTrue(mcpTokenService.authenticate("rcm_x").isPresent());
        }
    }

    @Nested
    @DisplayName("getTokens, revoke and current")
    class ManageTests {

        @Test
        @DisplayName("Lists the user's valid tokens without the token or its hash")
        void getTokens_ReturnsValidTokens() {
            when(mcpTokenRepository.findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                    eq(1L), any())).thenReturn(List.of(token(20L, user)));

            List<McpTokenResponseDTO> tokens = mcpTokenService.getTokens(user);

            assertEquals(1, tokens.size());
            assertEquals(20L, tokens.get(0).id());
            assertEquals("Claude", tokens.get(0).name());
        }

        @Test
        @DisplayName("Revoking sets revokedAt")
        void revokeToken_Owner_SetsRevokedAt() {
            when(mcpTokenRepository.findById(21L)).thenReturn(Optional.of(token(21L, user)));

            mcpTokenService.revokeToken(21L, user);

            assertNotNull(savedToken().getRevokedAt());
        }

        @Test
        @DisplayName("Revoking an already revoked token changes nothing")
        void revokeToken_AlreadyRevoked_IsIdempotent() {
            McpToken revoked = token(22L, user);
            LocalDateTime revokedAt = LocalDateTime.now().minusDays(1);
            revoked.setRevokedAt(revokedAt);
            when(mcpTokenRepository.findById(22L)).thenReturn(Optional.of(revoked));

            mcpTokenService.revokeToken(22L, user);

            assertEquals(revokedAt, revoked.getRevokedAt());
            verify(mcpTokenRepository, never()).save(any());
        }

        @Test
        @DisplayName("Another user's token and a missing one are both not found")
        void revokeToken_NotOwnedOrMissing_Throws() {
            when(mcpTokenRepository.findById(23L)).thenReturn(Optional.of(token(23L, other)));
            when(mcpTokenRepository.findById(24L)).thenReturn(Optional.empty());

            assertThrows(McpTokenNotOwnedException.class, () -> mcpTokenService.revokeToken(23L, user));
            assertThrows(McpTokenNotFoundException.class, () -> mcpTokenService.revokeToken(24L, user));
            verify(mcpTokenRepository, never()).save(any());
        }

        @Test
        @DisplayName("A token can revoke itself")
        void revokeCurrentToken_SetsRevokedAt() {
            when(mcpTokenRepository.findById(25L)).thenReturn(Optional.of(token(25L, user)));

            mcpTokenService.revokeCurrentToken(new McpTokenAuthentication(user, 25L, false));

            assertNotNull(savedToken().getRevokedAt());
        }

        @Test
        @DisplayName("current describes the token and its account")
        void getCurrentToken_DescribesToken() {
            McpToken token = token(26L, demo);
            when(mcpTokenRepository.findById(26L)).thenReturn(Optional.of(token));

            McpTokenCurrentResponseDTO current =
                    mcpTokenService.getCurrentToken(new McpTokenAuthentication(demo, 26L, true));

            assertEquals(26L, current.id());
            assertEquals("Claude", current.name());
            assertEquals("demo", current.username());
            assertTrue(current.demo());
            assertEquals(token.getExpiresAt(), current.expiresAt());
        }
    }

    @Test
    @DisplayName("Cleanup deletes tokens dead for more than 7 days")
    void cleanup_DeletesTokensDeadForAWeek() {
        McpTokenCleanupSchedulerService cleanup = new McpTokenCleanupSchedulerService(mcpTokenRepository);
        LocalDateTime before = LocalDateTime.now().minusDays(7);

        cleanup.cleanupDeadTokens();

        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(mcpTokenRepository).deleteExpiredOrRevokedBefore(cutoff.capture());
        assertFalse(cutoff.getValue().isBefore(before));
        assertTrue(cutoff.getValue().isBefore(LocalDateTime.now().minusDays(6)));
    }
}
