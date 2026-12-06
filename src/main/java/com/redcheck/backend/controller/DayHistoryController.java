package com.redcheck.backend.controller;

import com.redcheck.backend.dto.response.DayHistoryBoundsResponseDTO;
import com.redcheck.backend.dto.response.DayHistoryResponseDTO;
import com.redcheck.backend.entity.User;
import com.redcheck.backend.service.DaySnapshotService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

// Read-only history of past days. Only GET exists here on purpose: any
// other method gets 405, and nothing else in the API can change a snapshot.
// Under /tasks, which the frontend's nginx.conf already proxies.
@RestController
@RequestMapping("/tasks/history")
@RequiredArgsConstructor
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class DayHistoryController {

    private final DaySnapshotService daySnapshotService;

    @GetMapping
    public ResponseEntity<DayHistoryBoundsResponseDTO> getBounds(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(daySnapshotService.getBounds(currentUser));
    }

    @GetMapping("/{date}")
    public ResponseEntity<DayHistoryResponseDTO> getDay(
            @AuthenticationPrincipal User currentUser,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        return daySnapshotService.getDay(currentUser, date)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
