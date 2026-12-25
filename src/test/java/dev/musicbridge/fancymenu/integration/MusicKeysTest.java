package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.InputConstants;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.BridgeConfigManager;
import dev.musicbridge.fancymenu.config.BridgeConfigSpec;
import dev.musicbridge.fancymenu.config.BridgeConfigStore;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.TestConfigFile;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import dev.musicbridge.fancymenu.smtc.TestSession;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With the real key mappings of Minecraft and Forge, but without anybody who really presses a key. */
class MusicKeysTest extends PlayerFixture {

    private static final int PLAY_PAUSE = 0;
    private static final int NEXT = 1;
    private static final int PREVIOUS = 2;
    private static final int NEXT_PLAYER = 3;
    private static final int TOGGLE_HUD = 4;

    private static final int P = InputConstants.KEY_P;
    private static final int W = InputConstants.KEY_W;
    /** More than the shortest time between two commands. */
    private static final int BREAK_MS = 270;

    @TempDir
    Path directory;

    private final Queue<Runnable> onDisk = new ArrayDeque<>();
    private final Queue<Runnable> inGame = new ConcurrentLinkedQueue<>();
    private final List<String> messages = new ArrayList<>();
    private final TestBus modBus = new TestBus();
    private final TestBus gameBus = new TestBus();
    private TestConfigFile file;
    private MusicKeys keys;

    MusicKeysTest() {
        super(settings("keys", CoverMode.DYNAMIC_TEXTURE));
    }

    @BeforeEach
    void enterTheGame() throws Exception {
        this.file = new TestConfigFile(this.directory.resolve("test.toml"));
        this.game.useKeys();
        this.keys = create(this.file.manager);
        this.keys.listen(this.modBus.bus, this.gameBus.bus);
        Minecraft.getInstance().screen = null;
        play(track("title", "artist"));
    }

    private MusicKeys create(BridgeConfigManager config) {
        return new MusicKeys(this.music, config, this.onDisk::add, this.inGame::add,
                message -> this.messages.add(message.getString()));
    }

