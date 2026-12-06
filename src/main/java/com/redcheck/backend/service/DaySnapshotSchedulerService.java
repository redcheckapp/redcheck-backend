package com.redcheck.backend.service;

import com.redcheck.backend.config.AppTimeZone;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Slf4j
@Service
@RequiredArgsConstructor
public class DaySnapshotSchedulerService {

    private final DaySnapshotService daySnapshotService;

    // 30 seconds after midnight, so after RecurringTaskSchedulerService's
    // 00:00 run (its new tasks are kept out anyway: assignedDate >= the end
    // of yesterday). Then fills any older gap.
    @Scheduled(cron = "30 0 0 * * *", zone = AppTimeZone.ID)
    public void captureYesterday() {
        LocalDate yesterday = LocalDate.now(AppTimeZone.ZONE).minusDays(1);
        log.info("Capturing day snapshots for {}...", yesterday);
        daySnapshotService.captureLive(yesterday);
        daySnapshotService.catchUp(yesterday);
    }

    // Backfill on the first deployment, and any night missed while the
    // server was down. Async, so it never delays startup.
    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        LocalDate yesterday = LocalDate.now(AppTimeZone.ZONE).minusDays(1);
        log.info("Catching up day snapshots up to {}...", yesterday);
        daySnapshotService.catchUp(yesterday);
    }
}
