package com.redcheck.backend;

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
import com.redcheck.backend.service.DaySnapshotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Unitary Tests - DaySnapshotService")
class DaySnapshotServiceTest {

    private static final LocalDate YESTERDAY = LocalDate.of(2026, 12, 5);

    @Mock
    private DaySnapshotRepository daySnapshotRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private TaskRepository taskRepository;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    private DaySnapshotService service;

    private User user;
    private User otherUser;
    private Subject maths;

    @BeforeEach
    void setUp() {
        service = new DaySnapshotService(daySnapshotRepository, userRepository, subjectRepository, taskRepository, objectMapper);

        user = User.builder().username("user").email("user@redcheck.com").build();
        user.setId(1L);
        otherUser = User.builder().username("other").email("other@redcheck.com").build();
        otherUser.setId(2L);

        maths = Subject.builder().id(10L).name("Maths").user(user).build();
    }

    private Task taskCreatedOn(LocalDate day) {
        return Task.builder().id(100L).title("Read").subject(maths).assignedDate(day.atTime(9, 0)).build();
    }

    private List<DaySnapshot> savedSnapshots(int times) {
        ArgumentCaptor<DaySnapshot> captor = ArgumentCaptor.forClass(DaySnapshot.class);
        verify(daySnapshotRepository, times(times)).save(captor.capture());
        return captor.getAllValues();
    }

    @Nested
    @DisplayName("captureLive")
    class CaptureLiveTests {

        @Test
        @DisplayName("Stores the day as LIVE for a user with tasks")
        void storesLiveSnapshot() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.existsByUser_IdAndSnapshotDate(1L, YESTERDAY)).thenReturn(false);
            when(subjectRepository.findAllByUser(any())).thenReturn(List.of(maths));

            service.captureLive(YESTERDAY);

