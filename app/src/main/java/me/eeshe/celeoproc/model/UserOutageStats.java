package me.eeshe.celeoproc.model;

import java.time.Duration;
import java.util.Objects;

/**
 * Aggregated power outage stats for a single user.
 *
 * @param userId           Discord user id the stats belong to
 * @param nickname         resolved nickname of the user
 * @param logAmount        amount of power outages the user registered
 * @param totalTime        sum of all the user's outage durations
 * @param averageTime      average outage duration
 * @param longestTime      longest outage duration
 * @param shortestTime     shortest outage duration
 * @param plugInPercentage plug-in score, from {@code 0} for the user with the
 *                         most total outage time up to {@code 100} for a user
 *                         with no outage time
 */
public record UserOutageStats(
        long userId,
        String nickname,
        int logAmount,
        Duration totalTime,
        Duration averageTime,
        Duration longestTime,
        Duration shortestTime,
        int plugInPercentage) {

    public UserOutageStats {
        if (plugInPercentage < 0 || plugInPercentage > 100) {
            throw new IllegalArgumentException("Plug-in percentage must be between 0 and 100");
        }
        Objects.requireNonNull(nickname, "Nickname must not be null");
        Objects.requireNonNull(totalTime, "Total time must not be null");
        Objects.requireNonNull(averageTime, "Average time must not be null");
        Objects.requireNonNull(longestTime, "Longest time must not be null");
        Objects.requireNonNull(shortestTime, "Shortest time must not be null");
    }

    /**
     * @param percentage plug-in score to assign to this user
     * @return copy of this stat with the given plug-in score
     */
    public UserOutageStats withPlugInPercentage(final int percentage) {
        return new UserOutageStats(userId, nickname, logAmount, totalTime, averageTime, longestTime,
                shortestTime, percentage);
    }
}
