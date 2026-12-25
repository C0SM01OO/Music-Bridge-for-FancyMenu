package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.service.SourceSelector.Candidate;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.SessionRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static dev.musicbridge.fancymenu.model.MusicSource.APPLE_MUSIC;
import static dev.musicbridge.fancymenu.model.MusicSource.BROWSER;
import static dev.musicbridge.fancymenu.model.MusicSource.SPOTIFY;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.CLOSED;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.PAUSED;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.PLAYING;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.STOPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceSelectorTest {

    /** Not the defaults. Otherwise nobody would notice if a setting had no effect. */
    private static final int DELAY_MS = 1700;
    private static final int HOLD_MS = 900;
    private static final BridgeConfig.Source AUTOMATIC = config(true, null, APPLE_MUSIC, SPOTIFY, BROWSER);

    private final SourceSelector selector = new SourceSelector();
    private long nowMs = 1_000;

    private static BridgeConfig.Source config(boolean autoSelect, MusicSource preferred, MusicSource... order) {
        return TestConfigs.source(autoSelect, Optional.ofNullable(preferred), List.of(order), DELAY_MS, HOLD_MS);
    }

    private static Candidate candidate(String id, MusicSource source, Status status) {
        String aumid = switch (source) {
            case APPLE_MUSIC -> FakePlayers.APPLE;
            case SPOTIFY -> FakePlayers.SPOTIFY;
            case BROWSER -> "Chrome";
        };
        return new Candidate(FakePlayers.session(id, aumid, status, "track of " + id), source);
    }

    private static Candidate apple(Status status) {
        return candidate("apple", APPLE_MUSIC, status);
    }

    private static Candidate spotify(Status status) {
        return candidate("spotify", SPOTIFY, status);
    }

    private static Candidate browser(Status status) {
        return candidate("browser", BROWSER, status);
    }

    /** Lets the time pass and returns the id of the selected session, or an empty text. */
    private String after(int ms, BridgeConfig.Source config, Candidate... candidates) {
        this.nowMs += ms;
        return this.selector.update(List.of(candidates), config, this.nowMs)
                .map(candidate -> candidate.session().ref().id()).orElse("");
    }

    private String after(int ms, Candidate... candidates) {
        return after(ms, AUTOMATIC, candidates);
    }

    // --- automatic choice and ties ---

    @Test
    void nothingIsSelectedWithoutPlayers() {
        assertEquals("", after(0));
        assertFalse(this.selector.selectNext(List.of(), AUTOMATIC));
        assertFalse(this.selector.select(SPOTIFY, List.of()));
    }

    @Test
    void playingIsBetterThanPausedAndPausedIsBetterThanTheRest() {
        assertEquals("browser", after(0, apple(PAUSED), spotify(STOPPED), browser(PLAYING)));
        assertEquals("spotify", new SourceSelector().update(List.of(apple(STOPPED), spotify(PAUSED)), AUTOMATIC, 0)
                .orElseThrow().session().ref().id());
    }

    /** Some players leave a closed session behind for a while. Any other session tells more. */
    @ParameterizedTest
    @EnumSource(names = {"STOPPED", "OPENED", "UNKNOWN", "PAUSED", "PLAYING"})
    void closedSessionIsTheLastChoice(Status other) {
        assertEquals("browser", after(0, apple(CLOSED), browser(other)));
    }

    @Test
    void theOrderFromTheSettingsDecidesATie() {
        assertEquals("spotify", after(0, config(true, null, SPOTIFY, BROWSER, APPLE_MUSIC), apple(PLAYING),
                browser(PLAYING), spotify(PLAYING)));
    }

    @Test
    void thePreferredPlayerWinsATieButNotAgainstMusicThatPlays() {
        BridgeConfig.Source preferBrowser = config(true, BROWSER, APPLE_MUSIC, SPOTIFY, BROWSER);
        assertEquals("browser", after(0, preferBrowser, apple(PAUSED), browser(PAUSED)));
        assertEquals("browser", after(0, preferBrowser, apple(PLAYING), browser(PAUSED)));
        assertEquals("apple", after(DELAY_MS, preferBrowser, apple(PLAYING), browser(PAUSED)));
        after(0, preferBrowser, apple(PLAYING), browser(PLAYING));
        assertEquals("browser", after(DELAY_MS, preferBrowser, apple(PLAYING), browser(PLAYING)));
    }

    /** Windows reports the sessions in any order. */
    @Test
    void aTieNeverLeadsToAChange() {
        List<Candidate> all = new ArrayList<>(List.of(apple(PLAYING), spotify(PLAYING), browser(PLAYING)));
        assertEquals("spotify", after(0, spotify(PLAYING)));
        Random random = new Random(1);
        for (int i = 0; i < 200; i++) {
            Collections.shuffle(all, random);
            assertEquals("spotify", after(500, all.toArray(Candidate[]::new)));
        }
    }

    @Test
    void withoutAutomaticChoiceOnlyThePreferredPlayerCounts() {
        BridgeConfig.Source onlySpotify = config(false, SPOTIFY, APPLE_MUSIC, SPOTIFY, BROWSER);
        assertEquals("", after(0, onlySpotify, apple(PLAYING), browser(PLAYING)));
        assertEquals("spotify", after(0, onlySpotify, apple(PLAYING), spotify(STOPPED)));
        assertEquals("spotify", after(10 * DELAY_MS, onlySpotify, apple(PLAYING), spotify(STOPPED)));
    }

    @Test
    void changedSettingsTakeEffectAtOnce() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED)));
        assertEquals("spotify", after(0, config(false, SPOTIFY, APPLE_MUSIC, SPOTIFY, BROWSER), apple(PLAYING),
                spotify(PAUSED)));
    }

    // --- the main player ---

    /** With the order of the defaults, but not with their times. */
    private static final BridgeConfig.Source MAIN = main(null, BridgeConfig.DEFAULTS.source().tieBreakOrder());

    private static BridgeConfig.Source main(MusicSource preferred, List<MusicSource> order) {
        return new BridgeConfig.Source(true, SourceMode.MAIN_PLAYER, Optional.ofNullable(preferred), order, 250, DELAY_MS,
                HOLD_MS);
    }

    @Test
    void theMainPlayerComesFirstWithoutAnySettings() {
        assertEquals(SourceMode.MAIN_PLAYER, BridgeConfig.DEFAULTS.source().mode());
        assertEquals(List.of(APPLE_MUSIC, SPOTIFY, BROWSER), BridgeConfig.DEFAULTS.source().tieBreakOrder());
        assertEquals("apple", after(0, MAIN, browser(PLAYING), spotify(PLAYING), apple(PLAYING)));
    }

    /** Somebody watches a video while the music is paused. */
    @Test
    void theBrowserIsOnlyThereAsLongAsNoMainPlayerPlays() {
        for (Candidate[] main : List.of(new Candidate[]{apple(PLAYING), apple(PAUSED)},
                new Candidate[]{spotify(PLAYING), spotify(PAUSED)})) {
            this.selector.selectAutomatically();
            String name = main[0].session().ref().id();
            after(0, MAIN, main[0]);
            assertEquals(name, after(DELAY_MS + HOLD_MS, MAIN, main[0]));
            assertEquals(name, after(60_000, MAIN, browser(PLAYING), main[0]), "a video alone changes nothing");

            assertEquals(name, after(250, MAIN, browser(PLAYING), main[1]));
            assertEquals(name, after(DELAY_MS - 1, MAIN, browser(PLAYING), main[1]));
            assertEquals("browser", after(1, MAIN, browser(PLAYING), main[1]));

            assertEquals("browser", after(250, MAIN, browser(PLAYING), main[0]));
            assertEquals("browser", after(DELAY_MS - 1, MAIN, browser(PLAYING), main[0]));
            assertEquals(name, after(1, MAIN, browser(PLAYING), main[0]), "the main player is back");
            after(100, MAIN);
            assertEquals("", after(HOLD_MS, MAIN));
        }
    }

    /** Whoever pauses a video wants to continue there. An old track of another player would only be in the way. */
    @Test
    void aPausedBrowserStaysUntilAnotherPlayerPlays() {
        assertEquals("browser", after(0, MAIN, browser(PLAYING), apple(PAUSED)));
        after(250, MAIN, browser(PAUSED), apple(PAUSED));
        assertEquals("browser", after(60_000, MAIN, browser(PAUSED), apple(PAUSED)));
        after(250, MAIN, browser(PAUSED), apple(PLAYING));
        assertEquals("apple", after(DELAY_MS, MAIN, browser(PAUSED), apple(PLAYING)));
    }

    @Test
    void theOrderDecidesWhoTheMainPlayerIs() {
        BridgeConfig.Source spotifyFirst = main(null, List.of(SPOTIFY, APPLE_MUSIC, BROWSER));
        assertEquals("apple", after(0, spotifyFirst, apple(PLAYING), browser(PLAYING)));
        after(250, spotifyFirst, apple(PLAYING), spotify(PLAYING));
        assertEquals("spotify", after(DELAY_MS, spotifyFirst, apple(PLAYING), spotify(PLAYING)));

        // Another order in the settings is enough.
        BridgeConfig.Source browserFirst = main(null, List.of(BROWSER, SPOTIFY, APPLE_MUSIC));
        after(250, browserFirst, browser(PLAYING), spotify(PLAYING));
        assertEquals("browser", after(DELAY_MS, browserFirst, browser(PLAYING), spotify(PLAYING)));
    }

    @Test
    void thePreferredPlayerComesBeforeTheOrder() {
        BridgeConfig.Source preferSpotify = main(SPOTIFY, List.of(APPLE_MUSIC, SPOTIFY, BROWSER));
        assertEquals("spotify", after(0, preferSpotify, apple(PLAYING), spotify(PLAYING)));
        after(250, preferSpotify, apple(PLAYING), spotify(PAUSED));
        assertEquals("apple", after(DELAY_MS, preferSpotify, apple(PLAYING), spotify(PAUSED)));
    }

    /** Some players report a pause between two tracks. */
    @ParameterizedTest
    @EnumSource(names = {"PAUSED", "STOPPED", "CHANGING"})
    void aGapBetweenTwoTracksShowsNoVideo(Status gap) {
        assertEquals("apple", after(0, MAIN, apple(PLAYING), browser(PLAYING)));
        for (int i = 0; i < 50; i++) {
            assertEquals("apple", after(100, MAIN, apple(gap), browser(PLAYING)));
            assertEquals("apple", after(DELAY_MS - 1, MAIN, apple(gap), browser(PLAYING)));
            assertEquals("apple", after(100, MAIN, apple(PLAYING), browser(PLAYING)));
        }
    }

    /** The main player starts and stops faster than the delay. */
    @Test
    void aShortSoundOfTheMainPlayerDoesNotReplaceTheVideo() {
        assertEquals("browser", after(0, MAIN, apple(PAUSED), browser(PLAYING)));
        for (int i = 0; i < 50; i++) {
            assertEquals("browser", after(100, MAIN, apple(PLAYING), browser(PLAYING)));
            assertEquals("browser", after(DELAY_MS - 1, MAIN, apple(PLAYING), browser(PLAYING)));
            assertEquals("browser", after(100, MAIN, apple(PAUSED), browser(PLAYING)));
        }
    }

    /** One player ends in the same moment in which another one starts. */
    @Test
    void oneStartsWhileAnotherOneEnds() {
        assertEquals("apple", after(0, MAIN, apple(PLAYING)));
        assertEquals("apple", after(250, MAIN, browser(PLAYING)));
        assertEquals("browser", after(HOLD_MS, MAIN, browser(PLAYING)));
        assertEquals("browser", after(250, MAIN, spotify(PLAYING)));
        assertEquals("spotify", after(HOLD_MS, MAIN, spotify(PLAYING)), "without the browser there is no other delay");
    }

    @Test
    void theChoiceOfTheUserAlsoComesBeforeTheMainPlayer() {
        List<Candidate> all = List.of(apple(PLAYING), browser(PLAYING));
        assertEquals("apple", after(0, MAIN, all.toArray(Candidate[]::new)));
        assertTrue(this.selector.selectNext(all, MAIN));
        assertEquals("browser", after(100 * DELAY_MS, MAIN, all.toArray(Candidate[]::new)));
        this.selector.selectAutomatically();
        after(0, MAIN, all.toArray(Candidate[]::new));
        assertEquals("apple", after(DELAY_MS, MAIN, all.toArray(Candidate[]::new)));
    }

    // --- changes without flicker ---

    @Test
    void aBetterPlayerTakesOverAfterTheDelay() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED)));
        assertEquals("apple", after(250, apple(PAUSED), spotify(PLAYING)));
        assertEquals("apple", after(DELAY_MS - 1, apple(PAUSED), spotify(PLAYING)));
        assertEquals("spotify", after(1, apple(PAUSED), spotify(PLAYING)));

        assertEquals("spotify", after(250, spotify(PAUSED), browser(PLAYING)));
        assertEquals("browser", after(DELAY_MS, spotify(PAUSED), browser(PLAYING)));
    }

    @Test
    void shortInterruptionsStartTheDelayAgain() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PLAYING)));
        for (int i = 0; i < 50; i++) {
            assertEquals("apple", after(100, apple(PAUSED), spotify(PLAYING)));
            assertEquals("apple", after(DELAY_MS - 1, apple(PAUSED), spotify(PLAYING)));
            assertEquals("apple", after(100, apple(PLAYING), spotify(PLAYING)));
        }
    }

    /** Whatever the players do: after a change there is a pause before the next one. */
    @Test
    void manyFastChangesDoNotFlicker() {
        for (BridgeConfig.Source config : List.of(AUTOMATIC, MAIN)) {
            changeFast(config);
        }
    }

    private static void changeFast(BridgeConfig.Source config) {
        Status[] statuses = Status.values();
        for (int seed = 0; seed < 50; seed++) {
            SourceSelector fresh = new SourceSelector();
            Random random = new Random(seed);
            String shown = "";
            long changedAt = Long.MIN_VALUE / 2;
            int changes = 0;
            for (long now = 0; now < 200_000; now += 50) {
                List<Candidate> present = new ArrayList<>();
                for (MusicSource source : MusicSource.values()) {
                    if (random.nextInt(4) > 0) {
                        present.add(candidate(source.name(), source, statuses[random.nextInt(statuses.length)]));
                    }
                }
                String selected = fresh.update(present, config, now)
                        .map(candidate -> candidate.session().ref().id()).orElse("");
                if (!selected.equals(shown)) {
                    boolean first = shown.isEmpty();
                    assertTrue(first || now - changedAt >= Math.min(DELAY_MS, HOLD_MS),
                            "seed " + seed + ": two changes within " + (now - changedAt) + " ms");
                    shown = selected;
                    changedAt = now;
                    changes++;
                }
            }
            assertTrue(changes < 200_000 / HOLD_MS, "seed " + seed + ": " + changes + " changes");
        }
    }

    // --- loss and return ---

    @Test
    void aShortLossIsNotVisible() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED)));
        assertEquals("apple", after(100, spotify(PAUSED)));
        assertEquals("apple", after(HOLD_MS - 1, spotify(PAUSED)));
        assertEquals("apple", after(1, apple(PLAYING), spotify(PAUSED)));
        assertEquals("apple", after(100, spotify(PAUSED)), "the time starts again after every return");
        assertEquals("apple", after(HOLD_MS - 1, spotify(PAUSED)));
    }

    @Test
    void afterALongLossTheNextBestPlayerIsShown() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED), browser(STOPPED)));
        after(100, spotify(PAUSED), browser(STOPPED));
        assertEquals("spotify", after(HOLD_MS, spotify(PAUSED), browser(STOPPED)));
        after(100);
        assertEquals("", after(HOLD_MS));
        assertEquals("browser", after(100, browser(STOPPED)), "nothing is shown, so there is no reason to wait");
    }

    /** Players create a new session for the next track, and a restart of the helper changes all ids. */
    @Test
    void aNewSessionOfTheSameApplicationContinuesTheOldOne() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PLAYING)));
        Candidate renewed = candidate("other", APPLE_MUSIC, PAUSED);
        assertEquals("other", after(100, spotify(PLAYING), renewed));

        PlayerSession session = renewed.session();
        Candidate afterRestart = new Candidate(new PlayerSession(new SessionRef(2, "s9"), session.aumid(), false,
                PLAYING, session.track(), false, session.durationMs(), session.positionMs(),
                session.positionUpdatedAtMs(), session.playbackRate(), session.shuffle(), session.repeat(),
                session.controls()), APPLE_MUSIC);
        assertEquals("s9", after(100, spotify(PLAYING), afterRestart));
    }

    @Test
    void ofTwoSessionsOfOneApplicationTheKnownOneStays() {
        Candidate first = candidate("tab1", BROWSER, PLAYING);
        Candidate second = candidate("tab2", BROWSER, PLAYING);
        assertEquals("tab1", after(0, first));
        assertEquals("tab1", after(DELAY_MS, second, first));

        // Both ids are new, but only one of them plays the known track.
        Candidate renewed = new Candidate(new PlayerSession(new SessionRef(2, "s1"), "Chrome", false, PLAYING,
                first.session().track(), false, first.session().durationMs(), first.session().positionMs(),
                first.session().positionUpdatedAtMs(), first.session().playbackRate(), Optional.empty(),
                Optional.empty(), first.session().controls()), BROWSER);
        assertEquals("s1", after(100, second, renewed));
    }

    // --- choice of the user ---

    @Test
    void nextGoesThroughAllPlayers() {
        Candidate[] all = {browser(PLAYING), spotify(PAUSED), apple(STOPPED)};
        assertEquals("browser", after(0, all));
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            assertTrue(this.selector.selectNext(List.of(all), AUTOMATIC));
            shown.add(after(0, all));
        }
        assertEquals(List.of("apple", "spotify", "browser", "apple"), shown);
    }

    @Test
    void nextFollowsTheOrderFromTheSettings() {
        BridgeConfig.Source order = config(true, null, BROWSER, SPOTIFY, APPLE_MUSIC);
        List<Candidate> all = List.of(apple(PLAYING), browser(PLAYING), spotify(PLAYING));
        assertEquals("browser", after(0, order, all.toArray(Candidate[]::new)));
        for (String expected : List.of("spotify", "apple", "browser")) {
            assertTrue(this.selector.selectNext(all, order));
            assertEquals(expected, after(0, order, all.toArray(Candidate[]::new)));
        }
    }

    @Test
    void nextNeedsAnotherPlayer() {
        assertEquals("apple", after(0, apple(PLAYING)));
        assertFalse(this.selector.selectNext(List.of(apple(PLAYING)), AUTOMATIC));
    }

    /** The data of the players changes all the time, also between showing a player and the click of the user. */
    @Test
    void nextWorksWithNewerData() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PLAYING)));
        assertFalse(this.selector.selectNext(List.of(apple(PAUSED)), AUTOMATIC));
        assertTrue(this.selector.selectNext(List.of(apple(PAUSED), spotify(PLAYING)), AUTOMATIC));
        assertEquals("spotify", after(0, apple(PAUSED), spotify(PLAYING)));
    }

    /** Two sessions of one application change their places in the answer of Windows. */
    @Test
    void nextReachesEverySessionInAnyOrder() {
        Candidate first = candidate("tab1", BROWSER, PLAYING);
        Candidate second = candidate("tab2", BROWSER, PLAYING);
        Candidate third = candidate("tab3", BROWSER, PLAYING);
        assertEquals("tab1", after(0, first));
        assertTrue(this.selector.selectNext(List.of(first, second, third), AUTOMATIC));
        assertEquals("tab2", after(0, third, second, first));
        assertTrue(this.selector.selectNext(List.of(third, second, first), AUTOMATIC));
        assertEquals("tab3", after(0, first, third, second));
    }

    @Test
    void theChoiceOfTheUserStays() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED)));
        assertTrue(this.selector.select(SPOTIFY, List.of(apple(PLAYING), spotify(PAUSED))));
        assertEquals("spotify", after(0, apple(PLAYING), spotify(PAUSED)));
        assertEquals("spotify", after(100 * DELAY_MS, apple(PLAYING), spotify(STOPPED)));

        this.selector.selectAutomatically();
        after(0, apple(PLAYING), spotify(PAUSED));
        assertEquals("apple", after(DELAY_MS, apple(PLAYING), spotify(PAUSED)));
    }

    @Test
    void theChosenApplicationIsRepresentedByItsBestSession() {
        Candidate silent = candidate("tab1", BROWSER, PAUSED);
        Candidate playing = candidate("tab2", BROWSER, PLAYING);
        assertTrue(this.selector.select(BROWSER, List.of(silent, playing)));
        assertEquals("tab2", after(0, silent, playing));
    }

    /** The user chose a player, closed it for a while and started it again. */
    @Test
    void theChoiceIsRememberedUntilThePlayerReturns() {
        assertEquals("apple", after(0, apple(PLAYING), spotify(PAUSED)));
        this.selector.select(SPOTIFY, List.of(apple(PLAYING), spotify(PAUSED)));
        assertEquals("spotify", after(0, apple(PLAYING), spotify(PAUSED)));

        after(100, apple(PLAYING));
        assertEquals("apple", after(HOLD_MS, apple(PLAYING)), "meanwhile something else is shown");
        assertEquals("apple", after(60_000, apple(PLAYING)));

        assertEquals("new", after(100, apple(PLAYING), candidate("new", SPOTIFY, PAUSED)));
        assertEquals("new", after(10 * DELAY_MS, apple(PLAYING), candidate("new", SPOTIFY, PAUSED)));
    }

    @Test
    void theChoiceWithNextIsRememberedAsWell() {
        assertEquals("apple", after(0, apple(PLAYING), browser(PAUSED)));
        this.selector.selectNext(List.of(apple(PLAYING), browser(PAUSED)), AUTOMATIC);
        after(100, apple(PLAYING));
        assertEquals("apple", after(HOLD_MS, apple(PLAYING)));
        assertEquals("browser", after(100, apple(PLAYING), browser(PAUSED)));

        this.selector.selectAutomatically();
        after(100, apple(PLAYING));
        assertEquals("apple", after(HOLD_MS, apple(PLAYING)));
        assertEquals("apple", after(100, apple(PLAYING), browser(PAUSED)), "the user went back to automatic");
    }

    @Test
    void aPlayerThatIsNotRunningCannotBeChosen() {
        assertEquals("apple", after(0, apple(PLAYING)));
        assertFalse(this.selector.select(SPOTIFY, List.of(apple(PLAYING))));
        assertEquals("apple", after(100, apple(PLAYING), spotify(PLAYING)), "nothing happened, so nothing is remembered");
    }

    @Test
    void theUserMayChooseAnyPlayerEvenWithoutAutomaticChoice() {
        BridgeConfig.Source onlySpotify = config(false, SPOTIFY, APPLE_MUSIC, SPOTIFY, BROWSER);
        assertEquals("spotify", after(0, onlySpotify, apple(PLAYING), spotify(PLAYING)));
        assertTrue(this.selector.select(APPLE_MUSIC, List.of(apple(PLAYING), spotify(PLAYING))));
        assertEquals("apple", after(DELAY_MS, onlySpotify, apple(PLAYING), spotify(PLAYING)));
    }

    /** From one player to the next, as in everyday use. */
    @Test
    void walkThroughAllThreePlayers() {
        List<String> shown = new ArrayList<>();
        Candidate[][] scenes = {
                {apple(PLAYING)},
                {apple(PAUSED), spotify(PLAYING)},
                {apple(PAUSED), spotify(PAUSED), browser(PLAYING)},
                {spotify(PAUSED), browser(CLOSED)},
                {spotify(PLAYING)},
                {},
                {apple(PAUSED)}};
        for (Candidate[] scene : scenes) {
            for (int i = 0; i < 12; i++) {
                String selected = after(250, scene);
                if (shown.isEmpty() || !shown.get(shown.size() - 1).equals(selected)) {
                    shown.add(selected);
                }
            }
        }
        assertEquals(Arrays.asList("apple", "spotify", "browser", "spotify", "", "apple"), shown);
    }
}
