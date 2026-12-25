package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperInstaller.VerifiedProgram;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Packing and installing. The "program" is only a text here and is never started. */
@EnabledOnOs(OS.WINDOWS)
class HelperInstallerTest {

    private static final byte[] PROGRAM = "pretend this is a program".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path directory;

    private Path root() {
        return this.directory.resolve("app data").resolve("helper");
    }

    private static HelperPackage helper(byte[] program) {
        return new HelperPackage(program, HelperPackage.sha256(program));
    }

    private Path install(byte[] program) throws HelperException {
        try (VerifiedProgram installed = new HelperInstaller(helper(program), root()).open()) {
            return installed.path();
        }
    }

    private Reason failure(byte[] program) {
        return assertThrows(HelperException.class, () -> install(program)).reason();
    }

    private static List<String> files(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    // --- the package inside the mod file ---

    private static Function<String, InputStream> resources(byte[] program, String info) {
        Map<String, byte[]> files = Map.of(HelperPackage.PROGRAM, program,
                HelperPackage.INFO, info.getBytes(StandardCharsets.ISO_8859_1));
        return name -> new ByteArrayInputStream(files.get(name));
    }

    @Test
    void packageIsCheckedAgainstItsChecksum() throws HelperException {
        HelperPackage helper = HelperPackage.read(resources(PROGRAM, "sha256=" + HelperPackage.sha256(PROGRAM)));
        assertArrayEquals(PROGRAM, helper.program());

        for (String info : List.of("", "sha256=", "sha256=" + "0".repeat(64), "sha256=\\u00", "other=1")) {
            HelperException exception = assertThrows(HelperException.class,
                    () -> HelperPackage.read(resources(PROGRAM, info)), info);
            assertEquals(Reason.PACKAGE_DAMAGED, exception.reason());
        }
        assertEquals(Reason.PACKAGE_DAMAGED,
                assertThrows(HelperException.class, () -> HelperPackage.read(name -> null)).reason());
    }

    @Test
    void checksumIsTheUsualOne() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", HelperPackage.sha256(new byte[0]));
    }

    // --- installing ---

    @Test
    void installsOnceAndLeavesNothingElseBehind() throws Exception {
        Path file = install(PROGRAM);
        assertArrayEquals(PROGRAM, Files.readAllBytes(file));
        assertEquals(List.of(HelperInstaller.PROGRAM_NAME), files(root()));

        FileTime written = FileTime.fromMillis(1_000_000_000_000L);
        Files.setLastModifiedTime(file, written);
        assertEquals(file, install(PROGRAM));
        assertEquals(written, Files.getLastModifiedTime(file), "a good program is not written again");
    }

    @Test
    void changedProgramIsRepaired() throws Exception {
        Path file = install(PROGRAM);
        for (String content : List.of("", "something else", "pretend this is a program and more")) {
            Files.writeString(file, content);
            assertEquals(file, install(PROGRAM));
            assertArrayEquals(PROGRAM, Files.readAllBytes(file));
        }
    }

    @Test
    void nobodyCanExchangeTheProgramBetweenTheCheckAndTheStart() throws Exception {
        try (VerifiedProgram program = new HelperInstaller(helper(PROGRAM), root()).open()) {
            assertThrows(IOException.class, () -> Files.writeString(program.path(), "evil"));
            assertThrows(IOException.class, () -> Files.delete(program.path()));
            assertThrows(IOException.class, () -> Files.move(program.path(), this.directory.resolve("moved")));
            assertArrayEquals(PROGRAM, Files.readAllBytes(program.path()));
        }
    }

    /** Windows loads libraries from the folder of a program, so an unknown file there could take over the helper. */
    @Test
    void unknownFilesNextToTheProgramAreNotAccepted() throws Exception {
        Path file = install(PROGRAM);
        Files.writeString(file.resolveSibling("version.dll"), "evil");

        assertEquals(Reason.NOT_TRUSTED, failure(PROGRAM));
        assertTrue(Files.exists(file.resolveSibling("version.dll")), "files of others are not deleted");
    }

    @Test
    void newVersionReplacesTheOldOneAndNothingElse() throws Exception {
        Path old = install(PROGRAM);
        Path foreignFile = Files.writeString(root().resolve("notes.txt"), "keep");
        Path foreignFolder = Files.createDirectories(root().resolve("0123456789abcdeX"));
        Path extended = Files.createDirectories(root().resolve("0123456789abcdef"));
        Files.writeString(extended.resolve("keep.txt"), "keep");

        Path current = install("a new version".getBytes(StandardCharsets.UTF_8));
        assertTrue(Files.exists(current));
        assertFalse(Files.exists(old));
        assertFalse(Files.exists(old.getParent()));
        assertTrue(Files.exists(foreignFile) && Files.exists(foreignFolder)
                && Files.exists(extended.resolve("keep.txt")));
    }

    @Test
    void versionInUseIsKept() throws Exception {
        try (VerifiedProgram used = new HelperInstaller(helper(PROGRAM), root()).open()) {
            install("a new version".getBytes(StandardCharsets.UTF_8));
            assertTrue(Files.exists(used.path()));
        }
    }

    @Test
    void missingPermissionsAreReported() throws Exception {
        Files.createDirectories(this.directory.resolve("app data"));
        Files.writeString(root(), "a file is in the way");

        assertEquals(Reason.INSTALL_FAILED, failure(PROGRAM));
        assertEquals("a file is in the way", Files.readString(root()));
    }

    /** Several games can start at the same moment. */
    @Test
    void parallelInstallationsAllSucceed() throws Exception {
        int count = 8;
        ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            for (int round = 0; round < 15; round++) {
                byte[] program = ("version " + round).getBytes(StandardCharsets.UTF_8);
                CyclicBarrier start = new CyclicBarrier(count);
                List<Future<Path>> results = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    results.add(executor.submit(() -> {
                        start.await();
                        return install(program);
                    }));
                }
                for (Future<Path> result : results) {
                    assertArrayEquals(program, Files.readAllBytes(result.get()));
                }
            }
            assertEquals(List.of(HelperInstaller.PROGRAM_NAME), files(root()), "no temporary files are left");
        } finally {
            executor.shutdownNow();
        }
    }
}