            DaySnapshot saved = savedSnapshots(1).get(0);
            assertEquals(YESTERDAY, saved.getSnapshotDate());
            assertEquals(DaySnapshot.Source.LIVE, saved.getSource());
            assertEquals(DaySnapshot.SCHEMA_VERSION, saved.getSchemaVersion());
            assertSame(user, saved.getUser());
            DaySnapshotPayload payload = objectMapper.readValue(saved.getPayload(), DaySnapshotPayload.class);
            assertEquals(1, payload.summary().total());
        }

        @Test
        @DisplayName("Never overwrites an existing snapshot")
        void existingSnapshot_IsNotOverwritten() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.existsByUser_IdAndSnapshotDate(1L, YESTERDAY)).thenReturn(true);

            service.captureLive(YESTERDAY);

            verify(daySnapshotRepository, never()).save(any());
        }

        @Test
        @DisplayName("Skips users without tasks")
        void userWithoutTasks_IsSkipped() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of());

            service.captureLive(YESTERDAY);

            verify(daySnapshotRepository, never()).save(any());
        }

        @Test
        @DisplayName("One failing user doesn't stop the others")
        void failingUser_DoesNotStopOthers() {
            when(userRepository.findAll()).thenReturn(List.of(user, otherUser));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenThrow(new RuntimeException("boom"));
            when(taskRepository.findAllWithSubjectByUserId(2L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.existsByUser_IdAndSnapshotDate(2L, YESTERDAY)).thenReturn(false);
            when(subjectRepository.findAllByUser(any())).thenReturn(List.of(maths));

            service.captureLive(YESTERDAY);

            assertSame(otherUser, savedSnapshots(1).get(0).getUser());
        }

        @Test
        @DisplayName("A duplicate caught by the unique constraint is skipped, not thrown")
        void duplicateOnSave_IsSwallowed() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.existsByUser_IdAndSnapshotDate(1L, YESTERDAY)).thenReturn(false);
            when(subjectRepository.findAllByUser(any())).thenReturn(List.of(maths));
            when(daySnapshotRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

            assertDoesNotThrow(() -> service.captureLive(YESTERDAY));
        }
    }

    @Nested
    @DisplayName("catchUp")
    class CatchUpTests {

        @Test
        @DisplayName("Fills every missing day from the first task as RECONSTRUCTED, empty days included")
        void fillsMissingDaysAsReconstructed() {
            LocalDate first = YESTERDAY.minusDays(3);
            // Completed on its first day, so the later days are empty.
            Task done = taskCreatedOn(first);
            done.setCompletedDate(first.atTime(18, 0));
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of(done));
            when(daySnapshotRepository.findSnapshotDatesByUserId(1L)).thenReturn(List.of(first.plusDays(1)));
            when(subjectRepository.findAllByUser(any())).thenReturn(List.of(maths));

            service.catchUp(YESTERDAY);

            Map<LocalDate, DaySnapshot> byDate = savedSnapshots(3).stream()
                    .collect(Collectors.toMap(DaySnapshot::getSnapshotDate, Function.identity()));
            assertEquals(List.of(first, first.plusDays(2), YESTERDAY),
                    byDate.keySet().stream().sorted().toList());
            assertTrue(byDate.values().stream().allMatch(s -> s.getSource() == DaySnapshot.Source.RECONSTRUCTED));

            DaySnapshotPayload firstDay = objectMapper.readValue(byDate.get(first).getPayload(), DaySnapshotPayload.class);
            assertEquals(1, firstDay.summary().completed());
            DaySnapshotPayload emptyDay = objectMapper.readValue(byDate.get(YESTERDAY).getPayload(), DaySnapshotPayload.class);
            assertEquals(0, emptyDay.summary().total());
            assertTrue(emptyDay.subjects().isEmpty());
        }

        @Test
        @DisplayName("Does nothing when every day already has a snapshot")
        void nothingMissing_SavesNothing() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.findSnapshotDatesByUserId(1L)).thenReturn(List.of(YESTERDAY));

            service.catchUp(YESTERDAY);

            verify(daySnapshotRepository, never()).save(any());
        }

        @Test
        @DisplayName("Skips users without tasks")
        void userWithoutTasks_IsSkipped() {
            when(userRepository.findAll()).thenReturn(List.of(user));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenReturn(List.of());

            service.catchUp(YESTERDAY);

            verify(daySnapshotRepository, never()).save(any());
            verify(daySnapshotRepository, never()).findSnapshotDatesByUserId(anyLong());
        }

        @Test
        @DisplayName("One failing user doesn't stop the others")
        void failingUser_DoesNotStopOthers() {
            when(userRepository.findAll()).thenReturn(List.of(user, otherUser));
            when(taskRepository.findAllWithSubjectByUserId(1L)).thenThrow(new RuntimeException("boom"));
            when(taskRepository.findAllWithSubjectByUserId(2L)).thenReturn(List.of(taskCreatedOn(YESTERDAY)));
            when(daySnapshotRepository.findSnapshotDatesByUserId(2L)).thenReturn(List.of());
            when(subjectRepository.findAllByUser(any())).thenReturn(List.of(maths));

            service.catchUp(YESTERDAY);

            assertSame(otherUser, savedSnapshots(1).get(0).getUser());
        }
    }

    @Nested
    @DisplayName("Reading")
    class ReadTests {

        @Test
        @DisplayName("getDay returns the stored snapshot as stored")
        void getDay_ReturnsStoredSnapshot() {
            DaySnapshotPayload payload = new DaySnapshotPayload(
                    new DaySnapshotPayload.Summary(1, 1, 0, 0),
                    List.of(new DaySnapshotPayload.SnapshotSubject(10L, "Maths", false, List.of(
                            new DaySnapshotPayload.SnapshotTask(100L, "Read", null, Task.Priority.MEDIUM, null,
                                    YESTERDAY.atTime(18, 0), false, DaySnapshotPayload.TaskStatus.COMPLETED)))));
            LocalDateTime capturedAt = YESTERDAY.plusDays(1).atStartOfDay();
            DaySnapshot stored = DaySnapshot.builder()
                    .user(user)
                    .snapshotDate(YESTERDAY)
                    .source(DaySnapshot.Source.LIVE)
                    .capturedAt(capturedAt)
                    .schemaVersion(1)
                    .payload(objectMapper.writeValueAsString(payload))
                    .build();
            when(daySnapshotRepository.findByUser_IdAndSnapshotDate(1L, YESTERDAY)).thenReturn(Optional.of(stored));

            DayHistoryResponseDTO day = service.getDay(user, YESTERDAY).orElseThrow();

            assertEquals(YESTERDAY, day.date());
            assertEquals(DaySnapshot.Source.LIVE, day.source());
            assertEquals(capturedAt, day.capturedAt());
            assertEquals(payload.summary(), day.summary());
            assertEquals(payload.subjects(), day.subjects());
        }

        @Test
        @DisplayName("getDay is empty when there is no snapshot")
        void getDay_Missing_IsEmpty() {
            when(daySnapshotRepository.findByUser_IdAndSnapshotDate(1L, YESTERDAY)).thenReturn(Optional.empty());

            assertTrue(service.getDay(user, YESTERDAY).isEmpty());
        }

        @Test
        @DisplayName("getBounds returns the first and last snapshot dates")
        void getBounds_ReturnsFirstAndLast() {
            when(daySnapshotRepository.findFirstDateByUserId(1L)).thenReturn(YESTERDAY.minusDays(10));
            when(daySnapshotRepository.findLastDateByUserId(1L)).thenReturn(YESTERDAY);

            DayHistoryBoundsResponseDTO bounds = service.getBounds(user);

            assertEquals(YESTERDAY.minusDays(10), bounds.firstDate());
            assertEquals(YESTERDAY, bounds.lastDate());
        }
    }
}