    @AfterEach
    void forgetTheKeys() {
        this.keys.mappings().forEach(key -> key.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN));
        this.file.close();
    }

    private void assign(int shortcut, int key) {
        this.keys.mappings().get(shortcut).setKeyModifierAndCode(KeyModifier.NONE,
                InputConstants.Type.KEYSYM.getOrCreate(key));
    }

    private void key(int key, int action) {
        press(key, action, this.gameBus);
    }

    /**
     * The end of KeyboardHandler.keyPress. In the game, Forge does not even hear about most of the keys that a screen
     * has used.
     */
    private static void press(int key, int action, TestBus bus) {
        if (Minecraft.getInstance().screen == null) {
            InputConstants.Key pressed = InputConstants.getKey(key, 0);
            KeyMapping.set(pressed, action != InputConstants.RELEASE);
            if (action != InputConstants.RELEASE) {
                KeyMapping.click(pressed);
            }
        }
        bus.send(0, new InputEvent.Key(key, 0, action, 0));
    }

    private void click(int key) {
        key(key, InputConstants.PRESS);
        key(key, InputConstants.RELEASE);
    }

    /** Commands are sent by another thread. */
    private void assertCommands(String... expected) throws InterruptedException {
        await(() -> this.players.commands.size() >= expected.length);
        Thread.sleep(30);
        assertEquals(List.of(expected), this.players.commands);
    }

    private void runEverything() {
        for (Queue<Runnable> tasks : List.of(this.onDisk, this.inGame)) {
            while (!tasks.isEmpty()) {
                tasks.remove().run();
            }
        }
    }

    // --- commands ---

    @Test
    void everyKeyHasItsCommand() throws Exception {
        assign(PLAY_PAUSE, P);
        assign(NEXT, InputConstants.KEY_RIGHT);
        assign(PREVIOUS, InputConstants.KEY_LEFT);
        click(P);
        assertCommands("playPause s1");
        Thread.sleep(BREAK_MS);
        click(InputConstants.KEY_RIGHT);
        assertCommands("playPause s1", "next s1");
        Thread.sleep(BREAK_MS);
        click(InputConstants.KEY_LEFT);
        assertCommands("playPause s1", "next s1", "previous s1");
    }

    /** Windows reports a key that is held about 30 times per second, and Minecraft counts every time. */
    @Test
    void aKeyThatIsHeldIsStillOnlyOneCommand() throws Exception {
        assign(NEXT, P);
        for (int i = 1; i <= 2; i++) {
            key(P, InputConstants.PRESS);
            for (int j = 0; j < 20; j++) {
                Thread.sleep(33);
                key(P, InputConstants.REPEAT);
            }
            key(P, InputConstants.RELEASE);
            assertEquals(i, this.players.commands.size());
        }
        assertCommands("next s1", "next s1");
    }

    /**
     * Minecraft can count clicks that Forge never announces, for example while another mod handles the key. They must
     * not turn into a command when somebody later presses a completely different key.
     */
    @Test
    void clicksWithoutAnEventAreNotSavedForLater() throws Exception {
        assign(NEXT, P);
        KeyMapping.click(InputConstants.getKey(P, 0));
        KeyMapping.click(InputConstants.getKey(P, 0));
        click(P);
        assertCommands("next s1");
        Thread.sleep(BREAK_MS);
        click(W);
        Thread.sleep(BREAK_MS);
        assertCommands("next s1");
    }

    /** The mod protects the player from accidental clicks. Nothing is sent later. */
    @Test
    void fastPressesNeverBecomeMoreCommandsThanPresses() throws Exception {
        assign(PLAY_PAUSE, P);
        long start = System.nanoTime();
        for (int i = 0; i < 50; i++) {
            click(P);
        }
        long passedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        await(() -> !this.players.commands.isEmpty());
        Thread.sleep(2 * BREAK_MS);
        int sent = this.players.commands.size();
        assertTrue(sent <= 1 + passedMs / 250, sent + " commands in " + passedMs + " ms");
        click(P);
        await(() -> this.players.commands.size() == sent + 1);
    }

    /** A screen gets the keys first, for example the chat. */
    @Test
    void nothingHappensWhileSomebodyWrites() throws Exception {
        assign(PLAY_PAUSE, P);
        assign(TOGGLE_HUD, W);
        Minecraft.getInstance().screen = new ChatScreen("");
        assertFalse(KeyConflictContext.IN_GAME.isActive());
        for (int i = 0; i < 5; i++) {
            key(P, InputConstants.PRESS);
            key(P, InputConstants.REPEAT);
            key(P, InputConstants.RELEASE);
            click(W);
        }
        // Whatever was pressed in the chat must not have an effect afterwards.
        Minecraft.getInstance().screen = null;
        click(InputConstants.KEY_A);
        Thread.sleep(50);
        assertEquals(List.of(), this.players.commands);
        assertEquals(0, this.onDisk.size());
        click(P);
        assertCommands("playPause s1");
    }

    @Test
    void severalActionsOnOneKeyAreStillOneCommand() throws Exception {
        assign(NEXT, P);
        assign(PREVIOUS, P);
        assign(TOGGLE_HUD, P);
        click(P);
        assertCommands("next s1");
        assertEquals(0, this.onDisk.size());
        click(W);
        Thread.sleep(BREAK_MS);
        click(W);
        assertCommands("next s1");
    }

    @Test
    void theMouseCanHaveMoreButtonsThanTwo() throws Exception {
        InputConstants.Key button = InputConstants.Type.MOUSE.getOrCreate(4);
        this.keys.mappings().get(NEXT).setKeyModifierAndCode(KeyModifier.NONE, button);
        // The same order as in MouseHandler.onPress.
        KeyMapping.click(button);
        this.gameBus.send(1, new InputEvent.MouseButton.Post(4, InputConstants.PRESS, 0));
        this.gameBus.send(1, new InputEvent.MouseButton.Post(4, InputConstants.RELEASE, 0));
        assertCommands("next s1");
    }

    @Test
    void withoutAnAssignedKeyNothingHappens() throws Exception {
        for (int key = InputConstants.UNKNOWN.getValue(); key <= GLFW.GLFW_KEY_LAST; key++) {
            click(key);
        }
        Thread.sleep(50);
        assertEquals(List.of(), this.players.commands);
        assertEquals(0, this.onDisk.size());
    }

    @Test
    void theNextPlayerCanBeChosen() throws Exception {
        this.players.answer(track("a", "b").build(), TestSession.session().of(FakePlayers.SPOTIFY).ref(1, "s2")
                .status(Status.PAUSED).track("c", "d", "e").build());
        this.music.refresh();
        await(() -> this.music.state().title().orElse("").equals("a"));
        assign(NEXT_PLAYER, P);
        click(P);
        await(() -> this.music.state().title().orElse("").equals("c"));
        click(P);
        await(() -> this.music.state().title().orElse("").equals("a"));
        assertEquals(List.of(), this.players.commands, "the players themselves stay as they are");
    }

    // --- the player in the game ---

    @Test
    void thePlayerInTheGameCanBeTurnedOnAndOff() throws Exception {
        assign(TOGGLE_HUD, P);
        click(P);
        assertFalse(this.file.manager.current().hud().enabled());
        assertEquals(List.of(), this.messages, "the game does not wait for the disk");
        assertEquals(1, this.onDisk.size());
        runEverything();
        assertEquals(BridgeConfig.DEFAULTS.with(BridgeConfig.DEFAULTS.hud().withEnabled(true)),
                this.file.manager.current());
        assertEquals(List.of("Music player: on"), this.messages);
        assertTrue(Files.readString(this.directory.resolve("test.toml")).replaceAll("\\s", "")
                .contains("[hud]#Showit.Thereisalsoakeyforthisinthecontrolsofthegame.enabled=true"));

        click(P);
        runEverything();
        assertEquals(BridgeConfig.DEFAULTS, this.file.manager.current());
        assertEquals(List.of("Music player: on", "Music player: off"), this.messages);
        assertEquals(List.of(), this.players.commands);
    }

    /** Several threads can write at the same time. No press gets lost, and the last message is right. */
    @ParameterizedTest
    @ValueSource(ints = {2, 7})
    void fastPressesAllCount(int presses) throws Exception {
        assign(TOGGLE_HUD, P);
        for (int i = 0; i < presses; i++) {
            click(P);
        }
        assertEquals(presses, this.onDisk.size());
        List<Thread> threads = this.onDisk.stream().map(Thread::new).toList();
        threads.forEach(Thread::start);
        for (Thread thread : threads) {
            thread.join();
        }
        this.onDisk.clear();
        runEverything();
        boolean isOn = presses % 2 == 1;
        assertEquals(isOn, this.file.manager.current().hud().enabled());
        assertEquals("Music player: " + (isOn ? "on" : "off"), this.messages.get(this.messages.size() - 1));
    }

    /** Otherwise it would look as if the key did not work. */
    @Test
    void theMessageExplainsWhyThereIsNoPlayerYet() throws Exception {
        this.players.answer();
        this.music.refresh();
        await(() -> !this.music.state().hasTrack());
        assign(TOGGLE_HUD, P);
        click(P);
        runEverything();
        assertEquals(List.of("Music player: on. It appears as soon as something is playing."), this.messages);
    }

    @Test
    void aProblemWithTheFileIsNoProblemForTheGame() {
        this.keys.mappings().get(TOGGLE_HUD).setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
        TestBus bus = new TestBus();
        MusicKeys broken = create(new BridgeConfigManager(new BridgeConfigStore(new BridgeConfigSpec())));
        broken.listen(this.modBus.bus, bus.bus);
        KeyMapping key = broken.mappings().get(TOGGLE_HUD);
        key.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.KEYSYM.getOrCreate(P));
        press(P, InputConstants.PRESS, bus);
        try (TestLog log = new TestLog(BridgeConfigManager.class)) {
            runEverything();
            assertEquals(1, log.messages.size());
            assertEquals(List.of("Music player: off"), this.messages, "it has not changed");
        }
        key.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
    }

    // --- the screen for controls ---

    @Test
    void forgeGetsAllKeysWithoutAnAssignment() {
        assertEquals(1, this.modBus.size());
        assertEquals(2, this.gameBus.size());
        Minecraft.getInstance().options.keyMappings = null;
        this.modBus.send(0, new RegisterKeyMappingsEvent(Minecraft.getInstance().options));
        assertEquals(this.keys.mappings(), List.of(Minecraft.getInstance().options.keyMappings));
        assertEquals(5, this.keys.mappings().size());
        for (KeyMapping key : this.keys.mappings()) {
            assertTrue(key.isUnbound() && key.isDefault());
            assertEquals(KeyConflictContext.IN_GAME, key.getKeyConflictContext());
            assertEquals("fmmusicbridge.key.category", key.getCategory());
        }
    }

    /** There is not much space for the names in small windows. */
    @ParameterizedTest
    @ValueSource(strings = {"en_us", "pl_pl"})
    void everyKeyHasAShortName(String code) throws IOException {
        GameFont font = new GameFont();
        try (TestLanguage language = new TestLanguage(code)) {
            List<String> names = this.keys.mappings().stream()
                    .map(key -> Component.translatable(key.getName()).getString()).toList();
            assertEquals(names.size(), new HashSet<>(names).size());
            names.forEach(name -> assertTrue(!name.contains("fmmusicbridge") && font.width(name) <= 124, name));
            for (String text : List.of("key.category", "hud.on", "hud.off", "hud.waiting")) {
                String shown = Component.translatable("fmmusicbridge." + text).getString();
                assertTrue(!shown.contains("fmmusicbridge.") && font.width(shown) <= 320, shown);
            }
            language.used.removeIf(key -> !key.startsWith(MusicKeys.TEXTS) && !key.startsWith("fmmusicbridge.hud."));
            language.texts.keySet().removeIf(key -> !key.startsWith(MusicKeys.TEXTS)
                    && !key.startsWith("fmmusicbridge.hud."));
            assertEquals(new HashSet<>(language.texts.keySet()), new HashSet<>(language.used));
        }
    }
}
