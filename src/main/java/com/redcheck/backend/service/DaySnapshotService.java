package com.redcheck.backend.service;

import com.redcheck.backend.dto.response.DayHistoryBoundsResponseDTO;
import com.redcheck.backend.dto.response.DayHistoryResponseDTO;
import com.redcheck.backend.dto.response.DaySnapshotPayload;
import com.redcheck.backend.entity.DaySnapshot;
import com.redcheck.backend.entity.Subject;
import com.redcheck.backend.entity.Task;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.repository.DaySnapshotRepository;
import com.redcheck.backend.repository.SubjectRepository;
import com.redcheck.backend.repository.TaskRepository;
import com.redcheck.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

// Stores and serves day snapshots (see DaySnapshot and DaySnapshotBuilder).
// Only ever inserts: a (user, date) that already has a snapshot is skipped,
// never overwritten, whether it is live or reconstructed. Not @Transactional
// on purpose: each save is its own transaction, so a duplicate caught by the
// unique constraint (two runs racing) only skips that one day.
@Slf4j
@Service
@RequiredArgsConstructor
public class DaySnapshotService {

    private final DaySnapshotRepository daySnapshotRepository;
    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final TaskRepository taskRepository;
    private final ObjectMapper objectMapper;

    public DayHistoryBoundsResponseDTO getBounds(User currentUser) {
        return new DayHistoryBoundsResponseDTO(
                daySnapshotRepository.findFirstDateByUserId(currentUser.getId()),
                daySnapshotRepository.findLastDateByUserId(currentUser.getId()));
    }

    // Looked up by date and the current user, so another user's snapshot is
    // never reachable.
    public Optional<DayHistoryResponseDTO> getDay(User currentUser, LocalDate date) {
        return daySnapshotRepository.findByUser_IdAndSnapshotDate(currentUser.getId(), date)
                .map(this::toResponseDTO);
    }

    // Nightly: stores `date` (the day that just ended) as LIVE for every user
    // with at least one task. One failing user is logged and skipped.
    public void captureLive(LocalDate date) {
        for (User user : userRepository.findAll()) {
            try {
                captureLiveFor(user, date);
            } catch (Exception e) {
                log.error("Could not capture the {} snapshot for user {}", date, user.getId(), e);
            }
        }
    }

    // Startup and after each nightly run: every day from the user's first
    // task up to `upTo` without a snapshot gets a RECONSTRUCTED one, empty
    // days included. On the first deployment this is the whole backfill.
    public void catchUp(LocalDate upTo) {
        for (User user : userRepository.findAll()) {
            try {
                catchUpFor(user, upTo);
            } catch (Exception e) {
                log.error("Could not catch up snapshots for user {}", user.getId(), e);
            }
        }
    }

    private void captureLiveFor(User user, LocalDate date) {
        List<Task> tasks = taskRepository.findAllWithSubjectByUserId(user.getId());
        if (tasks.isEmpty() || daySnapshotRepository.existsByUser_IdAndSnapshotDate(user.getId(), date)) {
            return;
        }
        List<Subject> subjects = subjectRepository.findAllByUser(user);
        insert(user, date, DaySnapshot.Source.LIVE, DaySnapshotBuilder.build(date, subjects, tasks, true));
    }

    private void catchUpFor(User user, LocalDate upTo) {
        // Loaded once per user, not once per day.
        List<Task> tasks = taskRepository.findAllWithSubjectByUserId(user.getId());
        LocalDate firstDay = tasks.stream()
                .map(Task::getAssignedDate)
                .filter(Objects::nonNull)
                .min(LocalDateTime::compareTo)
                .map(LocalDateTime::toLocalDate)
                .orElse(null);
        if (firstDay == null || firstDay.isAfter(upTo)) {
            return;
        }

        Set<LocalDate> existing = new HashSet<>(daySnapshotRepository.findSnapshotDatesByUserId(user.getId()));
        List<Subject> subjects = null;
        for (LocalDate day = firstDay; !day.isAfter(upTo); day = day.plusDays(1)) {
            if (existing.contains(day)) {
                continue;
            }
            if (subjects == null) {
                subjects = subjectRepository.findAllByUser(user);
            }
            insert(user, day, DaySnapshot.Source.RECONSTRUCTED, DaySnapshotBuilder.build(day, subjects, tasks, false));
        }
    }

    private void insert(User user, LocalDate date, DaySnapshot.Source source, DaySnapshotPayload payload) {
        DaySnapshot snapshot = DaySnapshot.builder()
                .user(user)
                .snapshotDate(date)
                .source(source)
                .capturedAt(LocalDateTime.now())
                .schemaVersion(DaySnapshot.SCHEMA_VERSION)
                .payload(objectMapper.writeValueAsString(payload))
                .build();
        try {
            daySnapshotRepository.save(snapshot);
        } catch (DataIntegrityViolationException e) {
            // Another run stored this day first: keep that one.
            log.info("Snapshot for user {} on {} already exists, kept as is", user.getId(), date);
        }
    }

    private DayHistoryResponseDTO toResponseDTO(DaySnapshot snapshot) {
        DaySnapshotPayload payload = objectMapper.readValue(snapshot.getPayload(), DaySnapshotPayload.class);
        return DayHistoryResponseDTO.builder()
                .date(snapshot.getSnapshotDate())
                .source(snapshot.getSource())
                .capturedAt(snapshot.getCapturedAt())
                .summary(payload.summary())
                .subjects(payload.subjects())
                .build();
    }
}
