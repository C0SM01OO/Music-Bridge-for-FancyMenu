package dev.musicbridge.fancymenu.smtc;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Checks that the mod does not leave any threads behind. All of them have names that begin with "fmmb-". */
public final class TestThreads {

    private TestThreads() {
    }

    public static void assertNoneLeft() throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!running().isEmpty() && System.nanoTime() < end) {
            Thread.sleep(10);
        }
        assertEquals(List.of(), running());
    }

    private static List<String> running() {
        return Thread.getAllStackTraces().keySet().stream().map(Thread::getName)
                .filter(name -> name.startsWith("fmmb-")).sorted().toList();
    }
}
