package com.redcheck.backend.service;

import com.redcheck.backend.repository.McpTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

// Daily sweep, like PasswordResetTokenCleanupSchedulerService. Dead tokens are
// kept a week first, so "revoked yesterday" can still be looked into.
@Slf4j
@Service
@RequiredArgsConstructor
public class McpTokenCleanupSchedulerService {

    static final Duration RETENTION = Duration.ofDays(7);

    private final McpTokenRepository mcpTokenRepository;

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void cleanupDeadTokens() {
        int deleted = mcpTokenRepository.deleteExpiredOrRevokedBefore(LocalDateTime.now().minus(RETENTION));
        log.info("Deleted {} expired or revoked MCP tokens.", deleted);
    }
}
