package dev.musicbridge.fancymenu.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChecksTest {

    @Test
    void textMayBeEmptyButNotNullTooLongOrContainControlCharacters() {
        assertEquals("", Checks.text("name", "", 3));
        assertEquals("abc", Checks.text("name", "abc", 3));
        assertThrows(NullPointerException.class, () -> Checks.text("name", null, 3));
        assertThrows(IllegalArgumentException.class, () -> Checks.text("name", "abcd", 3));
        assertThrows(IllegalArgumentException.class, () -> Checks.text("name", "a\nb", 3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void identifierMustNotBeBlank(String value) {
        assertThrows(IllegalArgumentException.class, () -> Checks.identifier("name", value, 10));
    }

    @Test
    void errorMessagesDoNotRepeatTheText() {
        String message = assertThrows(IllegalArgumentException.class,
                () -> Checks.text("title", "private title", 5)).getMessage();
        assertTrue(message.contains("title must have at most 5"), message);
        assertFalse(message.contains("private"), message);
    }

    @Test
    void durationMustNotBeNegative() {
        assertEquals(Duration.ZERO, Checks.nonNegative("name", Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> Checks.nonNegative("name", Duration.ofNanos(-1)));
        assertThrows(NullPointerException.class, () -> Checks.nonNegative("name", null));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void onlyFiniteNumbersAboveZeroArePositive(double value) {
        assertThrows(IllegalArgumentException.class, () -> Checks.positive("name", value));
        assertEquals(Double.MIN_VALUE, Checks.positive("name", Double.MIN_VALUE));
        assertEquals(16.0, Checks.positive("name", 16.0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"covers", "fmmusicbridge/covers", "my covers/2026", "a.b/c_d-e", "console"})
    void acceptsPlainRelativeDirectories(String path) {
        assertTrue(Checks.isRelativeDirectory(path));
        assertEquals(path, Checks.relativeDirectory("name", path));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "/", "/covers", "covers/", "a//b", "..", "../covers", "a/../../b", ".", "./a",
            ".hidden", "C:/covers", "C:covers", "a\\b", "\\\\server\\share", "a/b.", "a/b ", " a", "NUL", "a/con.txt",
            "Lpt1", "a?b", "a*b", "a\u0000b", "~/covers", "%TEMP%", "ok\u0142adki"})
    void rejectsUnsafeDirectories(String path) {
        assertFalse(Checks.isRelativeDirectory(path));
    }

    @Test
    void rejectsOverlongAndNonTextDirectories() {
        assertTrue(Checks.isRelativeDirectory("a".repeat(Checks.MAX_DIRECTORY_LENGTH)));
        assertFalse(Checks.isRelativeDirectory("a".repeat(Checks.MAX_DIRECTORY_LENGTH + 1)));
        assertFalse(Checks.isRelativeDirectory(5));
        assertThrows(IllegalArgumentException.class, () -> Checks.relativeDirectory("name", ".."));
        assertThrows(NullPointerException.class, () -> Checks.relativeDirectory("name", null));
    }

    @Test
    void intRangeIncludesItsBounds() {
        IntRange range = new IntRange(1, 3);
        assertTrue(range.contains(1));
        assertTrue(range.contains(3));
        assertFalse(range.contains(0));
        assertFalse(range.contains(4));
        assertEquals(2, range.require("name", 2));
        assertThrows(IllegalArgumentException.class, () -> range.require("name", 4));
        assertThrows(IllegalArgumentException.class, () -> new IntRange(3, 1));
    }
}
