package dev.musicbridge.fancymenu.smtc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Removes programs that a test has started. */
final class TestFiles {

    private TestFiles() {
    }

    /** Windows releases the file of a program only a moment after its end, and JUnit does not wait for that. */
    static void deleteContent(Path directory) throws IOException, InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (true) {
            try (Stream<Path> files = Files.walk(directory)) {
                List<Path> content = files.filter(file -> !file.equals(directory))
                        .sorted(Comparator.reverseOrder()).toList();
                for (Path file : content) {
                    Files.delete(file);
                }
                return;
            } catch (IOException exception) {
                if (System.nanoTime() > end) {
                    throw exception;
                }
                Thread.sleep(20);
            }
        }
    }
}
