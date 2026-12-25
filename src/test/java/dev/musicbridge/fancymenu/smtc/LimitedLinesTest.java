package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LimitedLinesTest {

    private static LimitedLines lines(String text, int limit) {
        return new LimitedLines(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), limit);
    }

    private static String next(LimitedLines lines) throws IOException, HelperException {
        byte[] line = lines.next();
        return line == null ? null : new String(line, StandardCharsets.UTF_8);
    }

    @Test
    void splitsLines() throws Exception {
        LimitedLines lines = lines("one\n\nżółw\n", 100);

        assertEquals("one", next(lines));
        assertEquals("", next(lines));
        assertEquals("żółw", next(lines));
        assertNull(next(lines));
        assertNull(next(lines));
    }

    @Test
    void unfinishedLineIsIgnored() throws Exception {
        LimitedLines lines = lines("complete\ncut of", 100);

        assertEquals("complete", next(lines));
        assertNull(next(lines));
    }

    @Test
    void linesMayBeLongerThanTheBuffer() throws Exception {
        String line = "x".repeat(100_000);
        LimitedLines lines = lines(line + "\nnext\n", line.length());

        assertEquals(line, next(lines));
        assertEquals("next", next(lines));
    }

    @Test
    void tooLongLineIsReported() {
        HelperException exception = assertThrows(HelperException.class, () -> lines("123456\n", 5).next());

        assertEquals(Reason.INVALID_ANSWER, exception.reason());
    }

    /** A stream that never ends must not fill the memory. */
    @Test
    void endlessLineIsStoppedAtTheLimit() {
        InputStream endless = new InputStream() {
            private long total;

            @Override
            public int read() {
                return 'x';
            }

            @Override
            public int read(byte[] target, int offset, int length) {
                this.total += length;
                if (this.total > 1_000_000) {
                    throw new AssertionError("reads far beyond the limit");
                }
                return length;
            }
        };

        assertThrows(HelperException.class, () -> new LimitedLines(endless, 100_000).next());
    }

    @Test
    void bytesArriveOneByOne() throws Exception {
        InputStream slow = new ByteArrayInputStream("ab\nc\n".getBytes(StandardCharsets.UTF_8)) {
            @Override
            public synchronized int read(byte[] target, int offset, int length) {
                return super.read(target, offset, Math.min(1, length));
            }
        };
        LimitedLines lines = new LimitedLines(slow, 10);

        assertArrayEquals(new byte[]{'a', 'b'}, lines.next());
        assertArrayEquals(new byte[]{'c'}, lines.next());
        assertNull(lines.next());
    }
}
