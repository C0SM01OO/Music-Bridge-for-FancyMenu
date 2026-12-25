package dev.musicbridge.fancymenu.integration;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.service.CommandResult;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

/** Tells in the log why a command had no effect. The same problem appears once, and not with every click. */
final class CommandLog {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final String action;
    private volatile String lastProblem = "";

    /** @param action the name by which users know what they have clicked */
    CommandLog(String action) {
        this.action = action;
    }

    /** @param command must not fail */
    void follow(CompletableFuture<CommandResult> command) {
        command.thenAccept(result -> {
            // Normal while somebody moves a slider.
            if (result != CommandResult.RATE_LIMITED) {
                report(result == CommandResult.ACCEPTED ? "" : result.toString());
            }
        });
    }

    /** @param problem empty if there is none */
    void report(String problem) {
        if (!problem.isEmpty() && !problem.equals(this.lastProblem)) {
            LOGGER.info("The action {} had no effect: {}", this.action, problem);
        }
        this.lastProblem = problem;
    }
}
