package com.redcheck.backend;

import com.redcheck.backend.config.AppTimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Unitary Tests - AppTimeZone")
class AppTimeZoneTest {

    private TimeZone original;

    @BeforeEach
    void setUp() {
        original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @AfterEach
    void tearDown() {
        // The default is JVM-wide: put it back so other tests aren't affected.
        TimeZone.setDefault(original);
    }

    @Test
    @DisplayName("apply() sets the JVM default timezone to Europe/Madrid")
    void apply_ShouldSetEuropeMadridAsDefault() {
        AppTimeZone.apply();

        assertEquals("Europe/Madrid", TimeZone.getDefault().getID());
        assertEquals(ZoneId.of("Europe/Madrid"), ZoneId.systemDefault());
        assertEquals(ZoneId.of("Europe/Madrid"), AppTimeZone.ZONE);
    }
}
