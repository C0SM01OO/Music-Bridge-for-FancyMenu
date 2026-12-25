package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.service.CommandResult;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.PlayerAction;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** What buttons and other elements of a layout can do. docs/FANCYMENU.md describes every action. */
final class MusicActions {

    private static final String AUTOMATIC = "auto";
    /** In seconds. Longer than anything a player can play, and small enough to calculate with it. */
    private static final double MAX_NUMBER = 1_000_000;

    private final MusicService music;

    MusicActions(MusicService music) {
        this.music = music;
    }

    List<MusicAction> all() {
        return List.of(
                control("play_pause", PlayerAction.PLAY_PAUSE),
                control("play", PlayerAction.PLAY),
                control("pause", PlayerAction.PAUSE),
                control("next_track", PlayerAction.NEXT),
                control("previous_track", PlayerAction.PREVIOUS),
                simple("toggle_shuffle", this.music::toggleShuffle),
                simple("next_repeat_mode", this.music::nextRepeatMode),
                withValue("seek", "+10", this::seek),
                simple("next_player", () -> chosen(this.music.selectNext())),
                withValue("select_player", "spotify", this::select),
                simple("refresh", () -> {
                    this.music.refresh();
                    return CompletableFuture.completedFuture(CommandResult.ACCEPTED);
                }));
    }

    private MusicAction control(String name, PlayerAction action) {
        return simple(name, () -> this.music.control(action));
    }

    private static MusicAction simple(String name, Supplier<CompletableFuture<CommandResult>> command) {
        return new MusicAction(name, null, value -> command.get());
    }

    private static MusicAction withValue(String name, String example,
                                         Function<String, CompletableFuture<CommandResult>> command) {
        return new MusicAction(name, example, command);
    }

    /** "90", "1:30" and "25%" are positions. A time with a sign in front of it is the distance from the current one. */
    private CompletableFuture<CommandResult> seek(String value) {
        if (value.endsWith("%")) {
            return seekPercent(number(value.substring(0, value.length() - 1)));
        }
        boolean backwards = value.startsWith("-");
        if (backwards || value.startsWith("+")) {
            Duration distance = time(value.substring(1));
            return this.music.seekBy(backwards ? distance.negated() : distance);
        }
        return this.music.seek(time(value));
    }

    private CompletableFuture<CommandResult> seekPercent(double percent) {
        return this.music.state().duration()
                .map(duration -> this.music.seek(Duration.ofMillis(Math.round(duration.toMillis() * percent / 100))))
                .orElseGet(() -> CompletableFuture.completedFuture(this.music.state().sessionId().isPresent()
                        ? CommandResult.UNSUPPORTED : CommandResult.NO_PLAYER));
    }

    /** Hours, minutes and seconds, or only the last ones of them. */
    private static Duration time(String text) {
        String[] parts = text.split(":", -1);
        if (parts.length > 3) {
            throw new IllegalArgumentException("not a time");
        }
        double seconds = 0;
        for (String part : parts) {
            seconds = seconds * 60 + number(part);
        }
        return Duration.ofMillis(Math.round(seconds * 1000));
    }

    /** Sliders write very small numbers with an exponent. */
    private static double number(String text) {
        double number = Double.parseDouble(text);
        // Written so that NaN fails as well.
        if (!(number >= 0 && number <= MAX_NUMBER)) {
            throw new IllegalArgumentException("not a usable number");
        }
        return number;
    }

    private CompletableFuture<CommandResult> select(String value) {
        return chosen(value.equalsIgnoreCase(AUTOMATIC) ? this.music.selectAutomatically()
                : this.music.select(MusicSource.byName(value)
                        .orElseThrow(() -> new IllegalArgumentException("not a player"))));
    }

    static CompletableFuture<CommandResult> chosen(CompletableFuture<Boolean> choice) {
        return choice.thenApply(done -> done ? CommandResult.ACCEPTED : CommandResult.NO_PLAYER);
    }
}
