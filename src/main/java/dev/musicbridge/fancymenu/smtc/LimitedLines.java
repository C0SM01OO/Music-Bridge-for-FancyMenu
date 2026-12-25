package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Splits a stream into lines without ever holding more than the allowed number of bytes. */
final class LimitedLines {

    private final InputStream input;
    private final int maxBytes;
    private final byte[] buffer = new byte[16 * 1024];
    private int position;
    private int end;

    LimitedLines(InputStream input, int maxBytes) {
        this.input = input;
        this.maxBytes = maxBytes;
    }

    /** Returns the next line without its end, or null at the end of the stream. A line without an end is ignored. */
    byte[] next() throws IOException, HelperException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (true) {
            if (this.position == this.end) {
                this.end = this.input.read(this.buffer);
                this.position = 0;
                if (this.end < 0) {
                    this.end = 0;
                    return null;
                }
            }
            int start = this.position;
            while (this.position < this.end && this.buffer[this.position] != '\n') {
                this.position++;
            }
            if (line.size() + this.position - start > this.maxBytes) {
                throw new HelperException(Reason.INVALID_ANSWER, "a line of the helper is too long");
            }
            line.write(this.buffer, start, this.position - start);
            if (this.position < this.end) {
                this.position++;
                return line.toByteArray();
            }
        }
    }
}
