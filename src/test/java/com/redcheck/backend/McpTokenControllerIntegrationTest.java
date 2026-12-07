package com.redcheck.backend;

import com.redcheck.backend.controller.McpTokenController;
import com.redcheck.backend.dto.request.McpTokenRequestDTO;
import com.redcheck.backend.dto.response.McpTokenCreatedResponseDTO;
import com.redcheck.backend.dto.response.McpTokenCurrentResponseDTO;
import com.redcheck.backend.dto.response.McpTokenResponseDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.exception.McpTokenNotOwnedException;
import com.redcheck.backend.security.JwtService;
import com.redcheck.backend.security.McpTokenAuthentication;
import com.redcheck.backend.security.SecurityConfig;
import com.redcheck.backend.service.AdminAccessService;
import com.redcheck.backend.service.McpTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Imports the real SecurityConfig, like AdminControllerIntegrationTest: which
// paths an MCP token may reach, and the demo read-only rule, live there.
@WebMvcTest(McpTokenController.class)
@Import(SecurityConfig.class)
@DisplayName("Integration Tests - McpTokenController")
class McpTokenControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private McpTokenService mcpTokenService;

    @MockitoBean
    private AdminAccessService adminAccessService;

    @MockitoBean
    private AuthenticationProvider authenticationProvider;

    @MockitoBean
    private JwtService jwtService;

    private User user;
    private User demo;
    private UsernamePasswordAuthenticationToken webAuth;
    private UsernamePasswordAuthenticationToken demoWebAuth;
    private McpTokenAuthentication mcpAuth;
    private McpTokenAuthentication demoMcpAuth;

    private static UsernamePasswordAuthenticationToken webAuthFor(User user) {
        return new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @BeforeEach
    void setUp() {
        user = User.builder().username("user").email("user@redcheck.com").build();
        user.setId(1L);
        demo = User.builder().username("demo").email("demo-en@redcheck.com").build();
        demo.setId(2L);

        webAuth = webAuthFor(user);
        demoWebAuth = webAuthFor(demo);
        mcpAuth = new McpTokenAuthentication(user, 10L, false);
        demoMcpAuth = new McpTokenAuthentication(demo, 11L, true);

        // Matched by email: User's equals() makes every User equal.
        when(adminAccessService.isAdmin(argThat(u -> u != null && "user@redcheck.com".equals(u.getEmail()))))
                .thenReturn(true);
    }

    private String body(String name) {
        return objectMapper.writeValueAsString(new McpTokenRequestDTO(name));
    }

    @Nested
    @DisplayName("Endpoints with the web JWT")
    class WebTests {

        @Test
        @DisplayName("POST creates a token and returns it once, with 201")
        void create_ReturnsTokenOnce() throws Exception {
            LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
            when(mcpTokenService.createToken(any(), any())).thenReturn(McpTokenCreatedResponseDTO.builder()
                    .id(10L).name("Claude").token("rcm_secret").createdAt(now).expiresAt(now.plusDays(90)).build());

            mockMvc.perform(post("/mcp-tokens").with(authentication(webAuth))
                            .contentType(MediaType.APPLICATION_JSON).content(body("Claude")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(10))
                    .andExpect(jsonPath("$.token").value("rcm_secret"))
                    .andExpect(jsonPath("$.expiresAt").exists());
        }

        @Test
        @DisplayName("POST with a blank name is a 400 with fieldErrors")
        void create_BlankName_Returns400() throws Exception {
            mockMvc.perform(post("/mcp-tokens").with(authentication(webAuth))
                            .contentType(MediaType.APPLICATION_JSON).content(body("")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));

            verify(mcpTokenService, never()).createToken(any(), any());
        }

        @Test
        @DisplayName("GET lists tokens without the token itself")
        void getAll_ListsWithoutToken() throws Exception {
            when(mcpTokenService.getTokens(any())).thenReturn(List.of(McpTokenResponseDTO.builder()
                    .id(10L).name("Claude").createdAt(LocalDateTime.of(2026, 12, 1, 9, 0))
                    .expiresAt(LocalDateTime.of(2027, 3, 1, 9, 0)).build()));

            mockMvc.perform(get("/mcp-tokens").with(authentication(webAuth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value("Claude"))
                    .andExpect(jsonPath("$[0]", not(hasKey("token"))))
                    .andExpect(jsonPath("$[0]", not(hasKey("tokenHash"))));
        }

        @Test
        @DisplayName("DELETE revokes with 204")
        void revoke_Returns204() throws Exception {
            mockMvc.perform(delete("/mcp-tokens/10").with(authentication(webAuth)))
                    .andExpect(status().isNoContent());

            verify(mcpTokenService).revokeToken(10L, user);
        }

        @Test
        @DisplayName("DELETE of another user's token is a plain 404")
        void revoke_NotOwned_Returns404() throws Exception {
            doThrow(new McpTokenNotOwnedException()).when(mcpTokenService).revokeToken(anyLong(), any());

            mockMvc.perform(delete("/mcp-tokens/99").with(authentication(webAuth)))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("MCP token not found"));
        }

        @Test
        @DisplayName("/current is only for MCP tokens")
        void current_WithWebJwt_IsForbidden() throws Exception {
            mockMvc.perform(get("/mcp-tokens/current").with(authentication(webAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/mcp-tokens/current").with(authentication(webAuth)))
                    .andExpect(status().isForbidden());

            verify(mcpTokenService, never()).getCurrentToken(any());
            verify(mcpTokenService, never()).revokeCurrentToken(any());
        }

        @Test
        @DisplayName("Anonymous requests are rejected")
        void anonymous_IsRejected() throws Exception {
            mockMvc.perform(get("/mcp-tokens")).andExpect(status().isForbidden());
            mockMvc.perform(get("/mcp-tokens/current")).andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Requests with an MCP token")
    class McpTests {

        @Test
        @DisplayName("GET /current describes the token")
        void current_ReturnsToken() throws Exception {
            when(mcpTokenService.getCurrentToken(any())).thenReturn(McpTokenCurrentResponseDTO.builder()
                    .id(10L).name("Claude").username("user").demo(false)
                    .expiresAt(LocalDateTime.of(2027, 3, 1, 9, 0)).build());

            mockMvc.perform(get("/mcp-tokens/current").with(authentication(mcpAuth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(10))
                    .andExpect(jsonPath("$.username").value("user"))
                    .andExpect(jsonPath("$.demo").value(false));
        }

        @Test
        @DisplayName("DELETE /current revokes the token itself")
        void revokeCurrent_Returns204() throws Exception {
            mockMvc.perform(delete("/mcp-tokens/current").with(authentication(mcpAuth)))
                    .andExpect(status().isNoContent());

            verify(mcpTokenService).revokeCurrentToken(mcpAuth);
        }

        @Test
        @DisplayName("Can't mint, list or revoke other tokens")
        void otherMcpTokenEndpoints_AreForbidden() throws Exception {
            mockMvc.perform(post("/mcp-tokens").with(authentication(mcpAuth))
                            .contentType(MediaType.APPLICATION_JSON).content(body("More")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/mcp-tokens").with(authentication(mcpAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/mcp-tokens/10").with(authentication(mcpAuth)))
                    .andExpect(status().isForbidden());

            verify(mcpTokenService, never()).createToken(any(), any());
            verify(mcpTokenService, never()).getTokens(any());
            verify(mcpTokenService, never()).revokeToken(anyLong(), any());
        }

        @Test
        @DisplayName("Can't reach the account or the developer dashboard, even as an admin")
        void accountAndAdmin_AreForbidden() throws Exception {
            mockMvc.perform(get("/users/profile").with(authentication(mcpAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/users/me/password").with(authentication(mcpAuth))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/users/me").with(authentication(mcpAuth)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/admin/feedback").with(authentication(mcpAuth)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("A demo account's MCP token can't write: 403 ProblemDetail")
        void demoToken_Write_IsForbidden() throws Exception {
            mockMvc.perform(post("/notes").with(authentication(demoMcpAuth))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.detail").value("Demo accounts are read-only through MCP"));
            mockMvc.perform(put("/notes/1").with(authentication(demoMcpAuth))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"x\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/subjects/1").with(authentication(demoMcpAuth)))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("A demo account's MCP token can read and revoke itself")
        void demoToken_ReadAndRevokeItself_AreAllowed() throws Exception {
            when(mcpTokenService.getCurrentToken(any())).thenReturn(McpTokenCurrentResponseDTO.builder()
                    .id(11L).name("Claude").username("demo").demo(true)
                    .expiresAt(LocalDateTime.of(2026, 12, 8, 9, 0)).build());

            mockMvc.perform(get("/mcp-tokens/current").with(authentication(demoMcpAuth)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.demo").value(true));
            mockMvc.perform(delete("/mcp-tokens/current").with(authentication(demoMcpAuth)))
                    .andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("A demo account's web JWT can still write")
        void demoWebJwt_Write_IsAllowed() throws Exception {
            when(mcpTokenService.createToken(any(), any())).thenReturn(McpTokenCreatedResponseDTO.builder()
                    .id(12L).name("Claude").token("rcm_demo").build());

            mockMvc.perform(post("/mcp-tokens").with(authentication(demoWebAuth))
                            .contentType(MediaType.APPLICATION_JSON).content(body("Claude")))
                    .andExpect(status().isCreated());
        }
    }

    @Nested
    @DisplayName("JwtAuthenticationFilter")
    class FilterTests {

        @Test
        @DisplayName("An rcm_ bearer authenticates as an MCP token")
        void mcpBearer_AuthenticatesAsMcpToken() throws Exception {
            when(mcpTokenService.authenticate("rcm_valid")).thenReturn(Optional.of(mcpAuth));
            when(mcpTokenService.getCurrentToken(any())).thenReturn(McpTokenCurrentResponseDTO.builder()
                    .id(10L).name("Claude").username("user").build());

            mockMvc.perform(get("/mcp-tokens/current").header("Authorization", "Bearer rcm_valid"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(10));

            verify(jwtService, never()).extractUsername(any());
        }

        @Test
        @DisplayName("An rcm_ bearer can't reach what MCP tokens are closed out of")
        void mcpBearer_IsLimited() throws Exception {
            when(mcpTokenService.authenticate("rcm_valid")).thenReturn(Optional.of(mcpAuth));

            mockMvc.perform(get("/mcp-tokens").header("Authorization", "Bearer rcm_valid"))
                    .andExpect(status().isForbidden());
            verify(mcpTokenService, never()).getTokens(any());
        }

        @Test
        @DisplayName("An invalid rcm_ bearer leaves the request unauthenticated")
        void invalidMcpBearer_IsRejected() throws Exception {
            when(mcpTokenService.authenticate("rcm_revoked")).thenReturn(Optional.empty());

            mockMvc.perform(get("/mcp-tokens/current").header("Authorization", "Bearer rcm_revoked"))
                    .andExpect(status().isForbidden());
            verify(mcpTokenService, never()).getCurrentToken(any());
        }

        @Test
        @DisplayName("A JWT bearer still goes through JwtService")
        void jwtBearer_UsesJwtService() throws Exception {
            when(jwtService.extractUsername("eyJ.jwt")).thenReturn(null);

            mockMvc.perform(get("/mcp-tokens").header("Authorization", "Bearer eyJ.jwt"))
                    .andExpect(status().isForbidden());

            verify(jwtService).extractUsername("eyJ.jwt");
            verify(mcpTokenService, never()).authenticate(any());
        }
    }
}
