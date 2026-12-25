package dev.musicbridge.fancymenu.smtc;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestartPolicyTest {

    private long nowMs = 1_000_000;
    private final RestartPolicy policy = new RestartPolicy(() -> this.nowMs);

    @Test
    void firstStartIsAllowedAtOnce() {
        assertTrue(this.policy.mayStart());
        assertEquals(0, this.policy.waitMs());
    }

    @Test
    void everyFailureDoublesTheWaitingTimeUntilTheHelperIsGivenUp() {
        List<Long> delays = new ArrayList<>();
        while (!this.policy.hasGivenUp()) {
            this.policy.failed(false);
            if (!this.policy.hasGivenUp()) {
                assertFalse(this.policy.mayStart());
                delays.add(this.policy.waitMs());
                this.nowMs += this.policy.waitMs() - 1;
                assertFalse(this.policy.mayStart());
                this.nowMs++;
                assertTrue(this.policy.mayStart());
            }
        }

        assertEquals(List.of(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L), delays);
        this.nowMs += 24 * 60 * 60 * 1000L;
        assertFalse(this.policy.mayStart(), "giving up is final without the user");
    }

    @Test
    void oldFailuresAreForgotten() {
        for (int i = 0; i < 100; i++) {
            this.policy.failed(false);
            assertEquals(1_000, this.policy.waitMs());
            this.nowMs += RestartPolicy.WINDOW_MS + 1;
        }
        assertFalse(this.policy.hasGivenUp());
    }

    @Test
    void permanentProblemEndsTheRestartsAtOnce() {
        this.policy.failed(true);

        assertTrue(this.policy.hasGivenUp());
        this.nowMs += RestartPolicy.WINDOW_MS * 10;
        assertFalse(this.policy.mayStart());
    }

    @Test
    void userCanTryAgainOncePerMinute() {
        this.policy.failed(true);
        this.nowMs += RestartPolicy.MAX_DELAY_MS - 1;
        assertFalse(this.policy.retry());
        assertFalse(this.policy.mayStart());

        this.nowMs++;
        assertTrue(this.policy.retry());
        assertTrue(this.policy.mayStart());
        assertFalse(this.policy.hasGivenUp());

        this.policy.failed(false);
        assertEquals(1_000, this.policy.waitMs(), "the waiting times start from the beginning");
    }

    @Test
    void retryDoesNotShortenAWaitingTime() {
        this.policy.failed(false);
        assertFalse(this.policy.retry());

        assertFalse(this.policy.mayStart());
        this.nowMs += 1_000;
        assertTrue(this.policy.mayStart());
    }
}
