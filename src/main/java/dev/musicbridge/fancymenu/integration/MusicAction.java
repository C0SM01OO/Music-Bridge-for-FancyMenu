package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.action.Action;
import dev.musicbridge.fancymenu.service.CommandResult;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** An action that returns immediately. The language files contain its name and its description. */
final class MusicAction extends Action {

    private static final String KEY = "fmmusicbridge.actions.";

    private final String name;
    private final String exampleValue;
    private final Function<String, CompletableFuture<CommandResult>> command;
    private final CommandLog log = new CommandLog(getIdentifier());

    /**
     * @param exampleValue what the editor suggests, or null if the action has no value
     * @param command      gets the value, or an empty text. Must be usable on any thread, and its future must not fail.
     *                     Throws an {@link IllegalArgumentException} if the value has no meaning.
     */
    MusicAction(String name, String exampleValue, Function<String, CompletableFuture<CommandResult>> command) {
        super("fmmb_" + name);
        this.name = name;
        this.exampleValue = exampleValue;
        this.command = command;
    }

    @Override
    public void execute(String value) {
        try {
            this.log.follow(this.command.apply(value == null ? "" : value.strip()));
        } catch (IllegalArgumentException exception) {
            // Without the value itself. It could contain what the user plays.
            this.log.report("its value cannot be used");
        }
    }

    /** Always possible, so there is no need to look at the current thread. */
    @Override
    public boolean checkAsync() {
        return true;
    }

    @Override
    public boolean hasValue() {
        return this.exampleValue != null;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(KEY + this.name);
    }

    @Override
    public Component getDescription() {
        return Component.translatable(KEY + this.name + ".desc");
    }

    @Override
    public Component getValueDisplayName() {
        return hasValue() ? Component.translatable(KEY + this.name + ".value") : null;
    }

    @Override
    public String getValuePreset() {
        return this.exampleValue;
    }
}
