package dev.musicbridge.fancymenu.screen;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.service.KnownPlayers;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperStatus;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;
import java.util.Optional;

/** What the settings screen says about the player and the connection to it. */
final class StatusTexts {

    private StatusTexts() {
    }

    static Component player(MusicState state) {
        Optional<MusicSource> source = state.sourceId().flatMap(KnownPlayers::sourceOf);
        if (source.isEmpty()) {
            return SettingsScreen.text("status.none");
        }
        MutableComponent line = name(source.get()).append(" (")
                .append(SettingsScreen.text("status." + state.status().name().toLowerCase(Locale.ROOT))).append(")");
        state.title().ifPresent(title -> line.append(": " + withoutFormatting(title)));
        state.artist().ifPresent(artist -> line.append(" - " + withoutFormatting(artist)));
        return line;
    }

    static MutableComponent name(MusicSource source) {
        return Component.translatable("fmmusicbridge.players." + source.name().toLowerCase(Locale.ROOT));
    }

    static Component connection(boolean enabled, HelperStatus status) {
        return SettingsScreen.text("connection." + (enabled ? connection(status) : "off"));
    }

    private static String connection(HelperStatus status) {
        return switch (status.state()) {
            case IDLE -> "idle";
            case RUNNING -> "running";
            case WAITING -> "waiting";
            case FAILED -> problem(status.problem().orElse(Reason.INTERNAL));
            case CLOSED -> "closed";
        };
    }

    /** Only says what the player can do something about. */
    private static String problem(Reason reason) {
        return switch (reason) {
            case BLOCKED -> "blocked";
            case NOT_TRUSTED -> "not_trusted";
            case PACKAGE_DAMAGED -> "package_damaged";
            case UNSUPPORTED_SYSTEM -> "unsupported_system";
            case INSTALL_FAILED -> "install_failed";
            default -> "error";
        };
    }

    /** The texts come from other programs. */
    private static String withoutFormatting(String text) {
        return text.replace("\u00a7", "");
    }
}
