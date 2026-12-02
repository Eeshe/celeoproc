package me.eeshe.celeoproc.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/**
 * Verifies the plug-in score bounds and the copy helper of the user stats.
 */
class UserOutageStatsTest {

    private static final Duration TOTAL_TIME = Duration.ofHours(2);
    private static final Duration AVERAGE_TIME = Duration.ofMinutes(40);
    private static final Duration LONGEST_TIME = Duration.ofMinutes(70);

    @Test
    void plugInPercentageAcceptsBounds() {
        assertEquals(0, userStats(0).plugInPercentage());
        assertEquals(100, userStats(100).plugInPercentage());
    }

    @Test
    void plugInPercentageRejectsOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class, () -> userStats(-1));
        assertThrows(IllegalArgumentException.class, () -> userStats(101));
    }

    @Test
    void withPlugInPercentageKeepsTheOtherFields() {
        final UserOutageStats updated = userStats(100).withPlugInPercentage(42);

        assertEquals(userStats(42), updated);
    }

    private static UserOutageStats userStats(final int plugInPercentage) {
        return new UserOutageStats(1L, "Alice", 3, TOTAL_TIME, AVERAGE_TIME, LONGEST_TIME,
                TOTAL_TIME.minus(LONGEST_TIME), plugInPercentage);
    }
}
