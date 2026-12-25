package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.text2speech.Narrator;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.TestConfigFile;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Somebody has assigned a usual letter to the pause and writes it. The letter goes the whole way through the game: from the
 * keyboard to the text field and to the events of Forge.
 */
class WritingTest extends PlayerFixture {

    private static final long WINDOW = 1;
    private static final int P = InputConstants.KEY_P;
    private static final int PLAY_PAUSE = 0;
    private static final int TOGGLE_HUD = 4;

    /** Where somebody writes. */
    enum Place {
        CHAT, ANVIL,
        /** Like the search of the creative mode, a sign or the settings of another mod. */
        TEXT_FIELD
    }

    @TempDir
    Path directory;

    private final TestBus listeners = new TestBus();
    private final Queue<Runnable> onDisk = new ArrayDeque<>();
    /** How many keys Forge has told to all mods. */
    private int keysOfForge;
    private KeyboardHandler keyboard;
    private IEventBus busOfForge;
    private TestConfigFile file;
    private MusicKeys keys;

    WritingTest() {
        super(settings("writing", CoverMode.DYNAMIC_TEXTURE));
    }

    @BeforeAll
    static void loadTheGame() {
        TestGame.loadRegistries();
    }

    @BeforeEach
    void enterTheGame() throws Exception {
        this.game.useKeys();
        Minecraft minecraft = Minecraft.getInstance();
        this.keyboard = new KeyboardHandler(minecraft);
        for (String name : new String[] {"keyFullscreen", "keyScreenshot"}) {
            KeyMapping unused = TestGame.create(KeyMapping.class);
            TestGame.set(KeyMapping.class, unused, "key", InputConstants.UNKNOWN);
            TestGame.set(Options.class, minecraft.options, name, unused);
        }
        GameNarrator narrator = TestGame.create(GameNarrator.class);
        TestGame.set(GameNarrator.class, narrator, "narrator", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Narrator.class}, (proxy, method, arguments) ->
                        method.getReturnType() == boolean.class ? false : null));
        TestGame.set(Minecraft.class, minecraft, "narrator", narrator);

        this.file = new TestConfigFile(this.directory.resolve("test.toml"));
        this.keys = new MusicKeys(this.music, this.file.manager, this.onDisk::add, Runnable::run, message -> { });
        this.keys.listen(new TestBus().bus, this.listeners.bus);
        for (int shortcut : new int[] {PLAY_PAUSE, TOGGLE_HUD}) {
            this.keys.mappings().get(shortcut).setKeyModifierAndCode(KeyModifier.NONE,
                    InputConstants.Type.KEYSYM.getOrCreate(shortcut == PLAY_PAUSE ? P : InputConstants.KEY_H));
        }
        this.busOfForge = MinecraftForge.EVENT_BUS;
        TestGame.setConstant(MinecraftForge.class, "EVENT_BUS", Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {IEventBus.class}, (proxy, method, arguments) -> {
                    assertEquals("post", method.getName());
                    if (arguments[0] instanceof InputEvent.Key key) {
                        this.keysOfForge++;
                        this.listeners.send(0, key);
                    }
                    return ((Event) arguments[0]).isCanceled();
                }));
        minecraft.screen = null;
        play(track("title", "artist"));
    }

    @AfterEach
    void leaveTheGame() {
        TestGame.setConstant(MinecraftForge.class, "EVENT_BUS", this.busOfForge);
        this.keys.mappings().forEach(key -> key.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN));
        this.file.close();
    }

    /** What the operating system tells for one letter: the key, the letter, and later the end of the key. */
    private void write(char letter) throws Exception {
        int key = Character.toUpperCase(letter);
        this.keyboard.keyPress(WINDOW, key, 0, InputConstants.PRESS, 0);
        Method charTyped = KeyboardHandler.class.getDeclaredMethod("charTyped", long.class, int.class, int.class);
        charTyped.setAccessible(true);
        charTyped.invoke(this.keyboard, WINDOW, (int) letter, 0);
        this.keyboard.keyPress(WINDOW, key, 0, InputConstants.REPEAT, 0);
        this.keyboard.keyPress(WINDOW, key, 0, InputConstants.RELEASE, 0);
    }

    private static EditBox open(Place place) {
        EditBox field = new EditBox(new GameFont(), 0, 0, 200, 20, Component.empty());
        Screen screen = switch (place) {
            case CHAT -> {
                ChatScreen chat = new ChatScreen("");
                TestGame.set(ChatScreen.class, chat, "input", field);
                CommandSuggestions suggestions = TestGame.create(CommandSuggestions.class);
                TestGame.set(CommandSuggestions.class, suggestions, "screen", chat);
                TestGame.set(ChatScreen.class, chat, "commandSuggestions", suggestions);
                yield chat;
            }
            case ANVIL -> {
                AnvilScreen anvil = TestGame.create(AnvilScreen.class);
                TestGame.set(AnvilScreen.class, anvil, "name", field);
                for (String list : new String[] {"children", "renderables", "narratables"}) {
                    TestGame.set(Screen.class, anvil, list, new ArrayList<>());
                }
                yield anvil;
            }
            case TEXT_FIELD -> new TitleScreen();
        };
        TestGame.set(Screen.class, screen, "minecraft", Minecraft.getInstance());
        RealMenu.add(screen, field);
        screen.setFocused(field);
        Minecraft.getInstance().screen = screen;
        return field;
    }

    private void assertNothingHappened() throws InterruptedException {
        Thread.sleep(60);
        assertEquals(List.of(), this.players.commands);
        assertEquals(0, this.onDisk.size());
    }

    /** Otherwise, the other tests would prove nothing. */
    @Test
    void whilePlayingTheLetterIsThePause() throws Exception {
        write('p');
        await(() -> this.players.commands.equals(List.of("playPause s1")));
        write('h');
        assertEquals(1, this.onDisk.size());
        assertEquals(6, this.keysOfForge);
    }

    @ParameterizedTest
    @EnumSource(Place.class)
    void theLetterOnlyGoesToTheTextField(Place place) throws Exception {
        EditBox field = open(place);
        for (char letter : "happy hippo".toCharArray()) {
            write(letter);
        }
        assertEquals("happy hippo", field.getValue());
        assertNothingHappened();

        // It must not come later either, when the screen is closed.
        Minecraft.getInstance().screen = null;
        write('a');
        assertNothingHappened();
        write('p');
        await(() -> this.players.commands.equals(List.of("playPause s1")));
    }

    /** Most screens do not use a letter, so Forge tells all mods about it. */
    @Test
    void forgeEvenTellsAboutTheLettersInTheChat() throws Exception {
        open(Place.CHAT);
        write('p');
        assertEquals(3, this.keysOfForge);
        assertNothingHappened();
    }

    /** The key is still held when the screen opens or closes. */
    @Test
    void aHeldKeyDoesNotCountTwice() throws Exception {
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.PRESS, 0);
        await(() -> this.players.commands.equals(List.of("playPause s1")));
        open(Place.CHAT);
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.REPEAT, 0);
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.RELEASE, 0);
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.PRESS, 0);
        Minecraft.getInstance().screen = null;
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.REPEAT, 0);
        this.keyboard.keyPress(WINDOW, P, 0, InputConstants.RELEASE, 0);
        Thread.sleep(300);
        assertEquals(List.of("playPause s1"), this.players.commands);
    }
}
