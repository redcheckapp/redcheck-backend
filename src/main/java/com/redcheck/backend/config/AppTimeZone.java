package com.redcheck.backend.config;

import java.time.ZoneId;
import java.util.TimeZone;

// The one timezone the whole backend runs in. Production had none configured,
// so the JVM ran in UTC and "today", "end of day" and every @Scheduled cron
// were UTC. Applied in main() before Spring starts, so it holds in every
// environment without depending on Docker or compose settings.
public final class AppTimeZone {

    public static final String ID = "Europe/Madrid";
    public static final ZoneId ZONE = ZoneId.of(ID);

    private AppTimeZone() {
    }

    public static void apply() {
        TimeZone.setDefault(TimeZone.getTimeZone(ZONE));
    }
}
