package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.service.CommandResult;
import dev.musicbridge.fancymenu.service.MusicService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The whole way from the helper process to the state that is shown, with a fake helper. */
class MusicServiceHelperTest {

    @TempDir
    Path directory;

    private static MusicService service(FakeLauncher launcher) {
        return new MusicService(() -> BridgeConfig.DEFAULTS, () -> new SmtcBridgeClient(launcher, () -> 3000),
                settings -> new MemoryCovers("covers", settings));
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(10);
        }
    }

    @Test
    void theStateSurvivesACrashOfTheHelper() throws Exception {
        try (FakeLauncher launcher = new FakeLauncher(this.directory,
                List.of(new String[]{"getState#3=exit:7"}, new String[0]))) {
            MusicService service = service(launcher);
            service.start();
            await(() -> service.state().title().equals(Optional.of("read 2")));
            await(() -> service.helperStatus().state() == HelperStatus.State.WAITING);
            assertTrue(service.state().hasTrack(), "the last state is kept while the helper starts again");

            await(() -> launcher.starts() == 2 && service.state().title().equals(Optional.of("read 1")));
            assertEquals(CommandResult.ACCEPTED, service.control(PlayerAction.NEXT).get(5, TimeUnit.SECONDS));
            assertEquals(1, launcher.requests("control"));

            service.closeAndWait(Duration.ofSeconds(5));
            assertFalse(service.state().hasTrack());
            launcher.assertNothingIsRunning();
            TestThreads.assertNoneLeft();
        }
    }

    @Test
    void canBeStartedAndClosedAgainAndAgain() throws Exception {
        try (FakeLauncher launcher = new FakeLauncher(this.directory)) {
            for (int i = 1; i <= 4; i++) {
                MusicService service = service(launcher);
                service.start();
                if (i % 2 == 0) {
                    await(() -> service.state().hasTrack());
                }
                service.closeAndWait(Duration.ofSeconds(5));
                launcher.assertNothingIsRunning();
                TestThreads.assertNoneLeft();
            }
        }
    }
}
