package dev.musicbridge.fancymenu.validation;

import java.time.Duration;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Validation rules shared by the models and the configuration.
 *
 * <p>Methods returning a value throw: {@link NullPointerException} for null, {@link IllegalArgumentException} for
 * anything else. The {@code is...} methods never throw and accept raw values read from a file. Messages name the
 * field but never repeat the text of a value, because they may end up in a log that the user shares.
 */
public final class Checks {

    public static final int MAX_DIRECTORY_LENGTH = 128;

    /** Starts and ends with a letter, digit, '_' or '-', which also rules out "." and "..". */
    private static final Pattern DIRECTORY_SEGMENT = Pattern.compile("[A-Za-z0-9_-](?:[A-Za-z0-9 ._-]*[A-Za-z0-9_-])?");

    /** Names Windows reserves for devices, with or without an extension. */
    private static final Pattern RESERVED_WINDOWS_NAME =
            Pattern.compile("(?:CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?", Pattern.CASE_INSENSITIVE);

    private Checks() {
    }

    /** Requires a text of at most {@code maxLength} characters without control characters. It may be empty. */
    public static String text(String name, String value, int maxLength) {
        Objects.requireNonNull(value, name);
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    name + " must have at most " + maxLength + " characters, got " + value.length());
        }
        if (hasControlCharacters(value)) {
            throw new IllegalArgumentException(name + " must not contain control characters");
        }
        return value;
    }

    /** Same as {@link #text}, but blank values are rejected too. */
    public static String identifier(String name, String value, int maxLength) {
        text(name, value, maxLength);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public static Duration nonNegative(String name, Duration value) {
        Objects.requireNonNull(value, name);
        if (value.isNegative()) {
            throw new IllegalArgumentException(name + " must not be negative, got " + value);
        }
        return value;
    }

    /** Requires a finite number greater than zero. */
    public static double positive(String name, double value) {
        // Written so that NaN fails as well: every comparison with NaN is false.
        if (!(value > 0.0 && value < Double.POSITIVE_INFINITY)) {
            throw new IllegalArgumentException(name + " must be greater than zero, got " + value);
        }
        return value;
    }

    /** Requires a finite number between 0.0 and 1.0. Negative zero is returned as plain zero. */
    public static double unitInterval(String name, double value) {
        // Written so that NaN fails as well: every comparison with NaN is false.
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(name + " must be between 0.0 and 1.0, got " + value);
        }
        return value + 0.0;
    }

    /** Requires a directory accepted by {@link #isRelativeDirectory}. */
    public static String relativeDirectory(String name, String value) {
        Objects.requireNonNull(value, name);
        if (!isRelativeDirectory(value)) {
            throw new IllegalArgumentException(name + " must be a relative directory such as \"folder/subfolder\"");
        }
        return value;
    }

    public static boolean isText(Object value, int maxLength) {
        return value instanceof String text && text.length() <= maxLength && !hasControlCharacters(text);
    }

    /**
     * Accepts only a plain relative directory with forward slashes. Absolute paths, drive letters, parent references
     * and names that Windows cannot create are all rejected, so the result always stays inside its base directory.
     */
    public static boolean isRelativeDirectory(Object value) {
        if (!(value instanceof String path) || path.isEmpty() || path.length() > MAX_DIRECTORY_LENGTH) {
            return false;
        }
        for (String segment : path.split("/", -1)) {
            if (!DIRECTORY_SEGMENT.matcher(segment).matches() || RESERVED_WINDOWS_NAME.matcher(segment).matches()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasControlCharacters(String value) {
        return value.chars().anyMatch(Character::isISOControl);
    }
}
