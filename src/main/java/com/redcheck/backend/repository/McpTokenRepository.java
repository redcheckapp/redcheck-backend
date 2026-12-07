package com.redcheck.backend.repository;

import com.redcheck.backend.entity.McpToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface McpTokenRepository extends JpaRepository<McpToken, Long> {

    // Runs in the auth filter, outside any transaction: load the user with it.
    @EntityGraph(attributePaths = "user")
    Optional<McpToken> findByTokenHash(String tokenHash);

    List<McpToken> findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId, LocalDateTime now);

    // Its own transaction, so a failure here can't roll back anything else
    // (the caller catches and logs it).
    @Modifying
    @Transactional
    @Query("UPDATE McpToken t SET t.lastUsedAt = :now WHERE t.id = :id")
    int updateLastUsedAt(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("DELETE FROM McpToken t WHERE t.expiresAt < :cutoff OR t.revokedAt < :cutoff")
    int deleteExpiredOrRevokedBefore(@Param("cutoff") LocalDateTime cutoff);
}
