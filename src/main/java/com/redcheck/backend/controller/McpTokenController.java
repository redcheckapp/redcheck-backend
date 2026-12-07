package com.redcheck.backend.controller;

import com.redcheck.backend.dto.request.McpTokenRequestDTO;
import com.redcheck.backend.dto.response.McpTokenCreatedResponseDTO;
import com.redcheck.backend.dto.response.McpTokenCurrentResponseDTO;
import com.redcheck.backend.dto.response.McpTokenResponseDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.security.McpTokenAuthentication;
import com.redcheck.backend.service.McpTokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Who can call what (web JWT vs. MCP token) is decided in SecurityConfig. The
// instanceof checks on /current only repeat it for a caller that gets here
// some other way.
@RestController
@RequestMapping("/mcp-tokens")
@RequiredArgsConstructor
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class McpTokenController {

    private final McpTokenService mcpTokenService;

    @PostMapping
    public ResponseEntity<McpTokenCreatedResponseDTO> create(
            @Valid @RequestBody McpTokenRequestDTO requestDTO,
            @AuthenticationPrincipal User currentUser) {

        McpTokenCreatedResponseDTO response = mcpTokenService.createToken(requestDTO, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<McpTokenResponseDTO>> getAll(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(mcpTokenService.getTokens(currentUser));
    }

    @DeleteMapping("/{tokenId}")
    public ResponseEntity<Void> revoke(
            @PathVariable Long tokenId,
            @AuthenticationPrincipal User currentUser) {

        mcpTokenService.revokeToken(tokenId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/current")
    public ResponseEntity<McpTokenCurrentResponseDTO> getCurrent(Authentication authentication) {
        if (!(authentication instanceof McpTokenAuthentication mcpAuthentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(mcpTokenService.getCurrentToken(mcpAuthentication));
    }

    @DeleteMapping("/current")
    public ResponseEntity<Void> revokeCurrent(Authentication authentication) {
        if (!(authentication instanceof McpTokenAuthentication mcpAuthentication)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        mcpTokenService.revokeCurrentToken(mcpAuthentication);
        return ResponseEntity.noContent().build();
    }
}
