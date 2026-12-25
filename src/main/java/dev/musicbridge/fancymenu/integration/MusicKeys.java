package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.InputConstants;
import dev.musicbridge.fancymenu.config.BridgeConfigManager;
import dev.musicbridge.fancymenu.service.CommandResult;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.PlayerAction;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Keys for the music in the usual screen for controls. None of them is assigned at first. They only work while no screen
 * is open, so nothing happens when somebody writes in the chat.
 */
public final class MusicKeys {

    static final String TEXTS = "fmmusicbridge.key.";
    private static final String MESSAGES = "fmmusicbridge.hud.";

    private final MusicService music;
    private final BridgeConfigManager config;
    private final Executor disk;
    private final Executor game;
    private final Consumer<Component> messages;
    private final List<Shortcut> shortcuts;

    private static final class Shortcut {

        private final KeyMapping key;
        private final Runnable action;

        Shortcut(String name, Runnable action) {
            this.key = new KeyMapping(TEXTS + name, KeyConflictContext.IN_GAME, InputConstants.UNKNOWN,
                    TEXTS + "category");
            this.action = action;
        }

        /** Minecraft counts the clicks of every key and never forgets them. */
        boolean takeClicks() {
            boolean clicked = false;
            while (this.key.consumeClick()) {
                clicked = true;
            }
            return clicked;
        }
    }

    /**
     * @param disk     runs what has to wait for the disk
     * @param game     runs tasks on the thread of the game
     * @param messages shows a short text to the player
     */
    MusicKeys(MusicService music, BridgeConfigManager config, Executor disk, Executor game,
              Consumer<Component> messages) {
        this.music = music;
        this.config = config;
        this.disk = disk;
        this.game = game;
        this.messages = messages;
        this.shortcuts = List.of(
                command("play_pause", () -> music.control(PlayerAction.PLAY_PAUSE)),
                command("next_track", () -> music.control(PlayerAction.NEXT)),
                command("previous_track", () -> music.control(PlayerAction.PREVIOUS)),
                command("next_player", () -> MusicActions.chosen(music.selectNext())),
                new Shortcut("toggle_hud", this::toggleHud));
    }

    /**
     * @param modBus  of this mod, before Forge asks for keys
     * @param gameBus tells when somebody presses a key or a button of the mouse
     */
    public static void register(IEventBus modBus, IEventBus gameBus, MusicService music, BridgeConfigManager config) {
        new MusicKeys(music, config, Util.ioPool(), task -> Minecraft.getInstance().execute(task),
                message -> Minecraft.getInstance().gui.setOverlayMessage(message, false)).listen(modBus, gameBus);
    }

    void listen(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> mappings().forEach(event::register));
        gameBus.addListener((InputEvent.Key event) -> onInput(event.getAction()));
        gameBus.addListener((InputEvent.MouseButton.Post event) -> onInput(event.getAction()));
    }

    List<KeyMapping> mappings() {
        return this.shortcuts.stream().map(shortcut -> shortcut.key).toList();
    }

    /**
     * Comes right after Minecraft has counted the clicks. It decides which keys belong together with Ctrl, Shift or Alt,
     * and counts nothing while a screen is open. A key that is held is counted again and again, so only the event tells
     * whether it is a new click.
     */
    private void onInput(int action) {
        List<Shortcut> clicked = this.shortcuts.stream().filter(Shortcut::takeClicks).toList();
        if (action == InputConstants.PRESS && !clicked.isEmpty()) {
            // Several of them can have the same key. That is still only one command.
            clicked.get(0).action.run();
        }
    }

    private static Shortcut command(String name, Supplier<CompletableFuture<CommandResult>> command) {
        CommandLog log = new CommandLog("key " + name);
        return new Shortcut(name, () -> log.follow(command.get()));
    }

    /** The setting is saved, so the player is still there or gone after the next start. */
    private void toggleHud() {
        this.disk.execute(() -> {
            this.config.save(settings -> settings.with(settings.hud().withEnabled(!settings.hud().enabled())));
            // After fast clicks, the last message tells how it is now.
            this.game.execute(() -> this.messages.accept(Component.translatable(MESSAGES + stateOfTheHud())));
        });
    }

    private String stateOfTheHud() {
        return !this.config.current().hud().enabled() ? "off" : this.music.state().hasTrack() ? "on" : "waiting";
    }
}
