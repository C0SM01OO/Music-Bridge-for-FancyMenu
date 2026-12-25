package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.service.MusicService;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

/**
 * Stands in for Minecraft in tests about the end of the game. It starts a helper in the same way as the mod, prints the
 * process id of the helper and then waits or ends.
 */
public final class FakeGame {

    private FakeGame() {
    }

    /**
     * Arguments: a folder, and what to do.
     * <ul>
     * <li>{@code wait}: starts the real helper, says hello and waits
     * <li>{@code exit}: starts the real helper, says hello and ends without closing anything
     * <li>{@code service}: uses the whole mod with a fake helper and ends in the normal way
     * </ul>
     */
    public static void main(String[] arguments) throws Exception {
        Path folder = Path.of(arguments[0]);
        if (arguments[1].equals("service")) {
            endWithService(new FakeLauncher(folder));
        }
        Process helper = new WindowsHelperLauncher(HelperPackage.class::getResourceAsStream, folder).launch();
        HelperConnection connection = new HelperConnection(helper, () -> { }, System::currentTimeMillis);
        HelperProtocol.helperVersion(connection.ask("hello", Map.of(), 20_000));
        System.out.println("helper " + helper.pid());
        if (arguments[1].equals("exit")) {
            System.exit(0);
        }
        Thread.sleep(60_000);
        Runtime.getRuntime().halt(99);
    }

    private static void endWithService(FakeLauncher launcher) throws InterruptedException {
        MusicService service =
                new MusicService(() -> BridgeConfig.DEFAULTS, () -> new SmtcBridgeClient(launcher, () -> 3000),
                        settings -> new MemoryCovers("covers", settings));
        service.closeWithJava(Duration.ofSeconds(10));
        service.start();
        while (!service.state().hasTrack()) {
            Thread.sleep(10);
        }
        System.out.println("helper " + launcher.process(0).pid());
        System.exit(0);
    }
}
