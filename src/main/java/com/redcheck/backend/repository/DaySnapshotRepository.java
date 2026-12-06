package com.redcheck.backend.repository;

import com.redcheck.backend.entity.DaySnapshot;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// Deliberately a plain Repository, not JpaRepository: it only exposes
// lookups and insert. No delete, no update, no bulk query, so nothing in
// the app can change or remove a snapshot (see DaySnapshot).
public interface DaySnapshotRepository extends Repository<DaySnapshot, Long> {

    DaySnapshot save(DaySnapshot snapshot);

    Optional<DaySnapshot> findByUser_IdAndSnapshotDate(Long userId, LocalDate snapshotDate);

    boolean existsByUser_IdAndSnapshotDate(Long userId, LocalDate snapshotDate);

    @Query("SELECT d.snapshotDate FROM DaySnapshot d WHERE d.user.id = :userId")
    List<LocalDate> findSnapshotDatesByUserId(@Param("userId") Long userId);

    @Query("SELECT MIN(d.snapshotDate) FROM DaySnapshot d WHERE d.user.id = :userId")
    LocalDate findFirstDateByUserId(@Param("userId") Long userId);

    @Query("SELECT MAX(d.snapshotDate) FROM DaySnapshot d WHERE d.user.id = :userId")
    LocalDate findLastDateByUserId(@Param("userId") Long userId);
}
